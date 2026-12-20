package com.cpflogger.app.data

import com.cpflogger.app.domain.*
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.util.UUID

private const val FOOD_FILE = "library/foods.md"
internal const val DEFAULT_PACKS = "memory/default-packs.md"
internal const val LABEL_REMINDERS = "memory/label-reminders.md"

internal fun packEntries(path: String, lines: List<String>): Map<UUID, String> {
    val title = when (path) {
        DEFAULT_PACKS -> "默认规格"
        LABEL_REMINDERS -> "包装核对提醒"
        else -> error("无法识别的包装记录")
    }
    require(lines.firstOrNull() == "# $title") { "$title 格式不符，已保留原件" }
    return buildMap {
        for (row in lines.drop(1).filterNot(String::isBlank)) {
            val fields = row.split(' ')
            require(fields.size == 3 && fields.first() == "-") { "$title 内容不完整" }
            val food = UUID.fromString(fields[1])
            val value = fields.last()
            require(food.toString() == fields[1] && food !in this) { "$title 食物编号无效或重复" }
            if (path == DEFAULT_PACKS) require(UUID.fromString(value).toString() == value)
            else require(value == "不再提醒" || value == "没有包装" || LocalDate.parse(value).year in 1..9999)
            put(food, value)
        }
    }
}

internal fun remapPackEntries(path: String, content: String, moved: Map<UUID, UUID>): String {
    val program = SplitBoundary.split(content).programZone
    val entries = packEntries(path, program.lines())
    if (entries.keys.none { it in moved }) return content
    val updated = Regex("(?m)^- ([0-9a-f-]{36}) ").replace(program) { match ->
        val old = UUID.fromString(match.groupValues[1])
        moved[old]?.let { "- $it " } ?: match.value
    }
    packEntries(path, updated.lines())
    return updated + content.drop(program.length)
}

private fun revisionFile(id: UUID) = "library/revisions/$id.md"
internal fun Set<String>.encoded() = joinToString(",") { b64Encode(it) }
internal fun Map<String, String>.aliases() = getValue("aliases").split(',').filter(String::isNotEmpty).map(::b64Decode).toSet()

internal fun File.preservedNotes(incoming: String?): String {
    val local = if (exists()) SplitBoundary.split(AtomicFiles.readUtf8Strict(this)).userNoteZone else ""
    val other = incoming?.let { SplitBoundary.split(it).userNoteZone }.orEmpty()
    return when {
        other.isEmpty() || local == other || local.endsWith("\n$other") -> local
        local.isEmpty() -> other
        else -> "$local\n$other"
    }
}

private fun rows(text: String, header: String, kind: String): List<Map<String,String>> {
    val lines = SplitBoundary.split(text).programZone.lines()
    require(lines.first() == "<!-- cpf:$header -->") { "不支持此饮食库版本，已保留原件" }
    return lines.drop(1).filter { it.startsWith("<!-- cpf:") }.map { requireNotNull(parseKvComment(it, kind)) }
}

private fun readProfiles(read: (String) -> String?): List<FoodProfile> {
    val text = read(FOOD_FILE) ?: return emptyList()
    val foods = rows(text, "foods-v3", "profile").map { fields ->
        val id = UUID.fromString(fields.getValue("id"))
        val revisions = rows(requireNotNull(read(revisionFile(id))) { "找不到食物版本：$id" }, "revisions-v3 $id", "revision").map {
            Revision(it.base(), Instant.parse(it.getValue("since")), UUID.fromString(it.getValue("id")))
        }
        val food = FoodProfile(b64Decode(fields.getValue("name")), revisions, fields.getValue("supplement").toBooleanStrict(),
            b64Decode(fields.getValue("brand")), Packaging.valueOf(fields.getValue("packaging")), fields.aliases(), id,
            fields.getValue("archived").toBooleanStrict())
        require(food.current.id == UUID.fromString(fields.getValue("current"))) { "食物版本不匹配" }
        food
    }
    require(foods.distinctBy { it.id }.size == foods.size)
    return foods
}

private fun Journal.allProfiles() = readProfiles { path -> File(root, path).takeIf { it.exists() }?.let(AtomicFiles::readUtf8Strict) }
fun Journal.foods() = synchronized(this) { allProfiles().filterNot { it.archived } }

