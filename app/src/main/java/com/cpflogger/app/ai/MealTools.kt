package com.cpflogger.app.ai

import com.cpflogger.app.domain.*
import com.cpflogger.app.data.MetadataChange
import kotlinx.serialization.json.*
import java.math.BigDecimal
import java.time.LocalTime
import java.util.UUID

internal val cardTools = mapOf(
    "preview_metadata" to "仅为用户主动整理的档案补充别名、未知包装状态，不修改营养。必须使用本轮可见的编号。",
    "preview_label" to "只为用户主动引用的包装食物或补剂准备待核对标签。必须有清晰标签或用户提供的数据。base 和 unit 是标签基准，cpf 是该基准的三项克数，不能填估算。",
    "preview_meal" to "一次提交一餐的全部食物明细，替换此前草稿。用量按实际单位，cpf 为基准量对应的碳蛋脂三项克数。不传总热量。",
    "ask_choice" to "有关键不确定项时提交一组相关问题，等待用户回答。本轮不要再提交餐次。",
)

private fun schema(type: String, fields: JsonObjectBuilder.() -> Unit = {}) = buildJsonObject {
    put("type", type)
    fields()
}

private fun record(vararg required: String, fields: JsonObjectBuilder.() -> Unit) = schema("object") {
    putJsonObject("properties", fields)
    putJsonArray("required") { required.forEach { add(it) } }
    put("additionalProperties", false)
}

private fun arrayOfRecords(max: Int, value: JsonObject) = schema("array") {
    put("items", value); put("minItems", 1); put("maxItems", max)
}

internal val questionKinds = listOf("single", "multiple", "quantity", "datetime", "photo", "text")

internal fun parameters(name: String): JsonObject {
    val text = schema("string")
    val cpf = schema("array") { put("items", text); put("minItems", 3); put("maxItems", 3) }
    return when (name) {
        "preview_metadata" -> record("changes") {
            put("changes", arrayOfRecords(12, record("foodId", "revisionId") {
                put("foodId", text); put("revisionId", text); put("alias", text)
                put("packaging", schema("string") { putJsonArray("enum") { add("packed"); add("loose") } })
            }))
        }
        "preview_label" -> record("foodId", "revisionId", "base", "unit", "specification") {
            listOf("foodId", "revisionId", "base", "unit", "specification", "brand").forEach { put(it, text) }
            put("cpf", cpf)
            put("conversions", arrayOfRecords(8, record("unit", "amount") { put("unit", text); put("amount", text) }))
            put("ingredients", arrayOfRecords(40, record("name", "value") { put("name", text); put("value", text) }))
        }
        "preview_meal" -> record("name", "items") {
            put("name", text); put("slot", schema("string") { putJsonArray("enum") { MealSlot.entries.forEach { add(it.name.lowercase()) } } })
            put("time", text); put("training", text); put("actualDate", text); put("templateId", text)
            put("items", arrayOfRecords(30, record("quantity", "unit") {
                listOf("name", "foodId", "revisionId", "templateItemId", "unit", "base", "quantity", "eaten", "reason", "extras", "source").forEach { put(it, text) }
                put("cpf", cpf); put("delta", cpf); put("actual", cpf)
            }))
        }
        "ask_choice" -> record("questions") {
            put("questions", arrayOfRecords(3, record("questionId", "kind", "title") {
                put("questionId", text); put("title", text)
                put("kind", schema("string") { putJsonArray("enum") { questionKinds.forEach { add(it) } } })
                put("options", arrayOfRecords(8, record("id", "label") { put("id", text); put("label", text) }))
                put("allowCustom", schema("boolean")); put("optional", schema("boolean"))
                put("unit", text); put("min", text); put("max", text)
            }))
        }
        else -> record("query") { put("query", text) }
    }
}

internal data class Question(val id: String, val kind: String, val title: String, val options: Map<String,String>,
    val unit: String, val min: BigDecimal, val max: BigDecimal, val optional: Boolean, val custom: Boolean) {
    fun validAmount(value: String) = value.matches(Regex("[0-9]{1,5}(\\.[0-9]{1,3})?")) && value.toBigDecimal() in min..max
}

