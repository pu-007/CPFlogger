package com.cpflogger.app.data

import com.cpflogger.app.domain.*
import java.io.File
import java.time.LocalDate
import java.util.UUID

private const val LIBRARY_PATH = "library/meals.md"
private val Journal.libraryFile get() = File(root, LIBRARY_PATH)

private fun decodeLibrary(text: String): List<LibraryItem> {
    val lines = SplitBoundary.split(text).programZone.lines()
    require(lines.first() == "# 我的饮食库")
    val entries = lines.drop(1).filter(String::isNotBlank).chunked(2).map { pair ->
        val fields = pair[0].removePrefix("<!-- cpf:food ").removeSuffix(" -->").split(' ')
        LibraryItem(UUID.fromString(fields[0]), requireNotNull(parseMeal(pair[1].removePrefix("- "))), fields[1].toLong())
    }
    require(entries.distinctBy { it.id }.size == entries.size)
    return entries
}

private fun Journal.encodeLibrary(items: Collection<LibraryItem>) = buildString {
    appendLine("# 我的饮食库")
    items.forEach {
        val text = it.food.input()
        require(text == parseMeal(text)?.input())
        appendLine("<!-- cpf:food ${it.id} ${it.added} -->")
        appendLine("- $text")
    }
    appendLine("---")
    if (libraryFile.exists()) append(SplitBoundary.split(AtomicFiles.readUtf8Strict(libraryFile)).userNoteZone)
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
    } else if (old != null) {
        File(root, "journal").walkTopDown().filter { it.isFile && it.extension == "md" && ".conflict" !in it.name }.forEach { file ->
            val text = AtomicFiles.readUtf8Strict(file)
            if ("libraryId=$id" !in text) return@forEach
            val day = DayMarkdown.decode(text)
            if (day.meals.none { it.libraryId == id }) return@forEach
            require(file == dayFile(day.date))
            val meals = day.meals.map { meal ->
                if (meal.libraryId != id) meal
                else if (next == null) meal.editContent(meal.content())
                else {
                    val food = next.food.portion(meal.servings)
                    meal.copy(raw = food.raw, note = food.note, extras = food.extras)
                }
            }
            writes += file to DayMarkdown.encode(day.copy(meals = meals))
        }
    }
    AtomicFiles.commitBatch(root, writes)
}

// Keep divergent imported recipes as separate entries. Remapping is stable across repeated imports.
internal fun Journal.mergeLibrary(files: Map<String,String>, writes: MutableMap<File,String>): Map<UUID, UUID> {
    val entries = library().associateBy { it.id }.toMutableMap()
    val ids = entries.keys.associateWith { it }.toMutableMap()
    val incoming = files[LIBRARY_PATH] ?: return ids
    for (item in decodeLibrary(incoming)) {
        var key = item.id
        while (entries[key]?.food?.input()?.let { it != item.food.input() } == true) {
            key = UUID.nameUUIDFromBytes((key.toString() + item.food.input()).toByteArray())
        }
        entries.putIfAbsent(key, item.copy(id = key))
        ids[item.id] = key
    }
    writes[libraryFile] = if (!libraryFile.exists()) incoming else encodeLibrary(entries.values)
    return ids
}
