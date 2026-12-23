package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.model.AppDefaults
import com.example.model.ApprovalStep
import com.example.model.DateUtils
import com.example.model.DecisionStatus
import com.example.model.Employee
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.model.defaultWorkflowSteps
import com.example.model.deriveOverallStatus
import com.example.model.formatHours
import com.example.ui.components.DatePickerField
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.RecordKindBadge
import com.example.ui.components.StatusBadge
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusApprovedFg
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingFg
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedFg

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestFormSheet(
    initialRequest: LeavePermitRequest?,
    initialKind: RecordKind,
    employees: List<Employee>,
    onSave: (LeavePermitRequest) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var kind by remember { mutableStateOf(initialRequest?.kindEnum ?: initialKind) }
    var requestType by remember {
        mutableStateOf(
            initialRequest?.requestType?.takeIf { it.isNotBlank() }
                ?: if (kind == RecordKind.LEAVE) AppDefaults.leaveTypes.first() else AppDefaults.permitTypes.first()
        )
    }
    var employeeCode by remember { mutableStateOf(initialRequest?.employeeCode ?: "") }
    var employeeName by remember { mutableStateOf(initialRequest?.employeeName ?: "") }
    var department by remember { mutableStateOf(initialRequest?.department ?: AppDefaults.departments.first()) }
    var startDate by remember { mutableStateOf(initialRequest?.startDate?.takeIf { it.isNotBlank() } ?: DateUtils.todayIso()) }
    var endDate by remember { mutableStateOf(initialRequest?.endDate?.takeIf { it.isNotBlank() } ?: DateUtils.todayIso()) }
    var permitTimeFrom by remember { mutableStateOf(initialRequest?.permitTimeFrom?.ifBlank { "09:00" } ?: "09:00") }
    var permitTimeTo by remember { mutableStateOf(initialRequest?.permitTimeTo?.ifBlank { "11:00" } ?: "11:00") }
    var reason by remember { mutableStateOf(initialRequest?.reason ?: "") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    var showStartPicker by remember { mutableStateOf(false) }
    var showEndPicker by remember { mutableStateOf(false) }

    val durationDays = DateUtils.daysBetweenInclusive(startDate, endDate)
    val permitHours = DateUtils.computePermitHours(permitTimeFrom, permitTimeTo)
    val typeOptions = if (kind == RecordKind.LEAVE) AppDefaults.leaveTypes else AppDefaults.permitTypes

    if (showStartPicker) {
        IsoDatePickerDialog(
            title = "اختر تاريخ البداية",
            initialDateIso = startDate,
            onDateSelected = { chosen ->
                startDate = chosen
                if (endDate < chosen) endDate = chosen
            },
            onDismiss = { showStartPicker = false }
        )
    }
    if (showEndPicker) {
        IsoDatePickerDialog(
            title = "اختر تاريخ النهاية",
            initialDateIso = endDate,
            onDateSelected = { chosen ->
                endDate = if (chosen < startDate) startDate else chosen
            },
            onDismiss = { showEndPicker = false }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (initialRequest == null) "تسجيل طلب جديد" else "تعديل بيانات الطلب",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                }
            }

            // Record Kind Switcher (إجازة / تصريح)
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                RecordKind.entries.forEachIndexed { idx, item ->
                    SegmentedButton(
                        selected = kind == item,
                        onClick = {
                            kind = item
                            val list = if (item == RecordKind.LEAVE) AppDefaults.leaveTypes else AppDefaults.permitTypes
                            if (!list.contains(requestType)) requestType = list.first()
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, RecordKind.entries.size),
                        icon = {
                            Icon(
                                imageVector = if (item == RecordKind.LEAVE) Icons.Filled.BeachAccess else Icons.Filled.Badge,
                                contentDescription = item.labelAr,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("form_kind_${item.name.lowercase()}")
                    ) {
                        Text(item.labelAr)
                    }
                }
            }

            // Quick Employee Picker if directory is populated
            if (employees.isNotEmpty()) {
                Text(
                    text = "اختيار سريع من سجل العاملين:",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    employees.forEach { emp ->
                        FilterChip(
                            selected = employeeCode == emp.code,
                            onClick = {
                                employeeCode = emp.code
                                employeeName = emp.name
                                department = emp.department
                            },
                            label = { Text("${emp.code} - ${emp.name.substringBefore(" ")}") }
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = employeeCode,
                    onValueChange = { employeeCode = it },
                    label = { Text("كود العامل *") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.42f)
                        .testTag("form_emp_code_input")
                )
                OutlinedTextField(
                    value = employeeName,
                    onValueChange = { employeeName = it },
                    label = { Text("اسم العامل *") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(0.58f)
                        .testTag("form_emp_name_input")
                )
            }

            OutlinedTextField(
                value = department,
                onValueChange = { department = it },
                label = { Text("الإدارة / القسم *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_department_input")
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AppDefaults.departments.forEach { dept ->
                    FilterChip(
                        selected = department == dept,
                        onClick = { department = dept },
                        label = { Text(dept) }
                    )
                }
            }

            Text(
                text = if (kind == RecordKind.LEAVE) "نوع الإجازة:" else "نوع التصريح:",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                typeOptions.forEach { t ->
                    FilterChip(
                        selected = requestType == t,
                        onClick = { requestType = t },
                        label = { Text(t) }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DatePickerField(
                    label = "تاريخ البداية",
                    dateIso = startDate,
                    onClick = { showStartPicker = true },
                    testTag = "form_start_date_btn",
                    modifier = Modifier.weight(1f)
                )
                DatePickerField(
                    label = "تاريخ النهاية",
                    dateIso = endDate,
                    onClick = { showEndPicker = true },
                    testTag = "form_end_date_btn",
                    modifier = Modifier.weight(1f)
                )
            }

            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                shape = MaterialTheme.shapes.small,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "المدة المحسوبة تلقائياً",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                    Text(
                        text = if (kind == RecordKind.PERMIT && permitHours > 0) {
                            "$durationDays يوم (${formatHours(permitHours)} ساعة)"
                        } else {
                            "$durationDays يوم"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (kind == RecordKind.PERMIT) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = permitTimeFrom,
                        onValueChange = { permitTimeFrom = it },
                        label = { Text("من الساعة (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("form_permit_from_input")
                    )
                    OutlinedTextField(
                        value = permitTimeTo,
                        onValueChange = { permitTimeTo = it },
                        label = { Text("إلى الساعة (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("form_permit_to_input")
                    )
                }
            }

            OutlinedTextField(
                value = reason,
                onValueChange = { reason = it },
                label = { Text("السبب / ملاحظات") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("form_reason_input")
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            Button(
                onClick = {
                    when {
                        employeeCode.trim().isEmpty() -> errorMsg = "يرجى إدخال كود العامل"
                        employeeName.trim().length < 2 -> errorMsg = "يرجى إدخال اسم العامل"
                        department.trim().isEmpty() -> errorMsg = "يرجى تحديد الإدارة / القسم"
                        endDate < startDate -> errorMsg = "تاريخ النهاية يجب أن يكون بعد تاريخ البداية"
                        else -> {
                            errorMsg = null
                            val steps = initialRequest?.steps?.takeIf { it.isNotEmpty() } ?: defaultWorkflowSteps()
                            onSave(
                                LeavePermitRequest(
                                    id = initialRequest?.id ?: "",
                                    recordKind = kind.name,
                                    requestType = requestType.trim(),
                                    employeeCode = employeeCode.trim(),
                                    employeeName = employeeName.trim(),
                                    department = department.trim(),
                                    startDate = startDate,
                                    endDate = endDate,
                                    durationDays = durationDays,
                                    permitTimeFrom = if (kind == RecordKind.PERMIT) permitTimeFrom.trim() else "",
                                    permitTimeTo = if (kind == RecordKind.PERMIT) permitTimeTo.trim() else "",
                                    permitHours = if (kind == RecordKind.PERMIT) permitHours else 0.0,
                                    reason = reason.trim(),
                                    overallStatus = deriveOverallStatus(steps).name,
                                    steps = steps
                                )
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("form_save_request_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Save, contentDescription = "حفظ", modifier = Modifier.size(19.dp))
                Spacer(Modifier.size(8.dp))
                Text(if (initialRequest == null) "حفظ الطلب" else "حفظ التعديلات")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RequestDetailDecisionSheet(
    request: LeavePermitRequest,
    onSaveSteps: (List<ApprovalStep>) -> Unit,
    onEditRequest: () -> Unit,
    onDeleteRequest: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var editableSteps by remember(request.id, request.steps) {
        mutableStateOf(
            request.steps.ifEmpty { defaultWorkflowSteps() }.sortedBy { it.stepOrder }
        )
    }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("تأكيد حذف السجل") },
            text = { Text("هل أنت متأكد من حذف طلب ${request.employeeName} (${request.requestType})؟ لا يمكن التراجع عن هذه الخطوة.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteRequest()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("حذف نهائي")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("إلغاء") }
            }
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RecordKindBadge(request.kindEnum)
                    StatusBadge(deriveOverallStatus(editableSteps))
                }
                Row {
                    IconButton(
                        onClick = onEditRequest,
                        modifier = Modifier.testTag("detail_edit_request_btn")
                    ) {
                        Icon(Icons.Filled.Edit, contentDescription = "تعديل البيانات")
                    }
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.testTag("detail_delete_request_btn")
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "حذف السجل",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = request.employeeName,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "كود العامل: ${request.employeeCode}  •  ${request.department}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = "${request.requestType}  |  من ${request.startDate} إلى ${request.endDate} (${request.durationDays} يوم)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold
                )
                if (request.kindEnum == RecordKind.PERMIT && request.permitTimeDisplay != "-") {
                    Text(
                        text = "وقت التصريح: ${request.permitTimeDisplay}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (request.reason.isNotBlank()) {
                    Text(
                        text = "السبب: ${request.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Text(
                text = "قرار الإدارات بكل الخطوات (تُصدَّر مباشرة في شيت الإكسيل)",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )

            editableSteps.forEachIndexed { idx, step ->
                StepDecisionEditorCard(
                    step = step,
                    onChange = { updated ->
                        editableSteps = editableSteps.toMutableList().also { it[idx] = updated }
                    }
                )
            }

            Spacer(Modifier.height(4.dp))

            Button(
                onClick = { onSaveSteps(editableSteps) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("detail_save_decisions_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Save, contentDescription = "حفظ القرارات", modifier = Modifier.size(19.dp))
                Spacer(Modifier.size(8.dp))
                Text("حفظ قرارات الإدارات")
            }
        }
    }
}

@Composable
private fun StepDecisionEditorCard(
    step: ApprovalStep,
    onChange: (ApprovalStep) -> Unit
) {
    val borderColor = when (step.decisionEnum) {
        DecisionStatus.APPROVED -> StatusApprovedFg.copy(alpha = 0.5f)
        DecisionStatus.REJECTED -> StatusRejectedFg.copy(alpha = 0.5f)
        DecisionStatus.PENDING -> MaterialTheme.colorScheme.outlineVariant
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, borderColor),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "خطوة ${step.stepOrder}: ${step.departmentName}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
                StatusBadge(step.decisionEnum)
            }

            // Decision buttons (48dp touch targets)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                DecisionOptionButton(
                    label = "مقبول",
                    selected = step.decisionEnum == DecisionStatus.APPROVED,
                    selectedBg = StatusApprovedBg,
                    selectedFg = StatusApprovedFg,
                    icon = Icons.Filled.CheckCircle,
                    onClick = {
                        onChange(
                            step.copy(
                                decision = DecisionStatus.APPROVED.name,
                                decisionDate = step.decisionDate.ifBlank { DateUtils.todayIso() }
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                DecisionOptionButton(
                    label = "مرفوض",
                    selected = step.decisionEnum == DecisionStatus.REJECTED,
                    selectedBg = StatusRejectedBg,
                    selectedFg = StatusRejectedFg,
                    icon = Icons.Filled.Cancel,
                    onClick = {
                        onChange(
                            step.copy(
                                decision = DecisionStatus.REJECTED.name,
                                decisionDate = step.decisionDate.ifBlank { DateUtils.todayIso() }
                            )
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
                DecisionOptionButton(
                    label = "معلق",
                    selected = step.decisionEnum == DecisionStatus.PENDING,
                    selectedBg = StatusPendingBg,
                    selectedFg = StatusPendingFg,
                    icon = Icons.Filled.HourglassTop,
                    onClick = {
                        onChange(
                            step.copy(decision = DecisionStatus.PENDING.name)
                        )
                    },
                    modifier = Modifier.weight(1f)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = step.decidedBy,
                    onValueChange = { onChange(step.copy(decidedBy = it)) },
                    label = { Text("اسم المعتمد") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = step.decisionDate,
                    onValueChange = { onChange(step.copy(decisionDate = it)) },
                    label = { Text("التاريخ") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f)
                )
            }

            OutlinedTextField(
                value = step.notes,
                onValueChange = { onChange(step.copy(notes = it)) },
                label = { Text("ملاحظات الإدارة") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun DecisionOptionButton(
    label: String,
    selected: Boolean,
    selectedBg: androidx.compose.ui.graphics.Color,
    selectedFg: androidx.compose.ui.graphics.Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(10.dp),
        colors = if (selected) {
            ButtonDefaults.outlinedButtonColors(
                containerColor = selectedBg,
                contentColor = selectedFg
            )
        } else {
            ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        border = BorderStroke(
            width = if (selected) 1.5.dp else 1.dp,
            color = if (selected) selectedFg else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(16.dp))
        Spacer(Modifier.size(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
