package com.cpflogger.app.data

import com.cpflogger.app.domain.*
import java.io.File
import java.time.LocalDate
import java.util.UUID

private const val LIBRARY_PATH = "library/meals.md"
private val Journal.libraryFile get() = File(root, LIBRARY_PATH)

internal fun decodeLibrary(text: String): List<LibraryItem> {
    val lines = SplitBoundary.split(text).programZone.lines()
    require(lines.first() == "<!-- cpf:templates-v3 -->") { "不支持此整餐库版本，已保留原件" }
    val parts = lines.itemsByParent().toMutableMap()
    val entries = lines.drop(1).filter { it.startsWith("<!-- cpf:") && !it.startsWith("<!-- cpf:item ") }.map { line ->
        val fields = requireNotNull(parseKvComment(line, "template"))
        val id = UUID.fromString(fields.getValue("id"))
        val items = requireNotNull(parts.remove(id))
        val parsed = Parsed(items.totalCpf(), b64Decode(fields.getValue("name")), parseMealExtras(b64Decode(fields.getValue("extras"))))
        LibraryItem(id, parsed, fields.getValue("added").toLong(), items, fields.aliases())
    }
    require(parts.isEmpty() && entries.distinctBy { it.id }.size == entries.size)
    return entries
}

internal fun Journal.encodeLibrary(items: Collection<LibraryItem>, incoming: String? = null) = buildString {
    appendLine("<!-- cpf:templates-v3 -->")
    appendLine("# 我的整餐")
    items.forEach { entry ->
        appendLine("<!-- cpf:template id=${entry.id} added=${entry.added} name=${b64Encode(entry.food.note)} extras=${b64Encode(entry.food.extras.toInputSegment())} aliases=${entry.aliases.encoded()} -->")
        appendLine("## ${escapeInlineMd(entry.food.note)} · ${entry.food.raw.kcal.display(0)} kcal")
        entry.items.forEach { appendItem(it, entry.id) }
    }
    appendLine("---")
    append(libraryFile.preservedNotes(incoming))
}

fun Journal.library() = if (libraryFile.exists()) decodeLibrary(AtomicFiles.readUtf8Strict(libraryFile)) else emptyList()

// Compare against the entry shown in the confirmation dialog before touching any file.
fun Journal.changeLibrary(old: LibraryItem?, next: LibraryItem?, origin: Pair<LocalDate, Meal>? = null) = synchronized(this) {
    val id = requireNotNull(old?.id ?: next?.id)
    val entries = library().associateBy { it.id }.toMutableMap()
    require(entries[id] == old && (next == null || next.id == id))
    if (next == null) entries.remove(id) else entries[id] = next
    val writes = mutableListOf(libraryFile to encodeLibrary(entries.values))
    if (origin != null) {
        val (date, meal) = origin
        val day = load(date)
        require(day.meals.any(meal::sameRecord) && meal.libraryId == null && next?.food == meal.content())
        writes += dayFile(date) to DayMarkdown.encode(day.put(meal.copy(libraryId = id)))
    } else if (next == null) {
        File(root, "journal").walkTopDown().filter { it.isFile && it.extension == "md" && ".conflict" !in it.name }.forEach { file ->
            val text = AtomicFiles.readUtf8Strict(file)
            if ("libraryId=$id" !in text) return@forEach
            val day = DayMarkdown.decode(text)
            if (day.meals.none { it.libraryId == id }) return@forEach
            require(file == dayFile(day.date))
            val meals = day.meals.map { meal ->
                if (meal.libraryId != id) meal else meal.editContent(meal.content())
            }
            writes += file to DayMarkdown.encode(day.copy(meals = meals))
        }
    }
    AtomicFiles.commitBatch(root, writes)
}

// Keep divergent imported recipes as separate entries. Remapping is stable across repeated imports.
internal fun Journal.mergeLibrary(files: Map<String,String>, writes: MutableMap<File,String>, refs: Map<FoodRef,FoodRef>): Map<UUID, UUID> {
    val entries = library().associateBy { it.id }.toMutableMap()
    val ids = entries.keys.associateWith { it }.toMutableMap()
    val incoming = files[LIBRARY_PATH] ?: return ids
    for (original in decodeLibrary(incoming)) {
        val item = original.copy(items = original.items.map { it.remap(refs) })
        var key = item.id
        while (entries.containsKey(key) && entries[key] != item.copy(id = key)) {
            key = UUID.nameUUIDFromBytes((key.toString() + item.food.input() + item.items.joinToString { it.fields() }).toByteArray())
        }
        entries.putIfAbsent(key, item.copy(id = key))
        ids[item.id] = key
    }
    writes[libraryFile] = encodeLibrary(entries.values, incoming)
    return ids
}
