package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DecisionStatus
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.RecordKindBadge
import com.example.ui.components.StatusBadge
import com.example.ui.components.StepProgressDots
import com.example.viewmodel.UiState

@Composable
fun RequestsScreen(
    requestsState: UiState<List<LeavePermitRequest>>,
    onOpenDetail: (LeavePermitRequest) -> Unit,
    onAddNew: (RecordKind) -> Unit,
    onSeedDemo: () -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedKind by remember { mutableStateOf<RecordKind?>(null) }
    var selectedStatus by remember { mutableStateOf<DecisionStatus?>(null) }

    val allRequests = (requestsState as? UiState.Success)?.data ?: emptyList()
    val filtered by remember(allRequests, searchQuery, selectedKind, selectedStatus) {
        derivedStateOf {
            val q = searchQuery.trim()
            allRequests.filter { req ->
                val okKind = selectedKind == null || req.kindEnum == selectedKind
                val okStatus = selectedStatus == null || req.statusEnum == selectedStatus
                val okQuery = q.isEmpty() ||
                    req.employeeName.contains(q, ignoreCase = true) ||
                    req.employeeCode.contains(q, ignoreCase = true) ||
                    req.department.contains(q, ignoreCase = true) ||
                    req.requestType.contains(q, ignoreCase = true)
                okKind && okStatus && okQuery
            }
        }
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("ابحث بكود العامل، الاسم، القسم أو النوع...") },
                    leadingIcon = {
                        Icon(Icons.Filled.Search, contentDescription = "بحث")
                    },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Filled.Clear, contentDescription = "مسح البحث")
                            }
                        }
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("requests_search_input"),
                    shape = MaterialTheme.shapes.small
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = selectedKind == null,
                        onClick = { selectedKind = null },
                        label = { Text("الكل (${allRequests.size})") },
                        modifier = Modifier.testTag("filter_kind_all")
                    )
                    FilterChip(
                        selected = selectedKind == RecordKind.LEAVE,
                        onClick = { selectedKind = if (selectedKind == RecordKind.LEAVE) null else RecordKind.LEAVE },
                        label = { Text("الإجازات") },
                        modifier = Modifier.testTag("filter_kind_leave")
                    )
                    FilterChip(
                        selected = selectedKind == RecordKind.PERMIT,
                        onClick = { selectedKind = if (selectedKind == RecordKind.PERMIT) null else RecordKind.PERMIT },
                        label = { Text("التصاريح") },
                        modifier = Modifier.testTag("filter_kind_permit")
                    )
                    FilterChip(
                        selected = selectedStatus == DecisionStatus.PENDING,
                        onClick = { selectedStatus = if (selectedStatus == DecisionStatus.PENDING) null else DecisionStatus.PENDING },
                        label = { Text("قيد الانتظار") }
                    )
                    FilterChip(
                        selected = selectedStatus == DecisionStatus.APPROVED,
                        onClick = { selectedStatus = if (selectedStatus == DecisionStatus.APPROVED) null else DecisionStatus.APPROVED },
                        label = { Text("مقبول") }
                    )
                    FilterChip(
                        selected = selectedStatus == DecisionStatus.REJECTED,
                        onClick = { selectedStatus = if (selectedStatus == DecisionStatus.REJECTED) null else DecisionStatus.REJECTED },
                        label = { Text("مرفوض") }
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            when (requestsState) {
                is UiState.Loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator()
                    }
                }
                is UiState.Error -> {
                    Box(Modifier.padding(16.dp)) {
                        EmptyStateCard(
                            icon = Icons.Filled.Clear,
                            title = "خطأ في جلب السجلات",
                            description = requestsState.message
                        )
                    }
                }
                is UiState.Success -> {
                    if (filtered.isEmpty()) {
                        Box(Modifier.padding(16.dp)) {
                            EmptyStateCard(
                                icon = Icons.Filled.FactCheck,
                                title = if (allRequests.isEmpty()) "لا توجد طلبات مسجلة بعد" else "لا توجد نتائج مطابقة للبحث",
                                description = if (allRequests.isEmpty()) {
                                    "أضف إجازة أو تصريح جديد وسيظهر هنا مع خطوات قرار الإدارات."
                                } else {
                                    "جرّب تغيير كلمات البحث أو إزالة الفلاتر المختارة."
                                },
                                primaryActionLabel = "إضافة إجازة",
                                onPrimaryAction = { onAddNew(RecordKind.LEAVE) },
                                secondaryActionLabel = if (allRequests.isEmpty()) "نماذج تجريبية" else null,
                                onSecondaryAction = if (allRequests.isEmpty()) onSeedDemo else null
                            )
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 12.dp,
                                bottom = 92.dp
                            ),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filtered, key = { it.id }) { req ->
                                RequestListCard(
                                    request = req,
                                    onClick = { onOpenDetail(req) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestListCard(
    request: LeavePermitRequest,
    onClick: () -> Unit
) {
    val approvedSteps = request.steps.count { it.decisionEnum == DecisionStatus.APPROVED }
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("request_item_card_${request.employeeCode}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = MaterialTheme.shapes.medium
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RecordKindBadge(request.kindEnum)
                    Text(
                        text = request.requestType,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusBadge(request.statusEnum)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = request.employeeName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "كود: ${request.employeeCode}  •  ${request.department}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = "${request.durationDays} يوم",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.CalendarMonth,
                        contentDescription = "الفترة",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(15.dp)
                    )
                    Text(
                        text = "${request.startDate} → ${request.endDate}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (request.kindEnum == RecordKind.PERMIT && request.permitTimeDisplay != "-") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Schedule,
                            contentDescription = "وقت التصريح",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = request.permitTimeDisplay,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "قرار الإدارات: $approvedSteps من ${request.steps.size} خطوة معتمدة",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StepProgressDots(request.steps)
            }
        }
    }
}
