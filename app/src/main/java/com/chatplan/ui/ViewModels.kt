package com.chatplan.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.chatplan.ai.parseExtracted
import com.chatplan.core.Pipeline
import com.chatplan.core.Prefs
import com.chatplan.core.dataStore
import com.chatplan.dao
import com.chatplan.data.CandidateState
import com.chatplan.data.DetectedCandidate
import com.chatplan.data.MonitoredSource
import com.chatplan.data.Schedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/** 홈·캘린더·감지함·상세 화면 */
class MainViewModel(private val app: Application) : AndroidViewModel(app) {
    private val dao = app.dao

    val upcoming = dao.upcoming(LocalDate.now().toString())
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val waitingCount = dao.candidates(CandidateState.WAITING).map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    fun month(ym: YearMonth): Flow<List<Schedule>> = dao.between(ym.atDay(1).toString(), ym.atEndOfMonth().toString())
    fun candidates(states: List<String>) = dao.candidates(states)
    fun schedule(id: Long) = dao.scheduleFlow(id)
    suspend fun candidate(id: Long) = dao.candidate(id)

    fun register(c: DetectedCandidate) = bg { Pipeline.register(app, c) }
    fun ignore(c: DetectedCandidate) = bg { Pipeline.ignore(app, c) }
    fun retry() = bg { Pipeline.retryPending(app) }
    fun deleteIgnored() = bg { dao.deleteIgnored() }
    fun delete(s: Schedule) = bg { Pipeline.delete(app, s) }

    private fun bg(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }
}

/** 등록/수정 화면. 내비게이션 인자: id(수정할 일정), cand(감지 후보), date(캘린더에서 고른 날짜) */
class EditViewModel(private val app: Application, handle: SavedStateHandle) : AndroidViewModel(app) {
    private val id: Long = handle["id"] ?: 0L
    private val candidateId: Long = handle["cand"] ?: 0L
    private var base: Schedule? = null
    private var candidate: DetectedCandidate? = null

    val form = FormState()
    var loaded by mutableStateOf(false)
        private set
    val isNew get() = id == 0L

    init {
        viewModelScope.launch {
            form.remind = Prefs.remind(app)
            handle.get<String>("date")?.takeIf { it.isNotEmpty() }?.let { form.date = LocalDate.parse(it) }
            if (id != 0L) app.dao.schedule(id)?.let { base = it; form.fill(it) }
            if (candidateId != 0L) app.dao.candidate(candidateId)?.let { c ->
                candidate = c
                val ex = c.aiResultJson?.let { runCatching { parseExtracted(it) }.getOrNull() }
                if (ex != null && ex.hasSchedule) { form.fill(ex) } else { form.memo = c.originalText }
            }
            loaded = true
        }
    }

    suspend fun conflict() = Pipeline.findConflict(app, form.date.toString(), form.start, form.end, id)

    fun save(onDone: () -> Unit) {
        viewModelScope.launch {
            var s = form.toSchedule(base)
            candidate?.takeIf { base == null }?.let { s = s.copy(sourceApp = it.sourceApp, sourceRoom = it.sourceRoom, candidateId = it.id) }
            Pipeline.saveSchedule(app, s, candidate)
            onDone()
        }
    }
}

/** 설정·감지 대상 설정 화면 */
class SettingsViewModel(private val app: Application) : AndroidViewModel(app) {
    private val dao = app.dao
    val prefs = app.dataStore.data.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    val sources = dao.sources().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    fun <T> set(key: Preferences.Key<T>, value: T) {
        viewModelScope.launch { Prefs.set(app, key, value) }
    }

    fun toggle(s: MonitoredSource) {
        viewModelScope.launch { dao.update(s.copy(enabled = !s.enabled)) }
    }

    fun addRoom(appRow: MonitoredSource, name: String) {
        viewModelScope.launch {
            dao.insert(MonitoredSource(packageName = appRow.packageName, appName = appRow.appName, roomName = name.trim(), enabled = true))
        }
    }

    fun delete(s: MonitoredSource) {
        viewModelScope.launch { dao.delete(s) }
    }

    fun deleteIgnored() {
        viewModelScope.launch { dao.deleteIgnored() }
    }
}
