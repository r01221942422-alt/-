package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.ViewAgenda
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.export.ExcelReportExporter
import com.example.model.DateUtils
import com.example.model.DecisionStatus
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.model.formatHours
import com.example.ui.components.DatePickerField
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.IsoDatePickerDialog
import com.example.ui.components.RecordKindBadge
import com.example.ui.components.StatusBadge
import com.example.ui.theme.Emerald800
import com.example.ui.theme.ExcelGreen
import com.example.ui.theme.StatusApprovedBg
import com.example.ui.theme.StatusApprovedFg
import com.example.ui.theme.StatusPendingBg
import com.example.ui.theme.StatusPendingFg
import com.example.ui.theme.StatusRejectedBg
import com.example.ui.theme.StatusRejectedFg
import com.example.viewmodel.ReportUiData
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun ReportScreen(
    reportData: ReportUiData,
    onUpdatePeriod: (from: String, to: String) -> Unit,
    onSetKindFilter: (RecordKind?) -> Unit,
    onSetStatusFilter: (DecisionStatus?) -> Unit,
    onSetDepartmentFilter: (String) -> Unit,
    onSetSearchQuery: (String) -> Unit,
    onResetFilters: () -> Unit,
    onOpenRequestDetail: (LeavePermitRequest) -> Unit,
    onNotify: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val filter = reportData.filter
    val requests = reportData.filteredRequests
    val summary = reportData.summary

    var showFromPicker by remember { mutableStateOf(false) }
    var showToPicker by remember { mutableStateOf(false) }
    var tableMode by remember { mutableStateOf(true) }
    var isExporting by remember { mutableStateOf(false) }

    val saveExcelLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ExcelReportExporter.XLSX_MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                isExporting = true
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out ->
                            ExcelReportExporter.writeReportToStream(out, requests, filter, summary)
                        } ?: error("تعذر فتح ملف الحفظ")
                    }.isSuccess
                }
                isExporting = false
                if (ok) {
                    onNotify("تم تصدير وحفظ شيت الإكسيل بنجاح (${requests.size} سجل)")
                } else {
                    onNotify("تعذر حفظ ملف الإكسيل. يرجى المحاولة مجدداً.")
                }
            }
        }
    }

    if (showFromPicker) {
        IsoDatePickerDialog(
            title = "بداية الفترة",
            initialDateIso = filter.periodFrom,
            onDateSelected = { onUpdatePeriod(it, filter.periodTo) },
            onDismiss = { showFromPicker = false }
        )
    }
    if (showToPicker) {
        IsoDatePickerDialog(
            title = "نهاية الفترة",
            initialDateIso = filter.periodTo,
            onDateSelected = { onUpdatePeriod(filter.periodFrom, it) },
            onDismiss = { showToPicker = false }
        )
    }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 1100.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Period Picker Card
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.large
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "تقرير الإجازات والتصاريح بين فترتين",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "تاريخ الفترة: ${filter.periodLabel}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            IconButton(
                                onClick = onResetFilters,
                                modifier = Modifier.testTag("report_reset_filters_btn")
                            ) {
                                Icon(Icons.Filled.Refresh, contentDescription = "إعادة ضبط الفلاتر")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            DatePickerField(
                                label = "من تاريخ",
                                dateIso = filter.periodFrom,
                                onClick = { showFromPicker = true },
                                testTag = "report_period_from_btn",
                                modifier = Modifier.weight(1f)
                            )
                            DatePickerField(
                                label = "إلى تاريخ",
                                dateIso = filter.periodTo,
                                onClick = { showToPicker = true },
                                testTag = "report_period_to_btn",
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // Quick Period Presets
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = filter.periodFrom == DateUtils.todayIso() && filter.periodTo == DateUtils.todayIso(),
                                onClick = {
                                    val t = DateUtils.todayIso()
                                    onUpdatePeriod(t, t)
                                },
                                label = { Text("اليوم") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val (s, e) = DateUtils.thisWeekRange()
                                    onUpdatePeriod(s, e)
                                },
                                label = { Text("آخر 7 أيام") }
                            )
                            FilterChip(
                                selected = filter.periodFrom == DateUtils.currentMonthStartIso() && filter.periodTo == DateUtils.currentMonthEndIso(),
                                onClick = {
                                    onUpdatePeriod(DateUtils.currentMonthStartIso(), DateUtils.currentMonthEndIso())
                                },
                                label = { Text("هذا الشهر") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val (s, e) = DateUtils.previousMonthRange()
                                    onUpdatePeriod(s, e)
                                },
                                label = { Text("الشهر السابق") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val (s, e) = DateUtils.last90DaysRange()
                                    onUpdatePeriod(s, e)
                                },
                                label = { Text("آخر 3 شهور") }
                            )
                            FilterChip(
                                selected = false,
                                onClick = {
                                    val (s, e) = DateUtils.thisYearRange()
                                    onUpdatePeriod(s, e)
                                },
                                label = { Text("هذا العام") }
                            )
                        }

                        OutlinedTextField(
                            value = filter.searchQuery,
                            onValueChange = onSetSearchQuery,
                            placeholder = { Text("تصفية بكود العامل أو الاسم...") },
                            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = "بحث") },
                            trailingIcon = {
                                if (filter.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { onSetSearchQuery("") }) {
                                        Icon(Icons.Filled.Clear, contentDescription = "مسح")
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_search_input"),
                            shape = MaterialTheme.shapes.small
                        )

                        // Kind + Status Filters
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            FilterChip(
                                selected = filter.kindFilter == null,
                                onClick = { onSetKindFilter(null) },
                                label = { Text("الكل (إجازات + تصاريح)") }
                            )
                            FilterChip(
                                selected = filter.kindFilter == RecordKind.LEAVE,
                                onClick = { onSetKindFilter(if (filter.kindFilter == RecordKind.LEAVE) null else RecordKind.LEAVE) },
                                label = { Text("إجازات فقط") }
                            )
                            FilterChip(
                                selected = filter.kindFilter == RecordKind.PERMIT,
                                onClick = { onSetKindFilter(if (filter.kindFilter == RecordKind.PERMIT) null else RecordKind.PERMIT) },
                                label = { Text("تصاريح فقط") }
                            )
                            FilterChip(
                                selected = filter.statusFilter == DecisionStatus.APPROVED,
                                onClick = { onSetStatusFilter(if (filter.statusFilter == DecisionStatus.APPROVED) null else DecisionStatus.APPROVED) },
                                label = { Text("مقبول") }
                            )
                            FilterChip(
                                selected = filter.statusFilter == DecisionStatus.PENDING,
                                onClick = { onSetStatusFilter(if (filter.statusFilter == DecisionStatus.PENDING) null else DecisionStatus.PENDING) },
                                label = { Text("قيد الانتظار") }
                            )
                            FilterChip(
                                selected = filter.statusFilter == DecisionStatus.REJECTED,
                                onClick = { onSetStatusFilter(if (filter.statusFilter == DecisionStatus.REJECTED) null else DecisionStatus.REJECTED) },
                                label = { Text("مرفوض") }
                            )
                        }

                        if (reportData.availableDepartments.isNotEmpty()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                FilterChip(
                                    selected = filter.departmentFilter.isBlank(),
                                    onClick = { onSetDepartmentFilter("") },
                                    label = { Text("كل الإدارات") }
                                )
                                reportData.availableDepartments.forEach { dept ->
                                    FilterChip(
                                        selected = filter.departmentFilter == dept,
                                        onClick = { onSetDepartmentFilter(if (filter.departmentFilter == dept) "" else dept) },
                                        label = { Text(dept) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Summary KPI Bar
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        ReportMetricPill("إجمالي السجلات", summary.totalRecords.toString(), MaterialTheme.colorScheme.primary)
                        ReportMetricPill("إجازات", summary.leaveCount.toString(), Emerald800)
                        ReportMetricPill("تصاريح", summary.permitCount.toString(), MaterialTheme.colorScheme.secondary)
                        ReportMetricPill("مجموع الأيام", "${summary.totalDays} يوم", ExcelGreen)
                        ReportMetricPill("ساعات تصاريح", "${formatHours(summary.totalPermitHours)} س", MaterialTheme.colorScheme.secondary)
                        ReportMetricPill("مقبول", summary.approvedCount.toString(), StatusApprovedFg)
                        ReportMetricPill("معلق", summary.pendingCount.toString(), StatusPendingFg)
                        ReportMetricPill("مرفوض", summary.rejectedCount.toString(), StatusRejectedFg)
                    }
                }
            }

            // Export Actions (Save Excel + Share Excel)
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            saveExcelLauncher.launch(ExcelReportExporter.suggestedFileName(filter))
                        },
                        enabled = !isExporting && requests.isNotEmpty(),
                        modifier = Modifier
                            .weight(1.3f)
                            .height(52.dp)
                            .testTag("export_excel_save_btn"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = ExcelGreen,
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Filled.Download, contentDescription = "حفظ Excel", modifier = Modifier.size(20.dp))
                        Spacer(Modifier.size(6.dp))
                        Text("تصدير وحفظ Excel (.xlsx)", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isExporting = true
                                val intentResult = withContext(Dispatchers.IO) {
                                    runCatching {
                                        ExcelReportExporter.createShareableIntent(
                                            context = context,
                                            requests = requests,
                                            filter = filter,
                                            summary = summary
                                        )
                                    }
                                }
                                isExporting = false
                                intentResult.onSuccess { shareIntent ->
                                    context.startActivity(
                                        Intent.createChooser(shareIntent, "مشاركة تقرير الإجازات والتصاريح (Excel)")
                                    )
                                }.onFailure {
                                    onNotify("تعذر تجهيز ملف الإكسيل للمشاركة")
                                }
                            }
                        },
                        enabled = !isExporting && requests.isNotEmpty(),
                        modifier = Modifier
                            .weight(0.7f)
                            .height(52.dp)
                            .testTag("export_excel_share_btn"),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, ExcelGreen.copy(alpha = 0.6f))
                    ) {
                        Icon(Icons.Filled.Share, contentDescription = "مشاركة", tint = ExcelGreen, modifier = Modifier.size(19.dp))
                        Spacer(Modifier.size(5.dp))
                        Text("مشاركة", color = ExcelGreen, maxLines = 1)
                    }
                }
            }

            // View Mode Toggle Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "معاينة التقرير (${requests.size} سجل)",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        FilterChip(
                            selected = tableMode,
                            onClick = { tableMode = true },
                            label = { Text("جدول إكسيل") },
                            leadingIcon = {
                                Icon(Icons.Filled.TableChart, contentDescription = "جدول", modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("report_view_table_btn")
                        )
                        FilterChip(
                            selected = !tableMode,
                            onClick = { tableMode = false },
                            label = { Text("بطاقات") },
                            leadingIcon = {
                                Icon(Icons.Filled.ViewAgenda, contentDescription = "بطاقات", modifier = Modifier.size(16.dp))
                            },
                            modifier = Modifier.testTag("report_view_cards_btn")
                        )
                    }
                }
            }

            if (requests.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Filled.TableChart,
                        title = "لا توجد إجازات أو تصاريح ضمن هذه الفترة",
                        description = "غيّر تاريخ البداية أو النهاية أو أضف سجلات جديدة لعرض التقرير وتصدير شيت الإكسيل."
                    )
                }
            } else if (tableMode) {
                item {
                    ReportExcelPreviewTable(
                        requests = requests,
                        periodLabel = filter.periodLabel,
                        totalDays = summary.totalDays,
                        onRowClick = onOpenRequestDetail
                    )
                }
            } else {
                itemsIndexed(requests, key = { _, item -> item.id }) { idx, req ->
                    ReportDetailCard(
                        index = idx + 1,
                        periodLabel = filter.periodLabel,
                        request = req,
                        onClick = { onOpenRequestDetail(req) }
                    )
                }
            }

            item { Spacer(Modifier.height(20.dp)) }
        }
    }
}

