package com.cpflogger.app

import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import com.cpflogger.app.domain.Target
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID

class JournalTest {
    @get:Rule
    val folder = TemporaryFolder()
    private val date = LocalDate.of(2026, 12, 10)

    private fun meal(text: String, time: String, factor: String): Meal {
        val parsed = parseMeal(text)!!
        return Meal(parsed.raw, parsed.note, LocalTime.parse(time), factor.toBigDecimal())
    }

    @Test
    fun publishedExampleSurvivesRestartAndUndo() {
        val journal = Journal(folder.root)
        assertNull(journal.load(date).target)
        assertTrue(folder.root.listFiles()!!.isEmpty())

        val breakfast = meal("63/36/16", "08:10", "1.00")
        val lunch = meal("60/30/10 #牛肉饭", "12:37", "1.20")
        val notes = "\r\n```\r\n---\r\n```\n\n下一顿  "
        val target = Target.fromRatio(2000.toBigDecimal(), parseMeal("5/3/2")!!.raw)
        journal.update(date) { it.copy(target = target, note = notes).put(breakfast).put(lunch).put(lunch) }

        val restored = Journal(folder.root).load(date)
        assertEquals("1080", restored.total.kcal.display(0))
        assertEquals("%54", percent(restored.total.kcal, restored.target?.kcal))
        assertEquals("15:8:7", restored.total.ratio)
        assertEquals("8:4:3", lunch.adjusted.ratio)
        assertEquals("占已吃 %50 · 占配额 %27", restored.portions(lunch))
        assertEquals(
            listOf(
                "碳水 72 g · 占已吃 %53.3 · 占配额 %28.8",
                "蛋白质 36 g · 占已吃 %50 · 占配额 %24",
                "脂肪 12 g · 占已吃 %42.9 · 占配额 %27",
            ),
            restored.details(lunch),
        )

        val undone = journal.update(date) { it.copy(meals = it.meals.filterNot { m -> m.id == lunch.id }) }
        assertEquals("540", undone.total.kcal.display(0))
        assertEquals("占已吃 %100 · 占配额 %27", undone.portions(breakfast))
        assertEquals(notes, journal.load(date).note)
        assertEquals(target.kcal, journal.load(date.plusDays(1)).target?.kcal)
        assertNull(journal.load(date.minusDays(1)).target)
    }

    @Test
    fun inputConsumesTheWholeLineAndExtractsMarkdownCodeBlock() {
        listOf("60/30", "60-80/30/10", "60g/120kcal/90kcal", "-1/2/3", "P60 C30 F10", "1e2/3/4", "1/2/3/4", "60///30/10").forEach {
            assertNull(it, parseMeal(it))
        }
        assertEquals("半碗，2蛋", parseMeal("Carbs 60g, Protein 30g, Fat 10g ＃半碗，2蛋")?.note)
        assertEquals("0/2.5/10", parseMeal("碳水0克、蛋白质2.5 ／ 脂肪10")?.raw?.input())
        assertEquals("—", percent(0.toBigDecimal(), 0.toBigDecimal()))
        assertEquals("%0", percent(0.toBigDecimal(), 1.toBigDecimal()))

        // Fenced Markdown code block extraction from AI prompt response
        val aiResponse = """
            米饭一盒约 95g 碳水，去皮鸡腿约 40g 蛋白质，青菜和油约 12g 脂肪：
            ```text
            95/40/12 #沙县去皮鸡腿饭
            ```
        """.trimIndent()
        val fromBlock = parseMeal(aiResponse)
        assertNotNull(fromBlock)
        assertEquals("95/40/12", fromBlock!!.raw.input())
        assertEquals("沙县去皮鸡腿饭", fromBlock.note)

        // Default AI prompt contains fenced code block instruction & SongSong pitfalls
        assertTrue(AiPromptDefaults.DEFAULT_PROMPT.contains("```text"))
        assertTrue(AiPromptDefaults.DEFAULT_PROMPT.contains("番茄炒蛋"))
        assertTrue(AiPromptDefaults.DEFAULT_PROMPT.contains("琵琶"))
    }

    @Test
    fun songSongFormulaEngineMatchesPublishedSheets() {
        // Verify Sheet 8 example & BMR/TDEE/Quota rules
        val bmrMale = SongSongFormulaEngine.computeBmr(Gender.MALE, BigDecimal("68"), BigDecimal("170"), 26)
        // 9.99*68 + 6.25*170 - 4.92*26 + 5 = 679.32 + 1062.5 - 127.92 + 5 = 1618.9
        assertEquals("1618.9", bmrMale.display(1))

        val split = SongSongFormulaEngine.splitDayQuotas(
            phase = Phase.CUTTING,
            gender = Gender.MALE,
            weightKg = BigDecimal("68"),
            hasLifting = true,
            trainingKcal = BigDecimal("2000"),
            restKcal = BigDecimal("1800"),
        ).getOrThrow()

        // Training day: 2000 - 60*9(540) = 1460 rem -> 64% carbs = 233.6g, 36% protein = 131.4g, fat = 60g
        assertEquals("233.6", split.first.quotas.carbs.display(1))
        assertEquals("131.4", split.first.quotas.protein.display(1))
        assertEquals("60", split.first.quotas.fat.display(1))

        // Rest day keeps protein 131.4g (525.6 kcal) & fat 60g (540 kcal), remaining 734.4 / 4 = 183.6g carbs
        assertEquals("183.6", split.second.quotas.carbs.display(1))
        assertEquals("131.4", split.second.quotas.protein.display(1))
        assertEquals("60", split.second.quotas.fat.display(1))

        // Conflict when target kcal is below fixed fat calories
        val conflict = SongSongFormulaEngine.splitDayQuotas(
            phase = Phase.CUTTING,
            gender = Gender.MALE,
            weightKg = BigDecimal("68"),
            hasLifting = true,
            trainingKcal = BigDecimal("500"),
            restKcal = BigDecimal("500"),
        )
        assertTrue(conflict.isFailure)
    }

