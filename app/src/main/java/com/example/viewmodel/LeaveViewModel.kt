package com.example.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.LeaveRepository
import com.example.data.userFriendlyFirestoreError
import com.example.model.ApprovalStep
import com.example.model.DateUtils
import com.example.model.DecisionStatus
import com.example.model.Employee
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.model.ReportFilter
import com.example.model.ReportSummary
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ReportUiData(
    val filter: ReportFilter,
    val filteredRequests: List<LeavePermitRequest>,
    val summary: ReportSummary,
    val availableDepartments: List<String>
)

class LeaveViewModel(
    private val repository: LeaveRepository,
    private val currentUserId: String
) : ViewModel() {

    val employeesState: StateFlow<UiState<List<Employee>>> =
        repository.observeEmployees(currentUserId)
            .map<List<Employee>, UiState<List<Employee>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(userFriendlyFirestoreError(firestoreError ?: error)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val requestsState: StateFlow<UiState<List<LeavePermitRequest>>> =
        repository.observeRequests(currentUserId)
            .map<List<LeavePermitRequest>, UiState<List<LeavePermitRequest>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                emit(UiState.Error(userFriendlyFirestoreError(firestoreError ?: error)))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    private val _reportFilter = MutableStateFlow(ReportFilter())
    val reportFilter: StateFlow<ReportFilter> = _reportFilter.asStateFlow()

    val reportData: StateFlow<ReportUiData> = combine(
        requestsState,
        _reportFilter
    ) { state, filter ->
        val allRequests = (state as? UiState.Success)?.data ?: emptyList()
        val depts = allRequests.map { it.department }.filter { it.isNotBlank() }.distinct().sorted()
        val filtered = allRequests.filter { req ->
            val inPeriod = DateUtils.overlapsPeriod(
                reqStart = req.startDate,
                reqEnd = req.endDate,
                periodFrom = filter.periodFrom,
                periodTo = filter.periodTo
            )
            val matchKind = filter.kindFilter == null || req.kindEnum == filter.kindFilter
            val matchStatus = filter.statusFilter == null || req.statusEnum == filter.statusFilter
            val matchDept = filter.departmentFilter.isBlank() || req.department == filter.departmentFilter
            val q = filter.searchQuery.trim()
            val matchSearch = q.isEmpty() ||
                req.employeeCode.contains(q, ignoreCase = true) ||
                req.employeeName.contains(q, ignoreCase = true) ||
                req.requestType.contains(q, ignoreCase = true) ||
                req.department.contains(q, ignoreCase = true)

            inPeriod && matchKind && matchStatus && matchDept && matchSearch
        }

        val summary = ReportSummary(
            totalRecords = filtered.size,
            leaveCount = filtered.count { it.kindEnum == RecordKind.LEAVE },
            permitCount = filtered.count { it.kindEnum == RecordKind.PERMIT },
            totalDays = filtered.sumOf { it.durationDays },
            totalPermitHours = filtered.filter { it.kindEnum == RecordKind.PERMIT }.sumOf { it.permitHours },
            approvedCount = filtered.count { it.statusEnum == DecisionStatus.APPROVED },
            rejectedCount = filtered.count { it.statusEnum == DecisionStatus.REJECTED },
            pendingCount = filtered.count { it.statusEnum == DecisionStatus.PENDING }
        )

        ReportUiData(
            filter = filter,
            filteredRequests = filtered,
            summary = summary,
            availableDepartments = depts
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = ReportUiData(
            filter = ReportFilter(),
            filteredRequests = emptyList(),
            summary = ReportSummary(),
            availableDepartments = emptyList()
        )
    )

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    fun updatePeriod(from: String, to: String) {
        val safeFrom = if (DateUtils.isValidIsoDate(from)) from else _reportFilter.value.periodFrom
        val safeTo = if (DateUtils.isValidIsoDate(to)) to else _reportFilter.value.periodTo
        val finalFrom = minOf(safeFrom, safeTo)
        val finalTo = maxOf(safeFrom, safeTo)
        _reportFilter.update { it.copy(periodFrom = finalFrom, periodTo = finalTo) }
    }

    fun setKindFilter(kind: RecordKind?) {
        _reportFilter.update { it.copy(kindFilter = kind) }
    }

    fun setStatusFilter(status: DecisionStatus?) {
        _reportFilter.update { it.copy(statusFilter = status) }
    }

    fun setDepartmentFilter(department: String) {
        _reportFilter.update { it.copy(departmentFilter = department) }
    }

    fun setReportSearchQuery(query: String) {
        _reportFilter.update { it.copy(searchQuery = query) }
    }

    fun resetReportFilters() {
        _reportFilter.value = ReportFilter()
    }

    fun saveEmployee(employee: Employee, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveEmployee(employee)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit(if (employee.id.isBlank()) "تم إضافة العامل بنجاح" else "تم تحديث بيانات العامل")
                onSuccess()
            }.onFailure { err ->
                _messages.tryEmit(userFriendlyFirestoreError(err))
            }
        }
    }

    fun deleteEmployee(employeeId: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteEmployee(employeeId)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("تم حذف سجل العامل")
            }.onFailure { err ->
                _messages.tryEmit(userFriendlyFirestoreError(err))
            }
        }
    }

    fun saveRequest(request: LeavePermitRequest, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.saveRequest(request)
            _isBusy.value = false
            result.onSuccess {
                val label = if (request.kindEnum == RecordKind.PERMIT) "التصريح" else "الإجازة"
                _messages.tryEmit(if (request.id.isBlank()) "تم حفظ طلب $label بنجاح" else "تم تحديث طلب $label")
                onSuccess()
            }.onFailure { err ->
                _messages.tryEmit(userFriendlyFirestoreError(err))
            }
        }
    }

    fun updateWorkflowSteps(
        requestId: String,
        steps: List<ApprovalStep>,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.updateWorkflowSteps(requestId, steps)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("تم حفظ قرارات الإدارات بنجاح")
                onSuccess()
            }.onFailure { err ->
                _messages.tryEmit(userFriendlyFirestoreError(err))
            }
        }
    }

    fun deleteRequest(requestId: String, onSuccess: () -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.deleteRequest(requestId)
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("تم حذف السجل")
                onSuccess()
            }.onFailure { err ->
                _messages.tryEmit(userFriendlyFirestoreError(err))
            }
        }
    }

    fun seedDemoRecords() {
        viewModelScope.launch {
            _isBusy.value = true
            val result = repository.seedDemoRecords()
            _isBusy.value = false
            result.onSuccess {
                _messages.tryEmit("تم إضافة نماذج تجريبية للإجازات والتصاريح والعاملين")
            }.onFailure { err ->
                _messages.tryEmit(userFriendlyFirestoreError(err))
            }
        }
    }

    fun notifyMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    private companion object {
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
