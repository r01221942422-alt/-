package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.model.AppDefaults
import com.example.model.Employee
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.ui.components.EmptyStateCard
import com.example.viewmodel.UiState

@Composable
fun EmployeesScreen(
    employeesState: UiState<List<Employee>>,
    requestsState: UiState<List<LeavePermitRequest>>,
    onEditEmployee: (Employee) -> Unit,
    onDeleteEmployee: (Employee) -> Unit,
    onAddEmployee: () -> Unit,
    onSeedDemo: () -> Unit
) {
    val employees = (employeesState as? UiState.Success)?.data ?: emptyList()
    val requests = (requestsState as? UiState.Success)?.data ?: emptyList()
    var pendingDelete by remember { mutableStateOf<Employee?>(null) }

    pendingDelete?.let { emp ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("حذف سجل العامل") },
            text = { Text("هل تريد حذف العامل ${emp.name} (${emp.code}) من الدليل؟ لن يتم حذف طلباته السابقة.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteEmployee(emp)
                        pendingDelete = null
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("حذف")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDelete = null }) { Text("إلغاء") }
            }
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        when (employeesState) {
            is UiState.Loading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(Modifier.padding(16.dp)) {
                    EmptyStateCard(
                        icon = Icons.Filled.People,
                        title = "تعذر تحميل دليل العاملين",
                        description = employeesState.message
                    )
                }
            }
            is UiState.Success -> {
                if (employees.isEmpty()) {
                    Box(Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Filled.People,
                            title = "دليل العاملين فارغ",
                            description = "أضف العاملين بأكوادهم وإداراتهم لتسهيل تسجيل الإجازات والتصاريح والتقارير.",
                            primaryActionLabel = "إضافة عامل",
                            onPrimaryAction = onAddEmployee,
                            secondaryActionLabel = "نماذج تجريبية",
                            onSecondaryAction = onSeedDemo
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .widthIn(max = 840.dp)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            end = 16.dp,
                            top = 12.dp,
                            bottom = 92.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(employees, key = { it.id }) { emp ->
                            val empLeaves = requests.filter {
                                it.employeeCode == emp.code && it.kindEnum == RecordKind.LEAVE
                            }
                            val empPermits = requests.filter {
                                it.employeeCode == emp.code && it.kindEnum == RecordKind.PERMIT
                            }
                            val usedDays = empLeaves.sumOf { it.durationDays }

                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("employee_card_${emp.code}"),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                shape = MaterialTheme.shapes.medium
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = CircleShape,
                                        modifier = Modifier.size(44.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Filled.Person,
                                                contentDescription = emp.name,
                                                tint = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = emp.name,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = "كود: ${emp.code} • ${emp.department}" +
                                                if (emp.jobTitle.isNotBlank()) " • ${emp.jobTitle}" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "الرصيد: ${emp.annualBalance} يوم  |  إجازات: $usedDays يوم  |  تصاريح: ${empPermits.size}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Row {
                                        IconButton(onClick = { onEditEmployee(emp) }) {
                                            Icon(Icons.Filled.Edit, contentDescription = "تعديل العامل")
                                        }
                                        IconButton(onClick = { pendingDelete = emp }) {
                                            Icon(
                                                Icons.Filled.Delete,
                                                contentDescription = "حذف العامل",
                                                tint = MaterialTheme.colorScheme.error
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeFormSheet(
    initialEmployee: Employee?,
    onSave: (Employee) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var code by remember { mutableStateOf(initialEmployee?.code ?: "") }
    var name by remember { mutableStateOf(initialEmployee?.name ?: "") }
    var department by remember { mutableStateOf(initialEmployee?.department ?: AppDefaults.departments.first()) }
    var jobTitle by remember { mutableStateOf(initialEmployee?.jobTitle ?: "") }
    var balanceText by remember { mutableStateOf((initialEmployee?.annualBalance ?: 21L).toString()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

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
                    text = if (initialEmployee == null) "إضافة عامل جديد" else "تعديل بيانات العامل",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, contentDescription = "إغلاق")
                }
            }

            OutlinedTextField(
                value = code,
                onValueChange = { code = it },
                label = { Text("كود العامل *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("emp_form_code_input")
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("الاسم الكامل *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("emp_form_name_input")
            )
            OutlinedTextField(
                value = department,
                onValueChange = { department = it },
                label = { Text("الإدارة / القسم *") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("emp_form_dept_input")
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
            OutlinedTextField(
                value = jobTitle,
                onValueChange = { jobTitle = it },
                label = { Text("المسمى الوظيفي") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = balanceText,
                onValueChange = { balanceText = it.filter { ch -> ch.isDigit() } },
                label = { Text("رصيد الإجازات السنوي (أيام)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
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
                    val balance = balanceText.toLongOrNull() ?: 21L
                    when {
                        code.trim().isEmpty() -> errorMsg = "كود العامل مطلوب"
                        name.trim().length < 2 -> errorMsg = "اسم العامل يجب أن يكون حرفين على الأقل"
                        department.trim().isEmpty() -> errorMsg = "الإدارة مطلوبة"
                        balance > 365 -> errorMsg = "الرصيد السنوي يجب ألا يتجاوز 365 يوماً"
                        else -> {
                            errorMsg = null
                            onSave(
                                Employee(
                                    id = initialEmployee?.id ?: "",
                                    code = code.trim(),
                                    name = name.trim(),
                                    department = department.trim(),
                                    jobTitle = jobTitle.trim(),
                                    annualBalance = balance
                                )
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("emp_form_save_btn"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Filled.Save, contentDescription = "حفظ", modifier = Modifier.size(19.dp))
                Spacer(Modifier.size(8.dp))
                Text("حفظ بيانات العامل")
            }
        }
    }
}