private fun JsonObject.short(key: String, max: Int = 80) = str(key).trim().also {
    require(it.isNotEmpty() && it.length <= max && it.none(Char::isISOControl)) { "请核对 $key" }
}

private fun JsonObject.amount(key: String, fallback: String? = null): BigDecimal {
    val value = if (key in this) str(key) else fallback.orEmpty()
    require(value.matches(Regex("[0-9]{1,5}(\\.[0-9]{1,4})?"))) { "请核对 $key 的数值" }
    return value.toBigDecimal()
}

private fun JsonObject.triple(key: String): List<BigDecimal> {
    val values = (get(key) as? JsonArray).orEmpty()
    require(values.size == 3) { "请补全 $key 的三项克数" }
    return values.map { entry ->
        val value = entry.jsonPrimitive.content
        require(value.matches(Regex("-?[0-9]{1,5}(\\.[0-9]{1,4})?"))) { "请核对 $key 的三项克数" }
        value.toBigDecimal()
    }
}

internal fun JsonObject.questions(): List<Question> {
    val rows = if ("questions" in this) objects("questions") else listOf(this)
    require(rows.size in 1..3)
    return rows.map { row ->
        val kind = row.short("kind")
        require(kind in questionKinds)
        val choices = row.objects("options")
        val options = choices.associate { it.short("id", 40) to it.short("label", 32) }
        require(choices.size <= 8 && choices.size == options.size && options.values.distinct().size == choices.size)
        if (kind in setOf("single", "multiple")) require(options.isNotEmpty())
        val min = row.amount("min", "0")
        val max = row.amount("max", "10000")
        require(min <= max)
        val unit = if (kind == "quantity") row.short("unit", 10) else ""
        Question(row.short("questionId", 40), kind, row.short("title"), options, unit, min, max,
            row.str("optional") == "true", row.str("allowCustom") == "true")
    }.also { group -> require(group.distinctBy { it.id }.size == group.size) }
}

internal data class LabelDraft(val original: FoodProfile, val proposed: FoodProfile)

