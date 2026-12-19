package com.cpflogger.app.ai

import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import com.cpflogger.app.data.*
import java.time.LocalDate
import java.util.UUID

sealed interface Proposal {
    data class Change(val date: LocalDate,val before: Meal,val after: Parsed?): Proposal
    data class Goal(val target: Target): Proposal
    data class Weight(val body: BodyProfile): Proposal
    data class Fact(val category: String,val value: String): Proposal
}
fun isProposalLine(line: String) = listOf("修改 ","删除 ","目标 ","实测 ","记忆 ").any { line.startsWith(it) }

fun Journal.proposals(text: String, date: LocalDate, sources: List<Citation>): List<Proposal> {
    val lines = text.lines().filter(::isProposalLine)
    if (lines.isEmpty()) return emptyList()
    return runCatching {
        require(lines.size <= 100)
        lines.map { line ->
            require(line.length <= 4096)
            val parts = line.split(' ',limit = 4)
            when (parts[0]) {
                "目标" -> {
                    val nums = line.substringAfter(' ').split(' ').map { requireNotNull(decimal(it)) }
                    require(nums.size == 4 && nums.first() in 1.toBigDecimal()..20000.toBigDecimal())
                    require(nums.drop(1).sumOf { it }.compareTo(100.toBigDecimal()) == 0)
                    Proposal.Goal(Target.fromRatio(nums.first(),Macros(nums.drop(1))))
                }
                "实测" -> {
                    require(parts.size == 3)
                    val body = BodyProfile(requireNotNull(decimal(parts[1])),requireNotNull(decimal(parts[2])),date)
                    require(body.heightCm.toInt() in 81..249 && body.weightKg.toInt() in 26..299)
                    Proposal.Weight(body)
                }
                "记忆" -> {
                    val content = line.substringAfter("记忆 ${parts[1]} ","").trim()
                    require(parts[1] in memoryCategories && content.length in 1..300)
                    Proposal.Fact(parts[1],content)
                }
                else -> {
                    val d = LocalDate.parse(parts[1]); val id = UUID.fromString(parts[2])
                    val meal = sources.flatMap { it.records[d].orEmpty() }.first { it.id == id }
                    require(meal.sameRecord(load(d).meals.single { it.id == id }))
                    val replacement = if (parts[0] == "删除") { require(parts.size == 3); null } else requireNotNull(parseMeal(parts[3]))
                    Proposal.Change(d,meal,replacement)
                }
            }
        }.also { list ->
            require(list.size == 1 || list.all { it is Proposal.Change })
            val changes = list.filterIsInstance<Proposal.Change>()
            require(changes.distinctBy { it.date to it.before.id }.size == changes.size)
        }
    }.getOrDefault(emptyList())
}
fun Journal.applyChanges(changes: List<Proposal.Change>) = synchronized(this) {
    require(changes.size in 1..100 && changes.distinctBy { it.date to it.before.id }.size == changes.size)
    val writes = changes.groupBy { it.date }.map { (date,list) ->
        val original = load(date)
        require(list.all { change -> original.meals.any(change.before::sameRecord) })
        val next = list.fold(original) { day,item ->
            if (item.after == null) day.copy(meals = day.meals.filterNot { it.id == item.before.id }) else day.put(item.before.editContent(item.after))
        }
        dayFile(date) to DayMarkdown.encode(next)
    }
    AtomicFiles.commitBatch(root,writes)
}
