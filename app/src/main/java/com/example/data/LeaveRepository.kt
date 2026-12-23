package com.example.data

import android.content.Context
import com.example.R
import com.example.model.ApprovalStep
import com.example.model.DateUtils
import com.example.model.DecisionStatus
import com.example.model.Employee
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.model.defaultWorkflowSteps
import com.example.model.deriveOverallStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class LeaveRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeEmployees(userId: String): Flow<List<Employee>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/employees"
        emitAll(
            db.collection("users").document(userId).collection("employees")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Employee::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.code }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeRequests(userId: String): Flow<List<LeavePermitRequest>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/requests"
        emitAll(
            db.collection("users").document(userId).collection("requests")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LeavePermitRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareByDescending<LeavePermitRequest> { it.startDate }.thenBy { it.employeeCode })
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveEmployee(employee: Employee): Result<Unit> {
        val isEdit = employee.id.isNotBlank()
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/employees"
        return try {
            val uid = requireUserId()
            val cleanCode = employee.code.trim().take(32)
            val cleanName = employee.name.trim().take(100)
            val cleanDept = employee.department.trim().take(80)
            val cleanJob = employee.jobTitle.trim().take(80)
            val cleanBalance = employee.annualBalance.coerceIn(0L, 365L)

            require(cleanCode.isNotEmpty()) { "كود العامل مطلوب" }
            require(cleanName.length >= 2) { "اسم العامل يجب أن يكون حرفين على الأقل" }
            require(cleanDept.isNotEmpty()) { "الإدارة / القسم مطلوب" }

            val colRef = db.collection("users").document(uid).collection("employees")
            val docRef = if (isEdit) colRef.document(employee.id) else colRef.document()
            docPath = docRef.path

            if (isEdit) {
                docRef.update(
                    mapOf(
                        "code" to cleanCode,
                        "name" to cleanName,
                        "department" to cleanDept,
                        "jobTitle" to cleanJob,
                        "annualBalance" to cleanBalance,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "code" to cleanCode,
                        "name" to cleanName,
                        "department" to cleanDept,
                        "jobTitle" to cleanJob,
                        "annualBalance" to cleanBalance,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isEdit) OperationType.UPDATE else OperationType.CREATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun deleteEmployee(employeeId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/employees/$employeeId"
        return try {
            val uid = requireUserId()
            require(employeeId.isNotBlank()) { "معرف العامل غير صالح" }
            val docRef = db.collection("users").document(uid).collection("employees").document(employeeId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun saveRequest(request: LeavePermitRequest): Result<Unit> {
        val isEdit = request.id.isNotBlank()
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/requests"
        return try {
            val uid = requireUserId()
            val cleanCode = request.employeeCode.trim().take(32)
            val cleanName = request.employeeName.trim().take(100)
            val cleanDept = request.department.trim().take(80)
            val cleanType = request.requestType.trim().take(60)
            val cleanStart = request.startDate.trim()
            val cleanEnd = request.endDate.trim()
            val cleanReason = request.reason.trim().take(300)
            val kind = RecordKind.fromRaw(request.recordKind)
            val cleanSteps = request.steps.ifEmpty { defaultWorkflowSteps() }
                .take(6)
                .mapIndexed { idx, step -> step.copy(stepOrder = (idx + 1).toLong()) }
            val overall = deriveOverallStatus(cleanSteps)

            require(cleanCode.isNotEmpty()) { "كود العامل مطلوب" }
            require(cleanName.length >= 2) { "اسم العامل يجب أن يكون حرفين على الأقل" }
            require(cleanDept.isNotEmpty()) { "الإدارة / القسم مطلوب" }
            require(cleanType.isNotEmpty()) { "نوع الإجازة أو التصريح مطلوب" }
            require(DateUtils.isValidIsoDate(cleanStart)) { "تاريخ البداية غير صالح" }
            require(DateUtils.isValidIsoDate(cleanEnd)) { "تاريخ النهاية غير صالح" }
            require(cleanEnd >= cleanStart) { "تاريخ النهاية يجب أن يكون بعد أو مساوياً لتاريخ البداية" }

            val duration = DateUtils.daysBetweenInclusive(cleanStart, cleanEnd).coerceIn(0L, 366L)
            val timeFrom = if (kind == RecordKind.PERMIT) request.permitTimeFrom.trim().take(10) else ""
            val timeTo = if (kind == RecordKind.PERMIT) request.permitTimeTo.trim().take(10) else ""
            val hours = if (kind == RecordKind.PERMIT) request.permitHours.coerceIn(0.0, 24.0) else 0.0

            val colRef = db.collection("users").document(uid).collection("requests")
            val docRef = if (isEdit) colRef.document(request.id) else colRef.document()
            docPath = docRef.path

            val basePayload = mutableMapOf<String, Any>(
                "recordKind" to kind.name,
                "requestType" to cleanType,
                "employeeCode" to cleanCode,
                "employeeName" to cleanName,
                "department" to cleanDept,
                "startDate" to cleanStart,
                "endDate" to cleanEnd,
                "durationDays" to duration,
                "permitTimeFrom" to timeFrom,
                "permitTimeTo" to timeTo,
                "permitHours" to hours,
                "reason" to cleanReason,
                "overallStatus" to overall.name,
                "steps" to cleanSteps.map { it.toFirestoreMap() },
                "updatedAt" to FieldValue.serverTimestamp()
            )

            if (isEdit) {
                docRef.update(basePayload).await()
            } else {
                basePayload["userId"] = uid
                basePayload["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(basePayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (isEdit) OperationType.UPDATE else OperationType.CREATE,
                docPath
            )
            Result.failure(e)
        }
    }

    suspend fun updateWorkflowSteps(
        requestId: String,
        updatedSteps: List<ApprovalStep>
    ): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/requests/$requestId"
        return try {
            val uid = requireUserId()
            require(requestId.isNotBlank()) { "معرف الطلب غير صالح" }
            require(updatedSteps.isNotEmpty() && updatedSteps.size <= 6) {
                "عدد خطوات الاعتماد غير صالح"
            }
            val normalizedSteps = updatedSteps.mapIndexed { idx, step ->
                step.copy(stepOrder = (idx + 1).toLong())
            }
            val overall = deriveOverallStatus(normalizedSteps)
            val docRef = db.collection("users").document(uid).collection("requests").document(requestId)
            docPath = docRef.path
            docRef.update(
                mapOf(
                    "steps" to normalizedSteps.map { it.toFirestoreMap() },
                    "overallStatus" to overall.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteRequest(requestId: String): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/requests/$requestId"
        return try {
            val uid = requireUserId()
            require(requestId.isNotBlank()) { "معرف الطلب غير صالح" }
            val docRef = db.collection("users").document(uid).collection("requests").document(requestId)
            docPath = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    /**
     * Explicit user-triggered helper to populate realistic sample employees, leaves, and permits
     * so HR users can immediately explore the date-range report and Excel export.
     */
    suspend fun seedDemoRecords(): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val batch = db.batch()
            val empCol = db.collection("users").document(uid).collection("employees")
            val reqCol = db.collection("users").document(uid).collection("requests")
            docPath = reqCol.path

            val demoEmployees = listOf(
                Triple("EMP-101", "أحمد محمود السيد", "الإنتاج" to "مشرف خط إنتاج"),
                Triple("EMP-102", "فاطمة عبد الله حسن", "الموارد البشرية" to "أخصائي شؤون عاملين"),
                Triple("EMP-103", "خالد إبراهيم علي", "الصيانة" to "مهندس صيانة"),
                Triple("EMP-104", "سارة مصطفى كمال", "ضبط الجودة" to "فاحص جودة أول"),
                Triple("EMP-105", "عمر محمد يوسف", "الشؤون المالية" to "محاسب أول")
            )
            demoEmployees.forEach { (code, name, deptJob) ->
                val ref = empCol.document()
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "code" to code,
                        "name" to name,
                        "department" to deptJob.first,
                        "jobTitle" to deptJob.second,
                        "annualBalance" to 21L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            val monthStart = DateUtils.currentMonthStartIso()
            val prefix = monthStart.substring(0, 8) // YYYY-MM-

            fun makeSteps(
                d1: DecisionStatus, n1: String,
                d2: DecisionStatus, n2: String,
                d3: DecisionStatus, n3: String,
                d4: DecisionStatus, n4: String,
                date: String
            ): List<ApprovalStep> = listOf(
                ApprovalStep(1, "المدير المباشر", d1.name, if (d1 != DecisionStatus.PENDING) "م. طارق سالم" else "", if (d1 != DecisionStatus.PENDING) date else "", n1),
                ApprovalStep(2, "مدير الإدارة", d2.name, if (d2 != DecisionStatus.PENDING) "أ. نادية فؤاد" else "", if (d2 != DecisionStatus.PENDING) date else "", n2),
                ApprovalStep(3, "إدارة الموارد البشرية", d3.name, if (d3 != DecisionStatus.PENDING) "أ. كريم حمدي" else "", if (d3 != DecisionStatus.PENDING) date else "", n3),
                ApprovalStep(4, "الإدارة العامة", d4.name, if (d4 != DecisionStatus.PENDING) "م. شريف منصور" else "", if (d4 != DecisionStatus.PENDING) date else "", n4)
            )

            data class DemoReq(
                val kind: RecordKind,
                val type: String,
                val code: String,
                val name: String,
                val dept: String,
                val start: String,
                val end: String,
                val from: String,
                val to: String,
                val hours: Double,
                val reason: String,
                val steps: List<ApprovalStep>
            )

            val demoRequests = listOf(
                DemoReq(
                    RecordKind.LEAVE, "إجازة سنوية", "EMP-101", "أحمد محمود السيد", "الإنتاج",
                    "${prefix}03", "${prefix}07", "", "", 0.0, "إجازة سنوية مجدولة",
                    makeSteps(
                        DecisionStatus.APPROVED, "لا يؤثر على الوردية",
                        DecisionStatus.APPROVED, "تم توفير بديل",
                        DecisionStatus.APPROVED, "الرصيد يسمح (21 يوم)",
                        DecisionStatus.APPROVED, "معتمد نهائياً",
                        "${prefix}01"
                    )
                ),
                DemoReq(
                    RecordKind.PERMIT, "تصريح خروج خاص", "EMP-102", "فاطمة عبد الله حسن", "الموارد البشرية",
                    "${prefix}08", "${prefix}08", "10:00", "12:30", 2.5, "مراجعة مصلحة حكومية",
                    makeSteps(
                        DecisionStatus.APPROVED, "موافق ساعتين ونصف",
                        DecisionStatus.APPROVED, "موافق",
                        DecisionStatus.APPROVED, "يخصم من رصيد التصاريح",
                        DecisionStatus.APPROVED, "معتمد",
                        "${prefix}08"
                    )
                ),
                DemoReq(
                    RecordKind.LEAVE, "إجازة مرضية", "EMP-103", "خالد إبراهيم علي", "الصيانة",
                    "${prefix}10", "${prefix}12", "", "", 0.0, "تقرير طبي مرفق",
                    makeSteps(
                        DecisionStatus.APPROVED, "موافق مبدئياً",
                        DecisionStatus.APPROVED, "تم إبلاغ قسم الصيانة",
                        DecisionStatus.PENDING, "بانتظار أصل التقرير الطبي",
                        DecisionStatus.PENDING, "",
                        "${prefix}10"
                    )
                ),
                DemoReq(
                    RecordKind.PERMIT, "تصريح مأمورية عمل", "EMP-104", "سارة مصطفى كمال", "ضبط الجودة",
                    "${prefix}14", "${prefix}14", "09:00", "15:00", 6.0, "فحص شحنة مورد خارجي",
                    makeSteps(
                        DecisionStatus.APPROVED, "مأمورية عاجلة",
                        DecisionStatus.APPROVED, "تم التنسيق مع العميل",
                        DecisionStatus.APPROVED, "مأمورية بأجر كامل",
                        DecisionStatus.PENDING, "قيد مراجعة الإدارة العامة",
                        "${prefix}13"
                    )
                ),
                DemoReq(
                    RecordKind.LEAVE, "إجازة عارضة", "EMP-105", "عمر محمد يوسف", "الشؤون المالية",
                    "${prefix}16", "${prefix}17", "", "", 0.0, "تعارض مع موعد الإقفال الشهري",
                    makeSteps(
                        DecisionStatus.APPROVED, "ظرف طارئ",
                        DecisionStatus.REJECTED, "مرفوض بسبب الإقفال المالي الشهري",
                        DecisionStatus.PENDING, "",
                        DecisionStatus.PENDING, "",
                        "${prefix}15"
                    )
                )
            )

            demoRequests.forEach { d ->
                val ref = reqCol.document()
                val duration = DateUtils.daysBetweenInclusive(d.start, d.end)
                val overall = deriveOverallStatus(d.steps)
                batch.set(
                    ref,
                    mapOf(
                        "userId" to uid,
                        "recordKind" to d.kind.name,
                        "requestType" to d.type,
                        "employeeCode" to d.code,
                        "employeeName" to d.name,
                        "department" to d.dept,
                        "startDate" to d.start,
                        "endDate" to d.end,
                        "durationDays" to duration,
                        "permitTimeFrom" to d.from,
                        "permitTimeTo" to d.to,
                        "permitHours" to d.hours,
                        "reason" to d.reason,
                        "overallStatus" to overall.name,
                        "steps" to d.steps.map { it.toFirestoreMap() },
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }
}
