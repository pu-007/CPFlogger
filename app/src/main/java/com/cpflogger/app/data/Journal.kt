package com.cpflogger.app.data

import com.cpflogger.app.domain.*
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Base64
import java.util.UUID

object DayMarkdown {
    private val boundary = Regex("(?m)^---(?:\\r?\\n|\\z)")
    private fun macros(text: String) = Macros(text.split('/').map(String::toBigDecimal))
    private fun escape(text: String) = text.map { if (it in "\\`*_{}[]<>()#!|~&") "\\$it" else it.toString() }.joinToString("")

    fun encode(day: Day) = buildString {
        val target = day.target
        appendLine("<!-- cpf:day-v1 ${day.date} ${day.factor} ${target?.kcal ?: "_"} ${target?.shares?.input() ?: "_"} -->")
        appendLine("# ${day.date}")
        appendLine("\n## 已摄入 ${day.total.kcal.display(0)} / ${target?.kcal?.display(0) ?: "—"} kcal · ${percent(day.total.kcal, target?.kcal)}")
        appendLine("\n新餐估算 ×${day.factor} · 实际供能比 ${day.total.ratio} · 手设目标供能比 ${target?.let { energyRatio(it.shares.grams) } ?: "—"}")
        nutrients.forEachIndexed { i, label -> appendLine("- $label ${day.total.grams[i].display()} / ${target?.quota?.get(i)?.display() ?: "—"} g") }
        appendLine("\n## 餐次\n")
        for (meal in day.meals) {
            val note = Base64.getEncoder().encodeToString(meal.note.toByteArray()).ifEmpty { "_" }
            appendLine("<!-- cpf:meal ${meal.id} ${meal.time} ${meal.zone} ${meal.factor} ${meal.raw.input()} $note -->")
            appendLine("- ${meal.time} · ${meal.adjusted.kcal.display(0)} kcal · ${escape(meal.note)} · ${day.portions(meal)}")
            appendLine("  - 原始 ${meal.raw.input()} g（${meal.raw.kcal.display(0)} kcal）× ${meal.factor} → ${meal.adjusted.input()} g · 供能比 ${meal.adjusted.ratio}")
            day.details(meal).forEach { appendLine("  - $it") }
        }
        appendLine("\n---")
        append(day.note)
    }

    fun decode(text: String): Day {
        val split = requireNotNull(boundary.find(text))
        val metadata = text.substring(0, split.range.first).lineSequence().filter { it.startsWith("<!-- cpf:") }.map {
            require(it.endsWith(" -->")); it.removePrefix("<!-- cpf:").removeSuffix(" -->").split(' ')
        }.toList()
        val head = metadata.first()
        require(head.size == 5 && head[0] == "day-v1")
        val meals = metadata.drop(1).map { row ->
            require(row.size == 7 && row[0] == "meal")
            val note = if (row[6] == "_") "" else Base64.getDecoder().decode(row[6]).decodeToString()
            Meal(macros(row[5]), note, LocalTime.parse(row[2]), row[4].toBigDecimal(), UUID.fromString(row[1]), ZoneId.of(row[3]))
        }
        require(meals.distinctBy { it.id }.size == meals.size)
        val factor = head[2].toBigDecimal().also { require(it.signum() > 0) }
        val target = if (head[3] == "_") null else Target(head[3].toBigDecimal(), macros(head[4]))
        return Day(LocalDate.parse(head[1]), meals, text.substring(split.range.last + 1), target, factor)
    }
}

class Journal(private val root: File) {
    private fun path(date: LocalDate) = File(root, "journal/${date.year}/${date.toString().substring(5, 7)}/$date.md")
    private fun readFile(file: File): Day {
        val text = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.readBytes())).toString()
        return DayMarkdown.decode(text).also { require(it.date.toString() == file.nameWithoutExtension) }
    }

    @Synchronized fun load(date: LocalDate): Day {
        val file = path(date)
        if (file.exists()) return readFile(file)
        // The latest earlier page carries the adopted defaults. Browsing never creates a file.
        val previous = File(root, "journal").walkTopDown().filter { it.extension == "md" && it.nameWithoutExtension < date.toString() }
            .maxByOrNull { it.name }?.let(::readFile)
        return Day(date, target = previous?.target, factor = previous?.factor ?: java.math.BigDecimal.ONE)
    }

    @Synchronized fun update(date: LocalDate, change: (Day) -> Day): Day {
        val next = change(load(date))
        require(next.date == date)
        val file = path(date)
        file.parentFile!!.mkdirs()
        val temp = File(file.parentFile, "${file.name}.tmp")
        FileOutputStream(temp).use { it.write(DayMarkdown.encode(next).toByteArray()); it.fd.sync() }
        Files.move(temp.toPath(), file.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        return next
    }
}