internal fun Journal.stageProfiles(foods: Collection<FoodProfile>, writes: MutableMap<File,String>, imported: Map<String,String> = emptyMap()) {
    val index = File(root, FOOD_FILE)
    writes[index] = buildString {
        appendLine("<!-- cpf:foods-v3 -->")
        appendLine("# 常吃食物与补剂")
        foods.forEach { food ->
            appendLine("<!-- cpf:profile id=${food.id} name=${b64Encode(food.name)} supplement=${food.supplement} brand=${b64Encode(food.brand)} packaging=${food.packaging} aliases=${food.aliases.encoded()} archived=${food.archived} current=${food.current.id} -->")
            appendLine("- ${escapeInlineMd(food.name)} · ${escapeInlineMd(food.brand)} · ${if (food.archived) "已移除" else food.current.base.evidence.label}")
        }
        appendLine("---")
        append(index.preservedNotes(imported[FOOD_FILE]))
    }
    foods.forEach { food ->
        val path = revisionFile(food.id)
        val file = File(root, path)
        val text = buildString {
            appendLine("<!-- cpf:revisions-v3 ${food.id} -->")
            appendLine("# ${escapeInlineMd(food.name)}")
            food.revisions.forEach { revision ->
                appendLine("<!-- cpf:revision id=${revision.id} since=${revision.since} ${revision.base.fields()} -->")
                appendLine("- ${revision.since} · ${food.item(revision).description()} · ${escapeInlineMd(revision.base.specification)}")
            }
            appendLine("---")
            append(file.preservedNotes(imported[path]))
        }
        if (!file.exists() || AtomicFiles.readUtf8Strict(file) != text) writes[file] = text
    }
}

internal fun Journal.stageFavorites(day: Day, ids: Set<UUID>, writes: MutableMap<File,String>): Day {
    if (ids.isEmpty()) return day
    val entries = allProfiles().toMutableList()
    val added = mutableMapOf<UUID,FoodProfile>()
    val meals = day.meals.map { meal ->
        val parts = meal.items.map { item ->
            if (item.id !in ids) item else {
                require(item.ref == null && item.actual == null && item.id !in added)
                val food = FoodProfile(item.name, listOf(Revision(item.base, Instant.EPOCH)))
                added[item.id] = food
                item.copy(ref = FoodRef(food.id, food.current.id))
            }
        }
        if (parts == meal.items) meal else meal.copy(items = parts)
    }
    require(added.keys == ids) { "收藏项已变化，请重新选择" }
    stageProfiles(entries + added.values, writes)
    return day.copy(meals = meals)
}

internal fun FoodItem.remap(refs: Map<FoodRef,FoodRef>) = if (ref == null) this else copy(ref = requireNotNull(refs[ref]) { "缺少食物版本：$ref" })

internal fun Journal.mergeFoods(files: Map<String,String>, writes: MutableMap<File,String>): Map<FoodRef,FoodRef> {
    val local = allProfiles().associateBy { it.id }.toMutableMap()
    val mapping = mutableMapOf<FoodRef,FoodRef>()
    local.values.filterNot { it.archived }.forEach { food -> food.revisions.forEach { revision ->
        val ref = FoodRef(food.id, revision.id)
        mapping[ref] = ref
    } }
    val imported = readProfiles(files::get)
    val notes = files.toMutableMap()
    imported.forEach { food ->
        var key = food.id
        while (local.containsKey(key) && local[key] != food.copy(id = key)) {
            key = UUID.nameUUIDFromBytes("$key:${food.current.id}:${food.name}".toByteArray())
        }
        if (key != food.id) notes[revisionFile(key)] = files.getValue(revisionFile(food.id))
        local[key] = food.copy(id = key)
        if (!food.archived) food.revisions.forEach { mapping[FoodRef(food.id, it.id)] = FoodRef(key, it.id) }
    }
    if (FOOD_FILE in files) stageProfiles(local.values, writes, notes)
    return mapping
}

data class Impact(val owner: UUID, val date: LocalDate?, val title: String, val before: FoodItem, val after: FoodItem?, val factor: java.math.BigDecimal) {
    val selectionId get() = UUID.nameUUIDFromBytes("$date:$owner:${before.id}".toByteArray())
    val delta get() = ((after?.cpf ?: Macros.ZERO).kcal - (before.cpf ?: Macros.ZERO).kcal) * factor
}

data class FoodPreview(val old: FoodProfile?, val next: FoodProfile, val impacts: List<Impact>, val dependencies: Map<UUID,Any>,
    val mergeInto: FoodProfile? = null)

