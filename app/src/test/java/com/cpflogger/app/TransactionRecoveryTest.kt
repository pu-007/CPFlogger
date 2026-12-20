package com.cpflogger.app

import com.cpflogger.app.data.*
import com.cpflogger.app.domain.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

class TransactionRecoveryTest {
    @get:Rule val temp = TemporaryFolder()

    @Test fun partiallyAppliedPhotoAndFoodBatchRecoversAllReferencesOnce() {
        val fixture = Journal(temp.newFolder())
        val date = LocalDate.parse("2026-12-20")
        val meal = parseMeal("1/12/10 #两个鸡蛋")!!.toMeal(LocalTime.NOON, BigDecimal.ONE).copy(photos = listOf(java.util.UUID.randomUUID()))
        val note = "\r\n---\r\n\n第二段  "
        fixture.updateWithFavorites(date, emptyMap(), setOf(meal.items.single().id)) { it.put(meal).copy(note = note) }
        val root = temp.newFolder()
        val photo = File(root, "attachments/${meal.photos.single()}.jpg")
        photo.parentFile!!.mkdirs()
        photo.writeBytes(byteArrayOf(1,2,3))
        val log = File(root, ".tx/pending-commit.txt")
        val staged = fixture.exportAllMarkdownFiles().entries.mapIndexed { index, (path, text) ->
            val target = File(root, path)
            val file = File(root, "$path.tx${index+1}.tmp")
            file.parentFile!!.mkdirs()
            file.writeText(text)
            "$file\t$target"
        }
        AtomicFiles.writeAtomic(log, (listOf("$photo.tx0.tmp\t$photo") + staged).joinToString("\n"))
        repeat(2) {
            val recovered = Journal(root)
            assertEquals(fixture.exportAllMarkdownFiles(), recovered.exportAllMarkdownFiles())
            val day = recovered.load(date)
            assertEquals(note, day.note)
            assertEquals(recovered.foods().single().id, day.meals.single().items.single().ref!!.food)
            assertEquals(meal.photos, day.meals.single().photos)
            assertTrue(photo.isFile)
            assertFalse(log.exists())
        }
    }

    @Test fun incompleteRecoveryCannotBeOverwrittenByLaterCommit() {
        val root = temp.newFolder()
        val file = File(root, "first.md")
        val staged = File(root, "first.md.tx0.tmp")
        val log = File(root, ".tx/pending-commit.txt")
        staged.writeText("待恢复")
        val original = "$staged\t$file\n$root/missing.md.tx1.tmp\t$root/missing.md"
        AtomicFiles.writeAtomic(log, original)
        assertThrows(IllegalArgumentException::class.java) { AtomicFiles.commitBatch(root, listOf(file to "新写入")) }
        assertEquals(original, log.readText())
        assertEquals("待恢复", staged.readText())
        assertFalse(file.exists())
    }
}
