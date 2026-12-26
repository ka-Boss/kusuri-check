package com.example.kusuricheck.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.kusuricheck.data.DayMark
import com.example.kusuricheck.data.Dose
import com.example.kusuricheck.data.GroupWithMeds
import com.example.kusuricheck.data.MedGroup
import com.example.kusuricheck.data.Medicine
import com.example.kusuricheck.data.Repo
import com.example.kusuricheck.reminder.Notifications
import com.example.kusuricheck.reminder.ReminderScheduler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = Repo(app)

    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today

    val groups: StateFlow<List<GroupWithMeds>?> =
        repo.groupsFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** 今日の回分。読み込み中は null（「今日は飲まない日」と誤って出さないため） */
    val doses: StateFlow<List<Dose>?> =
        _today.flatMapLatest { repo.dosesFlow(it) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _canExact = MutableStateFlow(true)
    val canExact: StateFlow<Boolean> = _canExact

    private val _canNotify = MutableStateFlow(true)
    val canNotify: StateFlow<Boolean> = _canNotify

    // カレンダー（開いているセット・表示中の月・選んだ日）
    private val _calendarGroup = MutableStateFlow<Long?>(null)
    val calendarGroup: StateFlow<Long?> = _calendarGroup

    private val _calendarMonth = MutableStateFlow(YearMonth.now())
    val calendarMonth: StateFlow<YearMonth> = _calendarMonth

    private val _selectedDay = MutableStateFlow(LocalDate.now())
    val selectedDay: StateFlow<LocalDate> = _selectedDay

    val calendarMarks: StateFlow<Map<LocalDate, DayMark>> =
        combine(_calendarGroup, _calendarMonth) { g, m -> g to m }
            .flatMapLatest { (g, m) -> if (g == null) flowOf(emptyMap()) else repo.monthFlow(g, m) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** 選んだ日の、開いているセットの回分 */
    val selectedDoses: StateFlow<List<Dose>> =
        combine(_calendarGroup, _selectedDay) { g, d -> g to d }
            .flatMapLatest { (g, d) ->
                if (g == null) flowOf(emptyList()) else repo.dosesFlow(d).map { list -> list.filter { it.group.group.id == g } }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** 画面に戻ってきたとき：日付と許可の状態を取り直し、予約を確認する */
    fun refresh() {
        val app = getApplication<Application>()
        _today.value = LocalDate.now()
        _canExact.value = ReminderScheduler.canScheduleExact(app)
        _canNotify.value = Notifications.canNotify(app)
        viewModelScope.launch { ReminderScheduler.scheduleAll(app) }
    }

    /** 薬1つのチェック */
    fun toggleMed(dose: Dose, med: Medicine) = viewModelScope.launch {
        repo.setMedTaken(dose.group.group.id, med.id, dose.time, !dose.isTaken(med), dose.date)
    }

    /** その回をまとめてチェック（全部飲んでいたら外す） */
    fun toggleDose(dose: Dose) = viewModelScope.launch {
        repo.setDoseTaken(dose.group.group.id, dose.time, !dose.taken, dose.date)
    }

    fun save(group: MedGroup, meds: List<Medicine>) = viewModelScope.launch { repo.save(group, meds) }

    fun delete(group: MedGroup) = viewModelScope.launch {
        if (_calendarGroup.value == group.id) _calendarGroup.value = null
        repo.delete(group)
    }

    fun openCalendar(groupId: Long) {
        _calendarGroup.value = groupId
        _calendarMonth.value = YearMonth.now()
        _selectedDay.value = LocalDate.now()
    }

    fun closeCalendar() { _calendarGroup.value = null }

    fun moveMonth(delta: Long) { _calendarMonth.value = _calendarMonth.value.plusMonths(delta) }

    fun selectDay(date: LocalDate) { _selectedDay.value = date }
}
