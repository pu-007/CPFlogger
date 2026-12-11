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
import com.cpflogger.app.domain.UserPreferences
import java.time.DayOfWeek
import java.time.Duration
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.TimeUnit

object SafBackupHelper {

    fun exportToTree(context: Context, treeUri: Uri, files: Map<String, String>): Int {
        val rootDir = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("无法打开所选文件夹")
        val exportRoot = rootDir.findFile("CPFlogger-Backup")?.takeIf { it.isDirectory }
            ?: rootDir.createDirectory("CPFlogger-Backup")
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
        return count
    }

    fun readMarkdownTree(context: Context, treeUri: Uri): Map<String, String> {
        val rootDir = DocumentFile.fromTreeUri(context, treeUri)
            ?: throw IllegalStateException("无法读取所选文件夹")
        val actualRoot = rootDir.findFile("CPFlogger-Backup")?.takeIf { it.isDirectory } ?: rootDir
        val map = linkedMapOf<String, String>()

        fun walk(dir: DocumentFile, prefix: String) {
            for (child in dir.listFiles()) {
                val name = child.name ?: continue
                val nextPath = if (prefix.isEmpty()) name else "$prefix/$name"
                if (child.isDirectory) {
                    walk(child, nextPath)
                } else if (name.endsWith(".md", ignoreCase = true)) {
                    requireNotNull(context.contentResolver.openInputStream(child.uri)) { "无法读取 $nextPath" }.bufferedReader(Charsets.UTF_8).use {
                        map[nextPath] = it.readText()
                    }
                }
            }
        }

        walk(actualRoot, "")
        return map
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

object ReminderScheduler {
    private const val WORK_NAME = "cpf_weekly_weight_reminder"

    fun sync(context: Context, prefs: UserPreferences) {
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
