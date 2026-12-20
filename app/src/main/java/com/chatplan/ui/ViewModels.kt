package com.chatplan.ui

import android.app.Application
import android.net.Uri
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.chatplan.ai.extracted
import com.chatplan.core.Pipeline
import com.chatplan.core.Prefs
import com.chatplan.core.dataStore
import com.chatplan.dao
import com.chatplan.data.CandidateState
import com.chatplan.data.DetectedCandidate
import com.chatplan.data.MonitoredSource
import com.chatplan.data.Schedule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException
import java.time.LocalDate
import java.time.YearMonth

/** 화면 동작은 결과를 기다리지 않으므로 viewModelScope에서 실행만 한다. */
private fun ViewModel.launch(block: suspend () -> Unit) {
    viewModelScope.launch { block() }
}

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

    fun register(c: DetectedCandidate) = launch { Pipeline.register(app, c) }
    fun ignore(c: DetectedCandidate) = launch { Pipeline.ignore(app, c) }
    fun retry() = launch { Pipeline.retryPending(app) }
    fun deleteIgnored() = launch { dao.deleteIgnored() }
    fun delete(s: Schedule) = launch { Pipeline.delete(app, s) }

    /** 대화 내보내기 파일 분석 중 여부 (감지함 진행 표시) */
    var importing by mutableStateOf(false)
        private set

    fun importChat(uri: Uri) = launch {
        importing = true
        val msg = try {
            val (name, text) = withContext(Dispatchers.IO) {
                val name = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "대화 파일"
                name.removeSuffix(".txt") to app.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
            }
            val n = Pipeline.importChat(app, name, text)
            if (n == 0) "앞으로의 일정을 찾지 못했어요" else "일정 ${n}개를 찾았어요. 대기 탭에서 확인하세요"
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            "파일을 분석하지 못했어요. 네트워크를 확인해 주세요"
        } finally {
            importing = false
        }
        Toast.makeText(app, msg, Toast.LENGTH_LONG).show()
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
                val ex = c.extracted()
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

    fun <T> set(key: Preferences.Key<T>, value: T) = launch { Prefs.set(app, key, value) }
    fun toggle(s: MonitoredSource) = launch { dao.update(s.copy(enabled = !s.enabled)) }
    fun delete(s: MonitoredSource) = launch { dao.delete(s) }
    fun deleteIgnored() = launch { dao.deleteIgnored() }
    fun addRoom(appRow: MonitoredSource, name: String) = launch {
        dao.insert(MonitoredSource(packageName = appRow.packageName, appName = appRow.appName, roomName = name.trim(), enabled = true))
    }
}
