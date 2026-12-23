package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AssignmentTurnedIn
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.BeachAccess
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.model.DateUtils
import com.example.model.DecisionStatus
import com.example.model.Employee
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.KpiCard
import com.example.ui.components.RecordKindBadge
import com.example.ui.components.StatusBadge
import com.example.ui.components.StepProgressDots
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald800
import com.example.ui.theme.ExcelGreen
import com.example.ui.theme.KindPermitFg
import com.example.ui.theme.StatusApprovedFg
import com.example.ui.theme.StatusPendingFg
import com.example.ui.theme.StatusRejectedFg
import com.example.viewmodel.UiState

@Composable
fun DashboardScreen(
    requestsState: UiState<List<LeavePermitRequest>>,
    employeesState: UiState<List<Employee>>,
    isBusy: Boolean,
    onAddLeave: () -> Unit,
    onAddPermit: () -> Unit,
    onOpenReport: () -> Unit,
    onOpenRequestDetail: (LeavePermitRequest) -> Unit,
    onSeedDemo: () -> Unit
) {
    val requests = (requestsState as? UiState.Success)?.data ?: emptyList()
    val employees = (employeesState as? UiState.Success)?.data ?: emptyList()

    val monthStart = DateUtils.currentMonthStartIso()
    val monthEnd = DateUtils.currentMonthEndIso()
    val thisMonth = requests.filter {
        DateUtils.overlapsPeriod(it.startDate, it.endDate, monthStart, monthEnd)
    }
    val leaveCount = thisMonth.count { it.kindEnum == RecordKind.LEAVE }
    val permitCount = thisMonth.count { it.kindEnum == RecordKind.PERMIT }
    val pendingList = requests.filter { it.statusEnum == DecisionStatus.PENDING }.take(4)
    val totalDays = thisMonth.sumOf { it.durationDays }
    val approvedCount = thisMonth.count { it.statusEnum == DecisionStatus.APPROVED }
    val rejectedCount = thisMonth.count { it.statusEnum == DecisionStatus.REJECTED }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 840.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Hero Banner Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(22.dp),
                    elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(Emerald800, Emerald600)
                                )
                            )
                            .padding(20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "ملخص الشهر الحالي",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White.copy(alpha = 0.9f)
                                    )
                                    Text(
                                        text = "من $monthStart إلى $monthEnd",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.78f)
                                    )
                                }
                                if (isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(22.dp),
                                        color = Color.White,
                                        strokeWidth = 2.dp
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                HeroStatItem(label = "إجازات", value = leaveCount.toString())
                                HeroStatItem(label = "تصاريح", value = permitCount.toString())
                                HeroStatItem(label = "إجمالي الأيام", value = totalDays.toString())
                                HeroStatItem(label = "العاملون", value = employees.size.toString())
                            }

                            Button(
                                onClick = onOpenReport,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                                    .testTag("dashboard_open_report_btn"),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = ExcelGreen,
                                    contentColor = Color.White
                                ),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.TableChart,
                                    contentDescription = "تقرير بين فترتين",
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.size(8.dp))
                                Text("تقرير بين فترتين وتصدير Excel")
                            }
                        }
                    }
                }
            }

            // Quick Actions Row
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    FilledTonalButton(
                        onClick = onAddLeave,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("dashboard_add_leave_btn"),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Add,
                            contentDescription = "إجازة جديدة",
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("إجازة جديدة", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onAddPermit,
                        modifier = Modifier
                            .weight(1f)
                            .height(50.dp)
                            .testTag("dashboard_add_permit_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, KindPermitFg.copy(alpha = 0.45f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Badge,
                            contentDescription = "تصريح جديد",
                            tint = KindPermitFg,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.size(6.dp))
                        Text("تصريح جديد", color = KindPermitFg, maxLines = 1)
                    }
                }
            }

            // KPI Grid
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "مقبولة نهائياً",
                        value = approvedCount.toString(),
                        subtitle = "خلال هذا الشهر",
                        icon = Icons.Filled.CheckCircle,
                        accentColor = StatusApprovedFg,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "قيد الاعتماد",
                        value = requests.count { it.statusEnum == DecisionStatus.PENDING }.toString(),
                        subtitle = "تحتاج قرار إدارات",
                        icon = Icons.Filled.HourglassTop,
                        accentColor = StatusPendingFg,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    KpiCard(
                        title = "مرفوضة",
                        value = rejectedCount.toString(),
                        subtitle = "خلال هذا الشهر",
                        icon = Icons.Filled.Cancel,
                        accentColor = StatusRejectedFg,
                        modifier = Modifier.weight(1f)
                    )
                    KpiCard(
                        title = "سجل العاملين",
                        value = employees.size.toString(),
                        subtitle = "موظف مسجل",
                        icon = Icons.Filled.People,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (requestsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }
                }

                is UiState.Error -> {
                    item {
                        EmptyStateCard(
                            icon = Icons.Filled.Cancel,
                            title = "تعذر تحميل السجلات",
                            description = requestsState.message
                        )
                    }
                }

                is UiState.Success -> {
                    if (requests.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Filled.CalendarMonth,
                                title = "ابدأ بتسجيل أول إجازة أو تصريح",
                                description = "أضف طلبات العاملين وتتبع قرارات الإدارات بكل الخطوات، أو حمّل نماذج تجريبية لتجربة التقرير وتصدير الإكسيل فوراً.",
                                primaryActionLabel = "إضافة إجازة",
                                onPrimaryAction = onAddLeave,
                                secondaryActionLabel = "تحميل نماذج تجريبية",
                                onSecondaryAction = onSeedDemo
                            )
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "طلبات بانتظار قرار الإدارات",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "${pendingList.size} طلب",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = StatusPendingFg
                                )
                            }
                        }

                        if (pendingList.isEmpty()) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.AssignmentTurnedIn,
                                            contentDescription = "مكتمل",
                                            tint = StatusApprovedFg
                                        )
                                        Text(
                                            text = "لا توجد طلبات معلقة — تم البت في جميع قرارات الإدارات.",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }
                        } else {
                            items(pendingList, key = { it.id }) { req ->
                                DashboardRequestRow(
                                    request = req,
                                    onClick = { onOpenRequestDetail(req) }
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(Modifier.height(16.dp)) }
        }
    }
}

@Composable
private fun HeroStatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
    }
}

@Composable
private fun DashboardRequestRow(
    request: LeavePermitRequest,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("dashboard_request_card_${request.employeeCode}"),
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
                        text = "${request.employeeCode} • ${request.department}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusBadge(request.statusEnum)
            }
            Text(
                text = request.employeeName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${request.requestType} | ${request.startDate} → ${request.endDate} (${request.durationDays} يوم)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                StepProgressDots(request.steps)
            }
        }
    }
}