internal class MealTools(
    val time: LocalTime,
    private val factor: BigDecimal,
    private val operation: UUID = UUID.randomUUID(),
    private val date: java.time.LocalDate = java.time.LocalDate.now(),
    private val zone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    private val boundary: LocalTime = LocalTime.MIDNIGHT,
    private val editing: Meal? = null,
    private val selectedSlot: MealSlot? = null,
) {
    var invalid = false
        private set
    private fun actualDate(at: LocalTime) = if (editing != null) editing.actualDate ?: date else date.plusDays(if (at < boundary) 1 else 0)
    fun applicable(food: FoodProfile) = food.forMinute(actualDate(time).atTime(time).atZone(zone))
    val citedProfiles = mutableMapOf<FoodRef, FoodProfile>()
    val reviewProfiles = mutableMapOf<FoodRef, FoodProfile>()
    var changes = emptyList<MetadataChange>()
        private set

    private fun metadata(data: JsonObject): List<MetadataChange> {
        require(data.keys == setOf("changes"))
        val rows = data.objects("changes")
        require(rows.size in 1..12)
        return rows.map { row ->
            require(row.all { (key, value) -> key in setOf("foodId", "revisionId", "alias", "packaging") && value.jsonPrimitive.isString })
            val ref = FoodRef(UUID.fromString(row.short("foodId")), UUID.fromString(row.short("revisionId")))
            val old = requireNotNull(reviewProfiles[ref] ?: citedProfiles[ref]) { "请先引用或整理这份档案" }
            val packaging = if ("packaging" in row) {
                require(old.packaging == Packaging.UNKNOWN)
                when (row.short("packaging")) {
                    "packed" -> Packaging.PACKED
                    "loose" -> Packaging.LOOSE
                    else -> error("请确认是否有包装")
                }
            } else old.packaging
            val aliases = if ("alias" in row) old.aliases + row.short("alias", 40) else old.aliases
            val next = old.copy(aliases = aliases, packaging = packaging)
            require(old != next && aliases.size <= 32)
            MetadataChange(old, next)
        }.also { require(it.distinctBy { change -> change.before.id }.size == it.size) }
    }
    val templates = mutableMapOf<UUID, LibraryItem>()
    var label: LabelDraft? = null
        private set

    private fun labelDraft(data: JsonObject): LabelDraft {
        val ref = FoodRef(UUID.fromString(data.short("foodId")), UUID.fromString(data.short("revisionId")))
        val old = requireNotNull(citedProfiles[ref]) { "请先手动引用要校准的食物" }
        require(old.packaging != Packaging.LOOSE && old.current.id == ref.revision)
        val conversions = data.objects("conversions")
        val ingredients = data.objects("ingredients")
        require(conversions.size <= 8 && ingredients.size <= 40)
        val amounts = conversions.associate { it.short("unit", 8) to it.amount("amount") }
        val values = ingredients.associate { it.short("name", 32) to it.short("value", 40) }
        require(amounts.size == conversions.size && values.size == ingredients.size)
        val cpf = if (old.supplement && "cpf" !in data) null else Macros(data.triple("cpf"))
        val base = ServingBase(cpf, data.amount("base"), data.short("unit", 8), amounts, Evidence.LABEL,
            label = values, specification = data.short("specification"))
        val proposed = old.copy(brand = if ("brand" in data) data.short("brand", 40) else old.brand,
            packaging = Packaging.PACKED, revisions = old.revisions + Revision(base))
        return LabelDraft(old, proposed)
    }
    val shown = mutableMapOf<FoodRef, FoodItem>()
    private val versions = mutableMapOf<FoodRef, (java.time.LocalDate, LocalTime) -> Boolean>()
    fun authorize(food: FoodProfile, item: FoodItem, date: java.time.LocalDate? = null, zone: java.time.ZoneId = this.zone) {
        val ref = requireNotNull(item.ref)
        shown[ref] = item
        versions[ref] = { day, actual ->
            food.forMinute((date ?: day).atTime(actual).atZone(zone))?.id == ref.revision
        }
    }

    fun completeRows(args: String): List<FoodItem> = completeItemObjects(args).mapNotNull { row ->
        runCatching { item(row) }.getOrNull()
    }
    var meal: Meal? = null
        private set
    var questions = emptyList<Question>()
        private set

    private fun item(row: JsonObject, template: LibraryItem? = null): FoodItem {
        val unit = row.short("unit", 8)
        val quantity = row.amount("quantity")
        if ("templateItemId" in row) {
            require(row.keys.all { it in setOf("templateItemId", "unit", "quantity") }) { "请只提供模板明细编号、单位与数量" }
            val id = UUID.fromString(row.short("templateItemId"))
            val part = requireNotNull(template?.items?.singleOrNull { it.id == id }) { "请引用同一份模板中的明细" }
            require(unit == part.unit) { "请沿用模板单位" }
            return part.portion(quantity.divide(part.quantity, java.math.MathContext.DECIMAL128)).copy(quantity = quantity)
        }
        val known = if ("foodId" in row || "revisionId" in row) {
            val ref = FoodRef(UUID.fromString(row.short("foodId")), UUID.fromString(row.short("revisionId")))
            requireNotNull(shown[ref]) { "请先查询食物并使用返回的食物和版本编号" }
        } else null
        val name = known?.name ?: row.short("name")
        val base = known?.base ?: ServingBase(Macros(row.triple("cpf")), row.amount("base", "1"), unit,
            evidence = Evidence.ESTIMATE, extras = parseMealExtras(row.str("extras").also { require(it.length <= 512 && it.none(Char::isISOControl)) }))
        val actual = if ("actual" in row) Macros(row.triple("actual")) else null
        val delta = if ("delta" in row) row.triple("delta") else List(3) { BigDecimal.ZERO }
        val reason = row.str("reason").also { require(it.length <= 150 && it.none(Char::isISOControl)) }
        return FoodItem(name, base, quantity, unit, row.amount("eaten", "1"), delta, reason, actual, known?.ref.takeIf { actual == null })
    }

    fun completedCard(): String? = when {
        invalid -> null
        questions.isNotEmpty() -> "请补充这几项，方便估算得更准。"
        meal != null -> "已准备这餐的明细，请核对后记入。"
        label != null -> "请核对标签中的份量与营养值。"
        changes.isNotEmpty() -> "已准备资料补充，请核对后保存。"
        else -> null
    }

    fun invoke(name: String, args: String): String {
        if (questions.isNotEmpty() && name != "ask_choice") return "请等待用户回答，不能代答或跳过问题。"
        meal = null; questions = emptyList(); label = null; changes = emptyList()
        invalid = false
        return try {
            require(args.length <= 32768)
            val data = Json.parseToJsonElement(args).jsonObject
            when (name) {
                "preview_metadata" -> {
                    changes = metadata(data)
                    "已准备 ${changes.size} 项资料补充，等待用户核对，不修改营养或日记。"
                }
                "preview_label" -> {
                    label = labelDraft(data)
                    "已准备标签核对卡，尚未保存。请用户核实每份量和单位。"
                }
                "ask_choice" -> {
                    questions = data.questions()
                    "询问卡已准备，等待用户选择。不要代答或重复提问。"
                }
                "preview_meal" -> {
                    val rows = data.objects("items")
                    require(rows.size in 1..30) { "请提供 1 至 30 项明细" }
                    val template = if ("templateId" in data) requireNotNull(templates[UUID.fromString(data.short("templateId"))]) { "请先引用整餐模板" } else null
                    val items = rows.map { item(it, template) }
                    val at = if ("time" in data) LocalTime.parse(data.short("time", 5)) else time
                    val actual = if ("actualDate" in data) java.time.LocalDate.parse(data.short("actualDate", 10)) else actualDate(at)
                    require(actual in date..date.plusDays(1)) { "请核对实际日期与饮食日" }
                    require(items.none { part -> part.ref?.let { versions[it]?.invoke(actual, at) } == false }) { "请核对实际时间对应的食物版本，不能套用新规格" }
                    val slot = if ("slot" in data) MealSlot.valueOf(data.short("slot").uppercase()) else editing?.slot ?: selectedSlot ?: MealSlot.suggest(at)
                    val tag = if ("training" in data) TrainingTag.valueOf(data.short("training").uppercase()) else TrainingTag.NONE
                    val ready = Meal(items.totalCpf(), data.short("name"), at, factor, id = operation, items = items, slot = slot, training = tag,
                        actualDate = actual.takeUnless { it == date }, zone = zone, photos = editing?.photos.orEmpty(),
                        offset = editing?.offset, libraryId = template?.id ?: editing?.libraryId, servings = editing?.servings ?: BigDecimal.ONE).composed(items)
                    require(ready.raw.kcal <= 50000.toBigDecimal()) { "请核对份量" }
                    meal = ready
                    "已预览 ${items.size} 项，原始 ${ready.raw.displaySlash()} g，${ready.raw.kcal.display(0)} kcal，等待确认。勿重复生成餐卡。"
                }
                else -> "工具未启用"
            }
        } catch (failure: Exception) {
            invalid = true
            val hint = failure.message?.takeIf { it.startsWith("请") } ?: "请核对时间、单位、用量和营养值"
            "未生成卡片：$hint。修正后重新提交，关键数据未知时请询问。"
        }
    }
}

internal fun completeItemObjects(args: String): List<JsonObject> {
    if (args.length > 32768) return emptyList()
    var quoted = false
    var escaped = false
    var depth = 0
    var start = -1
    var reading = false
    val result = mutableListOf<JsonObject>()
    for ((index, symbol) in args.withIndex()) {
        if (quoted) {
            if (escaped) escaped = false else if (symbol == '\\') escaped = true else if (symbol == '"') quoted = false
            continue
        }
        when (symbol) {
            '"' -> quoted = true
            '[' -> {
                if (depth == 1 && args.take(index).trimEnd().removeSuffix(":").trimEnd().endsWith("\"items\"")) reading = true
                depth++
            }
            '{' -> {
                if (reading && depth == 2) start = index
                depth++
            }
            ']' -> {
                depth--
                if (reading && depth == 1) break
            }
            '}' -> {
                depth--
                if (reading && depth == 2 && start >= 0) {
                    val row = runCatching { Json.parseToJsonElement(args.substring(start, index + 1)).jsonObject }.getOrNull() ?: break
                    result += row
                    if (result.size == 30) break
                    start = -1
                }
            }
        }
        if (depth < 0) break
    }
    return result
}
