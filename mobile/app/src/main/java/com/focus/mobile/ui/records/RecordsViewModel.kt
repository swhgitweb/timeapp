package com.focus.mobile.ui.records

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.mobile.data.Repo
import com.focus.mobile.data.model.SessionUpdateReq
import com.focus.mobile.data.model.SessionVo
import com.focus.mobile.data.toUserMessage
import com.focus.mobile.util.localDateTime
import kotlinx.coroutines.launch
import java.time.LocalDate

data class RecordGroup(val date: LocalDate, val items: List<SessionVo>)

class RecordsViewModel : ViewModel() {

    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var groups by mutableStateOf<List<RecordGroup>>(emptyList())
        private set
    var totalCount by mutableStateOf(0)
        private set
    var message by mutableStateOf<String?>(null)

    var editing by mutableStateOf<SessionVo?>(null)

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val list = Repo.sessions(limit = 200)
                totalCount = list.size
                groups = list
                    .filter { localDateTime(it.startedAt) != null }
                    .groupBy { localDateTime(it.startedAt)!!.toLocalDate() }
                    .toSortedMap(compareByDescending { it })
                    .map { (date, items) -> RecordGroup(date, items.sortedByDescending { it.startedAt }) }
            } catch (e: Exception) {
                error = e.toUserMessage()
            } finally {
                loading = false
            }
        }
    }

    fun save(session: SessionVo, title: String, note: String) {
        viewModelScope.launch {
            try {
                Repo.updateSession(
                    session.id,
                    SessionUpdateReq(
                        taskId = session.taskId,
                        habitId = session.habitId,
                        taskTitle = title.trim().take(100),
                        note = note.trim().take(2000),
                        startedAt = session.startedAt,
                        endedAt = session.endedAt,
                        durationSec = session.durationSec,
                        pausedSec = session.pausedSec,
                        version = session.version,
                    ),
                )
                editing = null
                message = "已保存"
                load()
            } catch (e: Exception) {
                message = e.toUserMessage()
            }
        }
    }

    fun delete(session: SessionVo) {
        viewModelScope.launch {
            try {
                Repo.deleteSession(session.id)
                editing = null
                message = "已删除"
                load()
            } catch (e: Exception) {
                message = e.toUserMessage()
            }
        }
    }

    fun clearMessage() {
        message = null
    }
}