@Composable
private fun ReportMetricPill(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = color,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ReportExcelPreviewTable(
    requests: List<LeavePermitRequest>,
    periodLabel: String,
    totalDays: Long,
    onRowClick: (LeavePermitRequest) -> Unit
) {
    val stepCount = maxOf(4, requests.maxOfOrNull { it.steps.size } ?: 4).coerceAtMost(6)
    val horizontalScroll = rememberScrollState()

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.horizontalScroll(horizontalScroll)) {
            // Header Row
            Row(
                modifier = Modifier
                    .background(Emerald800)
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableHeaderCell("م", 42.dp)
                TableHeaderCell("تاريخ الفترة", 150.dp)
                TableHeaderCell("السجل", 76.dp)
                TableHeaderCell("النوع", 130.dp)
                TableHeaderCell("كود العامل", 92.dp)
                TableHeaderCell("اسم العامل", 155.dp)
                TableHeaderCell("الإدارة", 115.dp)
                TableHeaderCell("تاريخ البداية", 102.dp)
                TableHeaderCell("تاريخ النهاية", 102.dp)
                TableHeaderCell("الأيام", 68.dp)
                TableHeaderCell("وقت التصريح", 118.dp)
                TableHeaderCell("القرار النهائي", 104.dp)
                for (stepOrder in 1..stepCount) {
                    val label = when (stepOrder) {
                        1 -> "خطوة 1: المدير المباشر"
                        2 -> "خطوة 2: مدير الإدارة"
                        3 -> "خطوة 3: الموارد البشرية"
                        4 -> "خطوة 4: الإدارة العامة"
                        else -> "خطوة $stepOrder"
                    }
                    TableHeaderCell(label, 195.dp)
                }
            }

            // Data Rows
            requests.sortedWith(compareBy<LeavePermitRequest> { it.startDate }.thenBy { it.employeeCode })
                .forEachIndexed { idx, req ->
                    val bg = if (idx % 2 == 0) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                    Row(
                        modifier = Modifier
                            .background(bg)
                            .clickable { onRowClick(req) }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TableDataCell("${idx + 1}", 42.dp, bold = true)
                        TableDataCell(periodLabel, 150.dp)
                        TableDataCell(req.kindEnum.labelAr, 76.dp, bold = true)
                        TableDataCell(req.requestType, 130.dp)
                        TableDataCell(req.employeeCode, 92.dp, bold = true)
                        TableDataCell(req.employeeName, 155.dp, align = TextAlign.Start)
                        TableDataCell(req.department, 115.dp)
                        TableDataCell(req.startDate, 102.dp)
                        TableDataCell(req.endDate, 102.dp)
                        TableDataCell("${req.durationDays}", 68.dp, bold = true)
                        TableDataCell(req.permitTimeDisplay, 118.dp)
                        StatusTableCell(req.statusEnum, req.statusEnum.labelAr, 104.dp)
                        for (stepOrder in 1..stepCount) {
                            val step = req.steps.firstOrNull { it.stepOrder.toInt() == stepOrder }
                            if (step != null) {
                                StatusTableCell(step.decisionEnum, step.formatForExcel(), 195.dp)
                            } else {
                                TableDataCell("-", 195.dp)
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }

            // Totals Row
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f))
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TableDataCell("", 42.dp)
                TableDataCell("الإجمالي العام", 150.dp, bold = true)
                TableDataCell("${requests.size} سجل", 76.dp, bold = true)
                TableDataCell("", 130.dp)
                TableDataCell("", 92.dp)
                TableDataCell("", 155.dp)
                TableDataCell("", 115.dp)
                TableDataCell("", 102.dp)
                TableDataCell("", 102.dp)
                TableDataCell("$totalDays", 68.dp, bold = true)
                TableDataCell("", 118.dp)
                TableDataCell("", 104.dp)
                repeat(stepCount) { TableDataCell("", 195.dp) }
            }
        }
    }
}

