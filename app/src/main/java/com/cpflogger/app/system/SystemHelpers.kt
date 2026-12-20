package com.cpflogger.app.system

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.documentfile.provider.DocumentFile
import androidx.work.*
import com.cpflogger.app.MainActivity
import com.cpflogger.app.R
import com.cpflogger.app.data.DayMarkdown
import com.cpflogger.app.data.ImportSummary
import com.cpflogger.app.data.Journal
import com.cpflogger.app.attachment
import com.cpflogger.app.domain.UserPreferences
import com.cpflogger.app.domain.Guidance
import com.cpflogger.app.domain.dietDate
import com.cpflogger.app.domain.habitsFor
import com.cpflogger.app.domain.pendingHabit
import com.cpflogger.app.ai.habitDays
import android.graphics.BitmapFactory
import java.io.File
import java.util.UUID
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

object SafBackupHelper {

    fun exportToTree(context: Context, treeUri: Uri, files: Map<String, String>, includePhotos: Boolean): String {
        val rootDir = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("无法打开所选文件夹")
        val folder = if (rootDir.findFile("CPFlogger-Backup") == null) "CPFlogger-Backup" else "CPFlogger-Backup-${System.currentTimeMillis()}"
        val exportRoot = rootDir.createDirectory(folder)
            ?: throw IllegalStateException("无法创建导出目录")

        var count = 0
        for ((relPath, content) in files) {
            val segments = relPath.split('/').filter { it.isNotBlank() }
            if (segments.isEmpty()) continue
            var dir = exportRoot
            for (folderName in segments.dropLast(1)) {
                dir = dir.findFile(folderName)?.takeIf { it.isDirectory }
                    ?: dir.createDirectory(folderName)
                    ?: throw IllegalStateException("无法创建子目录 $folderName")
            }
            val fileName = segments.last()
            val targetDoc = dir.findFile(fileName)
                ?: dir.createFile("text/markdown", fileName)
                ?: throw IllegalStateException("无法写入文件 $fileName")
            requireNotNull(context.contentResolver.openOutputStream(targetDoc.uri, "wt")) { "无法写入 $fileName" }.use { out ->
                out.write(content.toByteArray(Charsets.UTF_8))
                out.flush()
            }
            count++
        }
        var pictures = 0
        if (includePhotos) {
            val ids = files.filterKeys { it.startsWith("journal/") && ".conflict" !in it }.values
                .flatMap { DayMarkdown.decode(it).meals }.flatMap { it.photos }.distinct()
            val dir = exportRoot.createDirectory("attachments") ?: error("无法创建餐照目录")
            for (id in ids) {
                val source = context.attachment(id)
                if (!source.isFile) continue
                val doc = dir.createFile("image/jpeg","$id.jpg") ?: error("无法创建餐照")
                requireNotNull(context.contentResolver.openOutputStream(doc.uri,"wt")).use { out ->
                    source.inputStream().use { it.copyTo(out) }
                }
                pictures++
            }
        }
        return "已导出 $count 份文档和 $pictures 张餐照到 ${exportRoot.name}"
    }

    fun importTree(context: Context, treeUri: Uri, journal: Journal): ImportSummary {
        val rootDir = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("无法读取所选文件夹")
        val actualRoot = rootDir.listFiles().filter { it.isDirectory && it.name?.matches(Regex("CPFlogger-Backup(-[0-9]+)?")) == true }
            .maxByOrNull { it.name.orEmpty() } ?: rootDir
        val map = linkedMapOf<String, String>()
        val photos = mutableMapOf<UUID, File>()
        val tempDir = File(context.cacheDir,"restore-${UUID.randomUUID()}")
        var remaining = 32 * 1024 * 1024

        fun walk(dir: DocumentFile, prefix: String) {
            require(prefix.count { it == '/' } < 12)
            for (child in dir.listFiles()) {
                val name = child.name ?: continue
                require('/' !in name && name !in listOf(".","..") && name.none(Char::isISOControl))
                val nextPath = if (prefix.isEmpty()) name else "$prefix/$name"
                if (child.isDirectory) {
                    walk(child, nextPath)
                } else if (prefix == "attachments" && name.endsWith(".jpg")) {
                    val id = runCatching { UUID.fromString(name.removeSuffix(".jpg")) }.getOrNull() ?: continue
                    if (name != "$id.jpg") continue
                    tempDir.mkdirs()
                    val file = File(tempDir,name)
                    requireNotNull(context.contentResolver.openInputStream(child.uri)).use { input ->
                        file.outputStream().use { out ->
                            val buffer = ByteArray(8192)
                            var size = 0
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                size += read
                                require(size <= 4_194_304)
                                out.write(buffer,0,read)
                            }
                        }
                    }
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.path,bounds)
                    require(bounds.outMimeType == "image/jpeg" && bounds.outWidth in 1..1440 && bounds.outHeight in 1..1440)
                    photos[id] = file
                } else if (name.endsWith(".md", ignoreCase = true)) {
                    requireNotNull(context.contentResolver.openInputStream(child.uri)).bufferedReader().use { input ->
                        map[nextPath] = buildString {
                            val buffer = CharArray(8192)
                            while (true) {
                                val read = input.read(buffer)
                                if (read < 0) break
                                remaining -= read
                                require(remaining >= 0)
                                append(buffer,0,read)
                            }
                        }
                    }
                }
            }
        }

        return try {
            walk(actualRoot, "")
            journal.importMarkdownMap(map,photos)
        } finally { tempDir.deleteRecursively() }
    }
}

class WeightReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        val channelId = "cpf_weight_reminder"
        nm.createNotificationChannel(
            NotificationChannel(channelId, "每周体重记录提醒", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("open_measurement", true)
        }
        val pi = PendingIntent.getActivity(
            applicationContext,
            1001,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("该记录这周的体重啦 🌱")
            .setContentText("早起空腹称一次就好，点进来 5 秒记完。")
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(1001, notification) }

        val dayOfWeek = inputData.getInt("dayOfWeek", 1)
        val hour = inputData.getInt("hour", 8)
        val minute = inputData.getInt("minute", 0)
        ReminderScheduler.scheduleNext(
            applicationContext,
            UserPreferences(
                reminderEnabled = true,
                reminderDayOfWeek = dayOfWeek,
                reminderTime = java.time.LocalTime.of(hour, minute),
            ),
            forceNextWeek = true,
        )
        return Result.success()
    }
}

class MealReminderWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val context = applicationContext
        val manager = context.getSystemService(NotificationManager::class.java)
        val options = context.getSharedPreferences("assistant", Context.MODE_PRIVATE)
        if (!manager.areNotificationsEnabled() || !options.getBoolean("patterns", true)) return Result.success()
        val now = ZonedDateTime.now()
        if (now.hour !in 8..21) return Result.success()
        val journal = Journal(context.filesDir)
        val prefs = journal.loadPreferences()
        if (prefs.guidance != Guidance.ACTIVE) return Result.success()
        val date = now.toLocalDateTime().dietDate(prefs.dayBoundary)
        if (options.getString("lastMealNotice", null) == date.toString()) return Result.success()
        val day = journal.load(date)
        val habits = journal.habitDays(date, 30, true).habitsFor(date, true, day.dayType)
        val habit = day.pendingHabit(habits, now.toLocalTime(), prefs.guidance, true) ?: return Result.success()
        val channel = "cpf_meal_review"
        manager.createNotificationChannel(NotificationChannel(channel, "用餐记录提示", NotificationManager.IMPORTANCE_LOW))
        val open = Intent(context, MainActivity::class.java).setAction(Intent.ACTION_VIEW).setData(Uri.parse("cpf://day/$date"))
        val pending = PendingIntent.getActivity(context, 1002, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notice = NotificationCompat.Builder(context, channel).setSmallIcon(R.mipmap.ic_launcher_round)
            .setContentTitle("要补记${habit.slot.label}吗？").setContentText("今天的安排有变化也没关系。")
            .setContentIntent(pending).setAutoCancel(true).build()
        if (options.getBoolean("patterns", true) && journal.loadPreferences().guidance == Guidance.ACTIVE) {
            runCatching { manager.notify(1002, notice) }.onSuccess { options.edit().putString("lastMealNotice", date.toString()).apply() }
        }
        return Result.success()
    }
}

object ReminderScheduler {
    private const val WORK_NAME = "cpf_weekly_weight_reminder"

    fun sync(context: Context, prefs: UserPreferences) {
        val work = WorkManager.getInstance(context)
        val learning = context.getSharedPreferences("assistant", Context.MODE_PRIVATE).getBoolean("patterns", true)
        if (prefs.guidance == Guidance.ACTIVE && learning) {
            work.enqueueUniquePeriodicWork("cpf_meal_review", ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<MealReminderWorker>(45, TimeUnit.MINUTES).build())
        } else {
            work.cancelUniqueWork("cpf_meal_review")
            context.getSystemService(NotificationManager::class.java).cancel(1002)
        }
        if (!prefs.reminderEnabled) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        } else {
            scheduleNext(context, prefs, forceNextWeek = false)
        }
    }

    fun scheduleNext(context: Context, prefs: UserPreferences, forceNextWeek: Boolean) {
        val now = ZonedDateTime.now()
        val targetDow = DayOfWeek.of(prefs.reminderDayOfWeek.coerceIn(1, 7))
        var candidate = now.with(TemporalAdjusters.nextOrSame(targetDow))
            .withHour(prefs.reminderTime.hour)
            .withMinute(prefs.reminderTime.minute)
            .withSecond(0)
            .withNano(0)
        if (forceNextWeek || !candidate.isAfter(now)) {
            candidate = candidate.plusWeeks(1)
        }
        val delayMs = Duration.between(now, candidate).toMillis().coerceAtLeast(60_000L)
        val data = workDataOf(
            "dayOfWeek" to prefs.reminderDayOfWeek,
            "hour" to prefs.reminderTime.hour,
            "minute" to prefs.reminderTime.minute,
        )
        val req = OneTimeWorkRequestBuilder<WeightReminderWorker>()
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .setInputData(data)
            .build()
        WorkManager.getInstance(context)
            .enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, req)
    }
}
