package com.cpflogger.app

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.cpflogger.app.data.Journal
import com.cpflogger.app.domain.Day
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class DayModel(app: Application) : AndroidViewModel(app) {
    private val journal = Journal(app.filesDir)
    val page = MutableStateFlow<Day?>(null)
    val busy = MutableStateFlow(false)
    val error = MutableStateFlow("")

    fun open(date: LocalDate) = commit(date, null) {}

    fun commit(date: LocalDate, change: ((Day) -> Day)?, done: () -> Unit) {
        if (busy.value) return
        busy.value = true
        viewModelScope.launch {
            try {
                page.value = withContext(Dispatchers.IO) {
                    if (change == null) journal.load(date) else journal.update(date, change)
                }
                error.value = ""
                done()
            } catch (_: Exception) {
                error.value = if (change == null) "这页暂时打不开，原文件还在。" else "这次没存好，请再试一次。"
            } finally { busy.value = false }
        }
    }
}