@Composable
private fun TableHeaderCell(text: String, width: Dp) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 6.dp)
    )
}

@Composable
private fun TableDataCell(
    text: String,
    width: Dp,
    bold: Boolean = false,
    align: TextAlign = TextAlign.Center
) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = align,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier
            .width(width)
            .padding(horizontal = 6.dp)
    )
}

@Composable
private fun StatusTableCell(
    status: DecisionStatus,
    text: String,
    width: Dp
) {
    val (bg, fg) = when (status) {
        DecisionStatus.APPROVED -> StatusApprovedBg to StatusApprovedFg
        DecisionStatus.REJECTED -> StatusRejectedBg to StatusRejectedFg
        DecisionStatus.PENDING -> StatusPendingBg to StatusPendingFg
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(6.dp),
        modifier = Modifier
            .width(width)
            .padding(horizontal = 4.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            maxLines = 3,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ReportDetailCard(
    index: Int,
    periodLabel: String,
    request: LeavePermitRequest,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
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
                    Text(
                        text = "#$index",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    RecordKindBadge(request.kindEnum)
                    Text(
                        text = request.requestType,
                        style = MaterialTheme.typography.labelMedium
                    )
                }
                StatusBadge(request.statusEnum)
            }
            Text(
                text = "${request.employeeName} (${request.employeeCode}) • ${request.department}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "تاريخ الفترة: $periodLabel",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "البداية: ${request.startDate}  |  النهاية: ${request.endDate}  |  المدة: ${request.durationDays} يوم",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(
                text = "قرار الإدارات بكل الخطوات:",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            request.sortedSteps.forEach { step ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${step.stepOrder}. ${step.departmentName}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        val detail = listOfNotNull(
                            step.decidedBy.takeIf { it.isNotBlank() },
                            step.decisionDate.takeIf { it.isNotBlank() },
                            step.notes.takeIf { it.isNotBlank() }
                        ).joinToString(" • ")
                        if (detail.isNotBlank()) {
                            Text(
                                text = detail,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusBadge(step.decisionEnum)
                }
            }
        }
    }
}
