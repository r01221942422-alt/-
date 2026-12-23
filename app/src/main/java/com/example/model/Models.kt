package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TimeZone
import kotlin.math.max

enum class RecordKind(val labelAr: String) {
    LEAVE("إجازة"),
    PERMIT("تصريح");

    companion object {
        fun fromRaw(raw: String): RecordKind =
            entries.firstOrNull { it.name == raw } ?: LEAVE
    }
}

enum class DecisionStatus(val labelAr: String) {
    PENDING("قيد الانتظار"),
    APPROVED("مقبول"),
    REJECTED("مرفوض");

    companion object {
        fun fromRaw(raw: String): DecisionStatus =
            entries.firstOrNull { it.name == raw } ?: PENDING
    }
}

@Keep
@IgnoreExtraProperties
data class Employee(
    @DocumentId val id: String = "",
    val userId: String = "",
    val code: String = "",
    val name: String = "",
    val department: String = "",
    val jobTitle: String = "",
    val annualBalance: Long = 21L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ApprovalStep(
    val stepOrder: Long = 1L,
    val departmentName: String = "",
    val decision: String = DecisionStatus.PENDING.name,
    val decidedBy: String = "",
    val decisionDate: String = "",
    val notes: String = ""
) {
    val decisionEnum: DecisionStatus
        get() = DecisionStatus.fromRaw(decision)

    fun toFirestoreMap(): Map<String, Any> = mapOf(
        "stepOrder" to stepOrder.coerceIn(1L, 6L),
        "departmentName" to departmentName.trim().take(80),
        "decision" to DecisionStatus.fromRaw(decision).name,
        "decidedBy" to decidedBy.trim().take(100),
        "decisionDate" to decisionDate.trim().take(10),
        "notes" to notes.trim().take(300)
    )

    fun formatForExcel(): String {
        val statusLabel = decisionEnum.labelAr
        val parts = mutableListOf(statusLabel)
        if (decidedBy.isNotBlank()) parts.add("بواسطة: $decidedBy")
        if (decisionDate.isNotBlank()) parts.add("بتاريخ: $decisionDate")
        if (notes.isNotBlank()) parts.add("ملاحظة: $notes")
        return parts.joinToString(" | ")
    }
}

@Keep
@IgnoreExtraProperties
data class LeavePermitRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val recordKind: String = RecordKind.LEAVE.name,
    val requestType: String = "",
    val employeeCode: String = "",
    val employeeName: String = "",
    val department: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val durationDays: Long = 1L,
    val permitTimeFrom: String = "",
    val permitTimeTo: String = "",
    val permitHours: Double = 0.0,
    val reason: String = "",
    val overallStatus: String = DecisionStatus.PENDING.name,
    val steps: List<ApprovalStep> = defaultWorkflowSteps(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val kindEnum: RecordKind
        get() = RecordKind.fromRaw(recordKind)

    val statusEnum: DecisionStatus
        get() = DecisionStatus.fromRaw(overallStatus)

    val sortedSteps: List<ApprovalStep>
        get() = steps.sortedBy { it.stepOrder }

    val permitTimeDisplay: String
        get() = if (kindEnum == RecordKind.PERMIT && permitTimeFrom.isNotBlank() && permitTimeTo.isNotBlank()) {
            val hrs = if (permitHours > 0) " (${formatHours(permitHours)} س)" else ""
            "$permitTimeFrom - $permitTimeTo$hrs"
        } else {
            "-"
        }
}

data class ReportFilter(
    val periodFrom: String = DateUtils.currentMonthStartIso(),
    val periodTo: String = DateUtils.currentMonthEndIso(),
    val kindFilter: RecordKind? = null,
    val statusFilter: DecisionStatus? = null,
    val departmentFilter: String = "",
    val searchQuery: String = ""
) {
    val periodLabel: String
        get() = "من $periodFrom إلى $periodTo"
}

data class ReportSummary(
    val totalRecords: Int = 0,
    val leaveCount: Int = 0,
    val permitCount: Int = 0,
    val totalDays: Long = 0L,
    val totalPermitHours: Double = 0.0,
    val approvedCount: Int = 0,
    val rejectedCount: Int = 0,
    val pendingCount: Int = 0
)

object AppDefaults {
    val leaveTypes = listOf(
        "إجازة سنوية",
        "إجازة مرضية",
        "إجازة عارضة",
        "إجازة بدون أجر",
        "إجازة وضع / رعاية",
        "إجازة رسمية / بدل راحة"
    )

    val permitTypes = listOf(
        "تصريح خروج خاص",
        "تصريح مأمورية عمل",
        "تصريح تأخير صباحي",
        "تصريح انصراف مبكر",
        "تصريح طبي",
        "تصريح إداري"
    )

    val departments = listOf(
        "الإنتاج",
        "الموارد البشرية",
        "الشؤون المالية",
        "الصيانة",
        "ضبط الجودة",
        "المبيعات",
        "المخازن",
        "تقنية المعلومات"
    )

    val defaultStepNames = listOf(
        "المدير المباشر",
        "مدير الإدارة",
        "إدارة الموارد البشرية",
        "الإدارة العامة"
    )
}

fun defaultWorkflowSteps(): List<ApprovalStep> =
    AppDefaults.defaultStepNames.mapIndexed { index, name ->
        ApprovalStep(
            stepOrder = (index + 1).toLong(),
            departmentName = name,
            decision = DecisionStatus.PENDING.name,
            decidedBy = "",
            decisionDate = "",
            notes = ""
        )
    }

/**
 * Derives overall request status from department workflow step decisions:
 * - If any step is REJECTED -> REJECTED
 * - Else if all steps are APPROVED -> APPROVED
 * - Else -> PENDING
 */
fun deriveOverallStatus(steps: List<ApprovalStep>): DecisionStatus {
    if (steps.isEmpty()) return DecisionStatus.PENDING
    if (steps.any { it.decisionEnum == DecisionStatus.REJECTED }) return DecisionStatus.REJECTED
    if (steps.all { it.decisionEnum == DecisionStatus.APPROVED }) return DecisionStatus.APPROVED
    return DecisionStatus.PENDING
}

fun formatHours(hours: Double): String {
    val rounded = ((hours * 10).toLong() / 10.0)
    return if (rounded % 1.0 == 0.0) rounded.toLong().toString() else rounded.toString()
}

object DateUtils {
    private val isoFormat: SimpleDateFormat
        get() = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }

    fun parseMillisUtc(isoDate: String): Long? = try {
        isoFormat.parse(isoDate)?.time
    } catch (_: Exception) {
        null
    }

    fun formatMillisUtc(millis: Long): String {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = millis
        }
        return isoFormat.format(cal.time)
    }

    fun todayIso(): String {
        val cal = Calendar.getInstance()
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun currentMonthStartIso(): String {
        val cal = Calendar.getInstance()
        return String.format(Locale.US, "%04d-%02d-01", cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    fun currentMonthEndIso(): String {
        val cal = Calendar.getInstance()
        val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            lastDay
        )
    }

    fun previousMonthRange(): Pair<String, String> {
        val cal = Calendar.getInstance().apply { add(Calendar.MONTH, -1) }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH) + 1
        val lastDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        return Pair(
            String.format(Locale.US, "%04d-%02d-01", y, m),
            String.format(Locale.US, "%04d-%02d-%02d", y, m, lastDay)
        )
    }

    fun thisWeekRange(): Pair<String, String> {
        val cal = Calendar.getInstance()
        val end = todayIso()
        cal.add(Calendar.DAY_OF_YEAR, -6)
        val start = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        return Pair(start, end)
    }

    fun last90DaysRange(): Pair<String, String> {
        val cal = Calendar.getInstance()
        val end = todayIso()
        cal.add(Calendar.DAY_OF_YEAR, -89)
        val start = String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        return Pair(start, end)
    }

    fun thisYearRange(): Pair<String, String> {
        val year = Calendar.getInstance().get(Calendar.YEAR)
        return Pair(
            String.format(Locale.US, "%04d-01-01", year),
            String.format(Locale.US, "%04d-12-31", year)
        )
    }

    fun offsetFromToday(daysOffset: Int): String {
        val cal = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, daysOffset) }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun isValidIsoDate(date: String): Boolean =
        date.length == 10 && Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(date) && parseMillisUtc(date) != null

    fun daysBetweenInclusive(startIso: String, endIso: String): Long {
        val s = parseMillisUtc(startIso) ?: return 1L
        val e = parseMillisUtc(endIso) ?: return 1L
        if (e < s) return 0L
        val diffDays = (e - s) / (24L * 60L * 60L * 1000L)
        return max(1L, diffDays + 1L)
    }

    /**
     * Checks whether a request overlaps the selected report period [periodFrom, periodTo].
     */
    fun overlapsPeriod(
        reqStart: String,
        reqEnd: String,
        periodFrom: String,
        periodTo: String
    ): Boolean {
        if (!isValidIsoDate(reqStart) || !isValidIsoDate(reqEnd)) return false
        if (!isValidIsoDate(periodFrom) || !isValidIsoDate(periodTo)) return true
        return reqStart <= periodTo && reqEnd >= periodFrom
    }

    fun computePermitHours(timeFrom: String, timeTo: String): Double {
        val p1 = timeFrom.split(":")
        val p2 = timeTo.split(":")
        if (p1.size != 2 || p2.size != 2) return 0.0
        val h1 = p1[0].toIntOrNull() ?: return 0.0
        val m1 = p1[1].toIntOrNull() ?: return 0.0
        val h2 = p2[0].toIntOrNull() ?: return 0.0
        val m2 = p2[1].toIntOrNull() ?: return 0.0
        val startMins = h1 * 60 + m1
        val endMins = h2 * 60 + m2
        if (endMins <= startMins) return 0.0
        return ((endMins - startMins) / 60.0).coerceIn(0.0, 24.0)
    }
}
