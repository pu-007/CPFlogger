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
            restTarget = Target.fromRatio(BigDecimal("2000"), Macros(BigDecimal("5"), BigDecimal("3"), BigDecimal("2"))),
            trainingTarget = out1.trainingTarget,
            noLiftTarget = out1.noLiftTarget,
        )
        journal.savePlanAndApplyToDate(planMon, MeasurementEntry(date = mon, heightCm = BigDecimal("170"), weightKg = BigDecimal("70")), mon)

        // Thursday changes default rest target to 1800 kcal
        val planThu = planMon.copy(
            id = UUID.randomUUID().toString(),
            effectiveDate = thu,
            createdAtEpochMs = 2000L,
            restTarget = Target.fromRatio(BigDecimal("1800"), Macros(BigDecimal("5"), BigDecimal("3"), BigDecimal("2"))),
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
            restTarget = out1.restTarget,
        )
        journal.savePlanAndApplyToDate(formulaPlan, null, thu)
        val beforeTargetKcal = journal.load(thu).target!!.kcal.display(0)
        val (dayAfterMeasure, suggestion) = journal.recordMeasurement(thu, BigDecimal("170"), BigDecimal("65"))
        assertEquals("65", dayAfterMeasure.body?.weightKg?.display(0))
        assertEquals(beforeTargetKcal, dayAfterMeasure.target!!.kcal.display(0))
        assertNotNull(suggestion)
    }

    @Test
    fun restDayDefaultAppliesToOlderPlansAndTrainingIsLocalToOneDate() {
        val journal = Journal(folder.root)
        val shares = parseMeal("5/3/2")!!.raw
        val training = Target.fromRatio(2200.toBigDecimal(), shares)
        val rest = Target.fromRatio(1800.toBigDecimal(), shares)
        val plan = PlanEntry(effectiveDate = date, trainingTarget = training, restTarget = rest, noLiftTarget = rest)
        val oldPlans = ProfileMarkdown.encodePlans(listOf(plan)).replace("defDayType=REST", "defDayType=TRAINING")
        journal.importMarkdownMap(mapOf("profile/plans.md" to oldPlans))

        assertEquals(DayType.REST, journal.load(date).dayType)
        assertEquals(rest.kcal, journal.load(date).target?.kcal)
        journal.update(date) { it.copy(dayType = DayType.TRAINING, target = training) }
        val reopened = Journal(folder.root)
        assertEquals(DayType.TRAINING, reopened.load(date).dayType)
        assertEquals(training.kcal, reopened.load(date).target?.kcal)
        val tomorrow = reopened.load(date.plusDays(1))
        assertEquals(DayType.REST, tomorrow.dayType)
        assertEquals(rest.kcal, tomorrow.target?.kcal)
        assertEquals(DayType.NO_LIFT_DAILY, plan.copy(hasLifting = false).defaultDayType)
    }

    @Test
    fun sameDayChangesAndLegacyRevisionsSurviveRestoreAndRetry() {
        val journal = Journal(folder.root)
        val target = Target.fromRatio(1800.toBigDecimal(), parseMeal("5/3/2")!!.raw)
        val plan = PlanEntry(effectiveDate = date.minusDays(1), createdAtEpochMs = 1000,
            trainingTarget = target, restTarget = target, noLiftTarget = target)
        val reading = MeasurementEntry(date = date, heightCm = 170.toBigDecimal(), weightKg = 68.toBigDecimal(), createdAtEpochMs = 1)
        val oldReadings = ProfileMarkdown.encodeMeasurements(listOf(reading), "旧备注").replace(" ts=1 ", " ")
        journal.importMarkdownMap(mapOf("profile/measurements.md" to oldReadings))
        assertEquals(0L, journal.loadMeasurements().single().createdAtEpochMs)
        journal.savePlanAndApplyToDate(plan, null, plan.effectiveDate)
        journal.recordMeasurement(date, 171.toBigDecimal(), 68.toBigDecimal())
        journal.recordMeasurement(date, 172.toBigDecimal(), 68.toBigDecimal())
        val revision = plan.copy(effectiveDate = date, createdAtEpochMs = 2000, age = 27)
        journal.savePlanAndApplyToDate(revision, null, date)
        journal.savePlanAndApplyToDate(revision, null, date)
        assertEquals(172.toBigDecimal(), journal.load(date).body?.heightCm)
        assertEquals(172.toBigDecimal(), journal.load(date.plusDays(1)).body?.heightCm)
        val restored = Journal(folder.newFolder("restore"))
        repeat(2) { restored.importMarkdownMap(journal.exportAllMarkdownFiles()) }
        assertEquals(listOf("170", "171", "172"), restored.loadMeasurements().map { it.heightCm.display() })
        assertEquals(listOf(26, 27), restored.loadPlans().map { it.age })
        assertEquals(26, EffectivePlanResolver.planEffectiveOn(restored.loadPlans(), date.minusDays(1))?.age)
        assertEquals(27, EffectivePlanResolver.planEffectiveOn(restored.loadPlans(), date)?.age)
        assertTrue(restored.exportAllMarkdownFiles().getValue("profile/measurements.md").endsWith("旧备注"))
    }

    @Test
    fun damagedProfileAndPartialBackupCannotOverwriteExistingData() {
        val journal = Journal(folder.root)
        val file = File(folder.root, "profile/measurements.md")
        file.parentFile!!.mkdirs()
        val broken = "<!-- cpf:measurements-v1 count=1 -->\n---\n保留记录"
        file.writeText(broken)
        assertTrue(runCatching { journal.recordMeasurement(date, 170.toBigDecimal(), 68.toBigDecimal()) }.isFailure)
        assertEquals(broken, file.readText())
        val other = Journal(folder.newFolder("partial"))
        val invalidBackup = mapOf("profile/measurements.md" to ProfileMarkdown.encodeMeasurements(emptyList()),
            "profile/plans.md" to "缺少元数据\n---\n")
        assertTrue(runCatching { other.importMarkdownMap(invalidBackup) }.isFailure)
        assertTrue(other.exportAllMarkdownFiles().isEmpty())
    }

    @Test
    fun themePreferenceRoundTripsAndOldPreferenceDefaultsToSystem() {
        for (theme in ThemeMode.entries) {
            val encoded = ProfileMarkdown.encodePreferences(UserPreferences(themeMode = theme))
            assertEquals(theme, ProfileMarkdown.decodePreferences(encoded).first.themeMode)
        }
        val legacy = ProfileMarkdown.encodePreferences(UserPreferences()).replace(" theme=SYSTEM", "")
        assertEquals(ThemeMode.SYSTEM, ProfileMarkdown.decodePreferences(legacy).first.themeMode)
        val unknown = ProfileMarkdown.encodePreferences(UserPreferences()).replace("theme=SYSTEM", "theme=FUTURE")
        assertEquals(ThemeMode.SYSTEM, ProfileMarkdown.decodePreferences(unknown).first.themeMode)
    }

    @Test
    fun dayTypeOnlyConflictKeepsBothSnapshots() {
        val journal = Journal(folder.root)
        val local = journal.update(date) { it.copy(dayType = DayType.REST) }
        val imported = local.copy(dayType = DayType.TRAINING)
        val backup = mapOf("journal/2026/12/$date.md" to DayMarkdown.encode(imported))
        val conflict = journal.importMarkdownMap(backup).conflicts.single()
        assertEquals(DayType.REST, journal.load(date).dayType)
        journal.resolveConflict(conflict, true)
        assertEquals(DayType.TRAINING, journal.load(date).dayType)
        assertTrue(journal.exportAllMarkdownFiles().filterKeys { ".conflict-" in it }.values
            .any { DayMarkdown.decode(it).dayType == DayType.REST })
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

    @Test
    fun micronutrientExtrasSyntaxParsesAndRoundTripsMarkdown() {
        val aiReply = """
            拆解：米饭 200g，熟瘦牛肉 120g，炒菜油 8g
            ```text
            60/30/10 #牛肉饭 | 纤维:4.5g 油:8g 盐:2.5g 钠:980mg 维:缺维C/少绿叶菜 氨:完全(牛肉)
            ```
        """.trimIndent()
        val parsed = parseMeal(aiReply)
        assertNotNull(parsed)
        assertEquals("60/30/10", parsed!!.raw.displaySlash())
        assertEquals("牛肉饭", parsed.note)
        assertEquals("4.5", parsed.extras.fiberG?.display())
        assertEquals("8", parsed.extras.oilG?.display())
        assertEquals("2.5", parsed.extras.saltG?.display())
        assertEquals("980", parsed.extras.sodiumMg?.display(0))
        assertEquals("缺维C/少绿叶菜", parsed.extras.vitamins)
        assertEquals("完全(牛肉)", parsed.extras.aminoAcids)

        val journal = Journal(folder.root)
        val meal = Meal(parsed.raw, parsed.note, LocalTime.of(12, 30), BigDecimal("1.20"), extras = parsed.extras)
        journal.update(date) { it.put(meal) }
        val restored = Journal(folder.root).load(date).meals.single()
        assertEquals("4.5", restored.extras.fiberG?.display())
        assertEquals("8", restored.extras.oilG?.display())
        assertEquals("2.5", restored.extras.saltG?.display())
        assertEquals("980", restored.extras.sodiumMg?.display(0))
        assertEquals("缺维C/少绿叶菜", restored.extras.vitamins)
        assertEquals("完全(牛肉)", restored.extras.aminoAcids)
        assertTrue(restored.toEditableInput().contains("| 纤维:4.5g"))
    }

    @Test
    fun scoredMealsSurviveBackupAndUseOnlyRatedMealsInDailyAverages() {
        val journal = Journal(folder.newFolder("ratings"))
        val meal = meal("60/30/10 #午饭", "12:00", "1.2")
        val first = parseMeal("60/30/10 | 膳食纤维评分:0 盐评分:5 氨基酸评分:3")!!.extras
        val second = parseMeal("30/15/5 | 膳食纤维评分:3")!!.extras
        journal.update(date) {
            it.put(meal.copy(extras = first))
                .put(meal.copy(id = UUID.randomUUID(), extras = second))
                .put(meal.copy(id = UUID.randomUUID(), extras = parseMealExtras("纤维:4g 盐:2g")))
        }
        val restored = Journal(folder.newFolder("restored"))
        restored.importMarkdownMap(journal.exportAllMarkdownFiles())
        val expected = mapOf(MealMetric.FIBER to 2, MealMetric.SALT to 5, MealMetric.AMINO to 3)
        assertEquals(expected, restored.listDaySummaries().single().dailyScores)
        val saved = restored.load(date).meals.single { it.id == meal.id }
        assertEquals(first, parseMeal(saved.toEditableInput())!!.extras)
        for (bad in listOf("-1", "6", "2.5", "2g", "")) {
            assertNull(parseMeal("1/2/3 | 盐评分:$bad"))
        }
        assertEquals(listOf("不足", "不足", "刚好", "刚好", "过多", "过多"),
            (0..5).map { ScoreBand.of(it).label })
        restored.update(date) { it.put(saved.copy(extras = second)) }
        assertEquals(1, restored.importMarkdownMap(journal.exportAllMarkdownFiles()).conflicts.size)
    }

    @Test
    fun guideHorizontalRulesAndPersonalNotesSurviveRoundTrip() {
        val bundled = "# 指南\n\n---\n\n## 第二节\n\n---\n"
        val note = "\r\n---\n我的批注  \r\n"
        val body = ReferenceMarkdown.body(bundled)
        assertTrue(body.contains("---\n\n## 第二节"))
        val copy = ReferenceMarkdown.encode(bundled, note)
        assertTrue(copy.contains(body))
        assertEquals(note, ReferenceMarkdown.note(copy))
        assertEquals(note, ReferenceMarkdown.note("# 旧副本\n---\n$note"))
    }

    @Test
    fun fuzzyHighlightsIncludeEachTermAndShareDifferencesUseEnergy() {
        val text = "饭前看基础代谢，再看饭前"
        val hits = FuzzyMatcher.highlightRanges(text, "饭前 BMR")
        assertEquals(listOf("饭前", "基础代谢", "饭前"), hits.map { text.substring(it) })
        val spaced = "减脂 · 午饭前练"
        assertEquals("减脂饭前", FuzzyMatcher.highlightRanges(spaced, "减脂饭前")
            .joinToString("") { spaced.substring(it) })
        val target = Target.fromRatio(2000.toBigDecimal(), parseMeal("5/3/2")!!.raw)
        val macros = parseMeal("50/25/0")!!.raw
        assertEquals(listOf("16.7", "3.3", "-20"), (0..2).map { macros.shareDifference(it, target)!!.display() })
        assertNull(Macros.ZERO.shareDifference(0, target))
    }

    @Test
    fun latexFormatterFuzzyMatcherAndPromptTrailingSupplementWork() {
        // LaTeX fraction & symbols
        val nodes = LatexMathFormatter.parseDisplayNodes("\\text{BMI} = \\frac{\\text{体重 (kg)}}{\\text{身高 (m)}^2}")
        assertEquals(2, nodes.size)
        assertTrue(nodes[0] is MathNode.Plain)
        assertTrue(nodes[1] is MathNode.Fraction)
        val frac = nodes[1] as MathNode.Fraction
        assertEquals("体重 (kg)", frac.numerator)
        assertEquals("身高 (m)²", frac.denominator)

        // Fuzzy matcher: exact > subsequence > synonym
        val exact = FuzzyMatcher.score("表 5：减脂 · 晚饭前练", "晚饭前")
        val subseq = FuzzyMatcher.score("表 5：减脂 · 晚饭前练", "减脂饭前")
        val syn = FuzzyMatcher.score("Mifflin 基础代谢预测方程", "bmr")
        assertTrue(exact > subseq)
        assertTrue(subseq > 0)
        assertTrue(syn > 0)
        assertEquals(0, FuzzyMatcher.score("表 16：有氧热量消耗", "xyz不存在"))

        // Prompt ends with ---\n user supplement zone for voice input
        assertTrue(AiPromptDefaults.DEFAULT_PROMPT.contains("\n---\n"))
        assertTrue(AiPromptDefaults.DEFAULT_PROMPT.endsWith("\n"))
        assertTrue(AiPromptDefaults.DEFAULT_PROMPT.contains("膳食纤维评分:"))

        // Daily tips & dynamic cardio guidance
        val tip = SongSongKnowledgeBase.dailyTipFor(date)
        assertTrue(tip.quote.isNotBlank() && tip.refPath.startsWith("好人松松/"))
        assertTrue(SongSongKnowledgeBase.cardioGuidanceFor(Phase.CUTTING, BigDecimal("65")).contains("2 小时"))
        assertTrue(SongSongKnowledgeBase.cardioGuidanceFor(Phase.CUTTING, BigDecimal("88")).contains("不做有氧"))
    }

    @Test
    fun referenceMealSlotCardsAndProfileFilterWork() {
        val sampleMd = """
            ## 三、力训日分餐执行（绿表）
            #### ①早饭=练前餐
            - **本餐配额占比**：碳水 __ g（全天15%） ｜ 蛋白质 __ g（全天20%）
            - **用餐提示**：吃了早饭就开练
            - **等价碳水（任选一种）**：吐司面包 __ g ／ 熟米饭 __ g
            - **等价蛋白质（任选一种）**：熟瘦肉 __ g
            ## 四、休息日分餐执行（蓝表）
            #### ①早饭
            - **本餐配额占比**：碳水 __ g（全天20%） ｜ 蛋白质 __ g（全天20%）
        """.trimIndent()
        val allCards = ReferenceCatalog.extractMealSlotCards(sampleMd, 0)
        assertEquals(2, allCards.size)
        assertEquals(BigDecimal("15"), allCards[0].carbPct)
        assertEquals(1, ReferenceCatalog.extractMealSlotCards(sampleMd, 1).size)
        assertEquals(1, ReferenceCatalog.extractMealSlotCards(sampleMd, 2).size)

        val cutNoLift = ReferenceCatalog.recommendedSheetsFor(Phase.CUTTING, false)
        assertTrue(cutNoLift.any { it.sheetNumber == 8 })
        assertTrue(cutNoLift.none { it.sheetNumber == 1 })
        assertTrue(cutNoLift.none { it.sheetNumber == 9 })
    }
}