fun Journal.previewFood(old: FoodProfile?, next: FoodProfile, mergeInto: FoodProfile? = null): FoodPreview = synchronized(this) {
    require(foods().singleOrNull { it.id == next.id } == old) { "档案已变化，请重新打开" }
    require(old == null || old.id == next.id && old.supplement == next.supplement &&
        next.revisions.take(old.revisions.size) == old.revisions && next.revisions.size <= old.revisions.size + 1) { "请保留已有营养版本" }
    if (mergeInto != null) {
        require(old != null && next == old.copy(archived = true) && mergeInto.id != old.id && mergeInto in foods())
        require(mergeInto.supplement == old.supplement && mergeInto.current.base == old.current.base && mergeInto.brand == old.brand) { "规格不同，请分开保留" }
    }
    val impacts = mutableListOf<Impact>()
    val dependencies = mutableMapOf<UUID,Any>()
    if (old != null && (next.archived || next.current != old.current)) {
        fun check(owner: UUID, date: LocalDate?, title: String, item: FoodItem, snapshot: Any, factor: java.math.BigDecimal = java.math.BigDecimal.ONE) {
            if (item.ref?.food != old.id || !next.archived && item.ref.revision != old.current.id) return
            val replacement = if (mergeInto != null) {
                val revision = mergeInto.revisions.lastOrNull { it.base == item.base }
                item.copy(ref = revision?.let { FoodRef(mergeInto.id,it.id) })
            } else if (next.archived) item.copy(ref = null) else runCatching {
                require(item.base == old.current.base)
                item.copy(name = next.name, ref = FoodRef(next.id, next.current.id), base = next.current.base)
            }.getOrNull()
            dependencies[owner] = snapshot
            impacts += Impact(owner, date, title, item, replacement, factor)
        }
        library().forEach { template -> template.items.forEach { check(template.id, null, template.food.note, it, template) } }
        listDaySummaries().filter { old.id in it.links }.forEach { summary ->
            val day = load(summary.date)
            day.meals.forEach { meal -> meal.items.forEach { check(meal.id, day.date, meal.note, it, meal, meal.factor) } }
            day.intakes.forEach { check(it.id, day.date, it.item.name, it.item, it) }
        }
    }
    FoodPreview(old, next, impacts, dependencies, mergeInto)
}

fun Journal.commitFood(preview: FoodPreview, selected: Set<UUID> = emptySet()) = synchronized(this) {
    val next = preview.next
    val entries = allProfiles().associateBy { it.id }.toMutableMap()
    if (entries[next.id] == next) return@synchronized
    require(entries[next.id] == preview.old && previewFood(preview.old, next, preview.mergeInto) == preview) { "关联记录有变化，请重新预览" }
    require(selected.all { key -> preview.impacts.any { it.selectionId == key } }) { "选中的明细已变化，请重新预览" }
    val changes = preview.impacts.filter { next.archived || it.selectionId in selected }
    require(changes.all { it.after != null }) { "部分份量无法换算，请先核对" }
    val writes = linkedMapOf<File,String>()
    entries[next.id] = next
    preview.mergeInto?.let { target ->
        entries[target.id] = target.copy(aliases = (target.aliases + next.aliases + next.name) - target.name)
    }
    stageProfiles(entries.values, writes)
    val replacements = changes.associate { Triple(it.date, it.owner, it.before.id) to it.after!! }
    fun replace(date: LocalDate?, owner: UUID, item: FoodItem) = replacements[Triple(date, owner, item.id)] ?: item
    if (changes.any { it.date == null }) {
        val templates = library().map { template ->
            val items = template.items.map { replace(null, template.id, it) }
            if (items == template.items) template else template.copy(items = items,
                food = template.food.toMeal(java.time.LocalTime.NOON, java.math.BigDecimal.ONE).composed(items).content())
        }
        writes[File(root, "library/meals.md")] = encodeLibrary(templates)
    }
    changes.mapNotNull { it.date }.distinct().forEach { date ->
        val day = load(date)
        val meals = day.meals.map { meal ->
            val parts = meal.items.map { replace(date, meal.id, it) }
            if (parts == meal.items) meal else meal.composed(parts)
        }
        val intakes = day.intakes.map { it.copy(item = replace(date, it.id, it.item)) }
        writes[dayFile(date)] = DayMarkdown.encode(day.copy(meals = meals, intakes = intakes))
    }
    AtomicFiles.commitBatch(root, writes.toList())
}

data class MetadataChange(val before: FoodProfile, val after: FoodProfile)

fun Journal.reviseMetadata(changes: List<MetadataChange>) = synchronized(this) {
    require(changes.isNotEmpty() && changes.distinctBy { it.before.id }.size == changes.size)
    val entries = allProfiles().associateBy { it.id }.toMutableMap()
    changes.forEach { (before, after) ->
        require(entries[before.id] == before && !before.archived) { "关联记录有变化，请重新预览" }
        require(before.copy(aliases = after.aliases, packaging = after.packaging) == after)
        require(after.aliases.size <= 32 && after.aliases.all { it.isNotBlank() && it.length <= 60 && it.none(Char::isISOControl) })
        entries[before.id] = after
    }
    val writes = linkedMapOf<File,String>()
    stageProfiles(entries.values, writes)
    AtomicFiles.commitBatch(root, writes.toList())
}