    @Test
    fun timelineBoundariesAndWeightUpdateRespectHistory() {
        val journal = Journal(folder.root)
        val mon = LocalDate.of(2026, 12, 7)
        val tue = LocalDate.of(2026, 12, 8)
        val thu = LocalDate.of(2026, 12, 10)

        val out1 = SongSongFormulaEngine.calculate(
            gender = Gender.MALE,
            age = 26,
            heightCm = BigDecimal("170"),
            weightKg = BigDecimal("70"),
            phase = Phase.CUTTING,
            hasLifting = true,
            trainingLevel = TrainingLevel.INTERMEDIATE,
            weeklyCardioKcal = BigDecimal.ZERO,
        ) as FormulaOutcome.Success

        val planMon = PlanEntry(
            effectiveDate = mon,
            createdAtEpochMs = 1000L,
            heightCm = BigDecimal("170"),
            weightKg = BigDecimal("70"),
            trainingTarget = Target.fromRatio(BigDecimal("2000"), Macros(BigDecimal("5"), BigDecimal("3"), BigDecimal("2"))),
            restTarget = out1.restTarget,
            noLiftTarget = out1.noLiftTarget,
        )
        journal.savePlanAndApplyToDate(planMon, MeasurementEntry(date = mon, heightCm = BigDecimal("170"), weightKg = BigDecimal("70")), mon)

        // Thursday changes default training target to 1800 kcal
        val planThu = planMon.copy(
            id = UUID.randomUUID().toString(),
            effectiveDate = thu,
            createdAtEpochMs = 2000L,
            trainingTarget = Target.fromRatio(BigDecimal("1800"), Macros(BigDecimal("5"), BigDecimal("3"), BigDecimal("2"))),
        )
        journal.savePlanAndApplyToDate(planThu, null, thu)

        // Backfilling unopened Tuesday still resolves Monday's 2000 kcal plan!
        assertEquals("2000", journal.load(tue).target?.kcal?.display(0))
        // Editing Tuesday history snapshot to 1900 does NOT alter Thursday onwards (still 1800)
        journal.update(tue) {
            it.copy(target = Target.fromRatio(BigDecimal("1900"), Macros(BigDecimal("5"), BigDecimal("3"), BigDecimal("2"))))
        }
        assertEquals("1900", journal.load(tue).target?.kcal?.display(0))
        assertEquals("1800", journal.load(thu.plusDays(1)).target?.kcal?.display(0))

        // Weight update records BMI immediately without silently overwriting formula target until confirmed
        val formulaPlan = planThu.copy(
            id = UUID.randomUUID().toString(),
            targetMode = TargetMode.FORMULA_RECOMMENDED,
            trainingTarget = out1.trainingTarget,
        )
        journal.savePlanAndApplyToDate(formulaPlan, null, thu)
        val beforeTargetKcal = journal.load(thu).target!!.kcal.display(0)
        val (dayAfterMeasure, suggestion) = journal.recordMeasurement(thu, BigDecimal("170"), BigDecimal("65"))
        assertEquals("65", dayAfterMeasure.body?.weightKg?.display(0))
        assertEquals(beforeTargetKcal, dayAfterMeasure.target!!.kcal.display(0))
        assertNotNull(suggestion)
    }

    @Test
    fun legacyV1UpgradeAndIdempotentImportWorkCleanly() {
        val v1Content = """
            <!-- cpf:day-v1 2026-12-05 1.20 2000 5/3/2 -->
            # 2026-12-05
            ## 餐次
            <!-- cpf:meal 123e4567-e89b-12d3-a456-426614174000 12:30 Asia/Shanghai 1.20 60/30/10 54mb6IKJ6aWt -->
            - 12:30 · 540 kcal

            ---
            旧版笔记保留
            ---
            第二条线也保留
        """.trimIndent()
        val decoded = DayMarkdown.decode(v1Content)
        assertEquals(LocalDate.of(2026, 12, 5), decoded.date)
        assertEquals(1, decoded.meals.size)
        assertEquals("牛肉饭", decoded.meals.first().note)
        assertTrue(decoded.note.contains("第二条线也保留"))

        val journal1 = Journal(folder.newFolder("j1"))
        journal1.update(decoded.date) { decoded }
        val exported = journal1.exportAllMarkdownFiles()

        val journal2 = Journal(folder.newFolder("j2"))
        journal2.importMarkdownMap(exported)
        // Re-importing identical folder is idempotent (meal count stays 1, no conflicts)
        val secondImport = journal2.importMarkdownMap(exported)
        assertTrue(secondImport.conflicts.isEmpty())
        assertEquals(1, journal2.load(decoded.date).meals.size)
    }

    @Test
    fun damagedPageIsNeverReplaced() {
        val file = File(folder.root, "journal/2026/12/$date.md")
        file.parentFile!!.mkdirs()
        file.writeText("原始内容")
        assertTrue(runCatching { Journal(folder.root).update(date) { it.copy(note = "new") } }.isFailure)
        assertEquals("原始内容", file.readText())
    }
}
