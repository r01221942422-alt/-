package com.example.export

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.example.model.ApprovalStep
import com.example.model.DateUtils
import com.example.model.DecisionStatus
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.model.ReportFilter
import com.example.model.ReportSummary
import com.example.model.formatHours
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pure Kotlin OOXML (.xlsx) workbook generator with zero heavy POI dependencies.
 * Produces genuine Excel 2007+ files with:
 *  - Right-to-Left Arabic sheet layout
 *  - Styled emerald headers, color-coded decision statuses, borders, wrapped cells
 *  - Frozen header row & auto-sized column widths
 *  - Sheet 1: Full Date-Range Leave & Permit Report with every department step decision
 *  - Sheet 2: Summary Breakdown by Department and Approval Step
 *  - Live Excel SUM formula for total days
 */
object ExcelReportExporter {

    const val XLSX_MIME_TYPE =
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"

    fun suggestedFileName(filter: ReportFilter): String {
        val kindTag = when (filter.kindFilter) {
            RecordKind.LEAVE -> "اجازات"
            RecordKind.PERMIT -> "تصاريح"
            null -> "اجازات_وتصاريح"
        }
        return "تقرير_${kindTag}_${filter.periodFrom}_الى_${filter.periodTo}.xlsx"
    }

    fun generateReportBytes(
        requests: List<LeavePermitRequest>,
        filter: ReportFilter,
        summary: ReportSummary,
        generatedDate: String = DateUtils.todayIso()
    ): ByteArray {
        val baos = ByteArrayOutputStream()
        writeWorkbook(baos, requests, filter, summary, generatedDate)
        return baos.toByteArray()
    }

    fun writeReportToStream(
        outputStream: OutputStream,
        requests: List<LeavePermitRequest>,
        filter: ReportFilter,
        summary: ReportSummary,
        generatedDate: String = DateUtils.todayIso()
    ) {
        writeWorkbook(outputStream, requests, filter, summary, generatedDate)
    }

    fun createShareableIntent(
        context: Context,
        requests: List<LeavePermitRequest>,
        filter: ReportFilter,
        summary: ReportSummary
    ): Intent {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val safeFile = File(reportsDir, suggestedFileName(filter))
        safeFile.outputStream().use { out ->
            writeWorkbook(out, requests, filter, summary, DateUtils.todayIso())
        }
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            safeFile
        )
        return Intent(Intent.ACTION_SEND).apply {
            type = XLSX_MIME_TYPE
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "تقرير الإجازات والتصاريح (${filter.periodLabel})")
            putExtra(
                Intent.EXTRA_TEXT,
                "مرفق تقرير الإجازات والتصاريح للفترة ${filter.periodLabel} - إجمالي السجلات: ${summary.totalRecords} - إجمالي الأيام: ${summary.totalDays}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun writeWorkbook(
        outputStream: OutputStream,
        requests: List<LeavePermitRequest>,
        filter: ReportFilter,
        summary: ReportSummary,
        generatedDate: String
    ) {
        val stepCount = maxOf(
            4,
            requests.maxOfOrNull { it.steps.size } ?: 4
        ).coerceAtMost(6)

        val stepHeaders = (1..stepCount).map { order ->
            val customName = requests
                .firstNotNullOfOrNull { req ->
                    req.steps.firstOrNull { it.stepOrder.toInt() == order }?.departmentName?.takeIf { it.isNotBlank() }
                }
            val defaultName = when (order) {
                1 -> "المدير المباشر"
                2 -> "مدير الإدارة"
                3 -> "إدارة الموارد البشرية"
                4 -> "الإدارة العامة"
                else -> "اعتماد $order"
            }
            "خطوة $order: ${customName ?: defaultName}"
        }

        ZipOutputStream(outputStream).use { zip ->
            zip.putUtf8Entry("[Content_Types].xml", contentTypesXml())
            zip.putUtf8Entry("_rels/.rels", rootRelsXml())
            zip.putUtf8Entry("xl/workbook.xml", workbookXml())
            zip.putUtf8Entry("xl/_rels/workbook.xml.rels", workbookRelsXml())
            zip.putUtf8Entry("xl/styles.xml", stylesXml())
            zip.putUtf8Entry(
                "xl/worksheets/sheet1.xml",
                detailSheetXml(requests, filter, summary, generatedDate, stepHeaders, stepCount)
            )
            zip.putUtf8Entry(
                "xl/worksheets/sheet2.xml",
                summarySheetXml(requests, filter, summary, generatedDate, stepHeaders, stepCount)
            )
        }
    }

    private fun ZipOutputStream.putUtf8Entry(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray(Charsets.UTF_8))
        closeEntry()
    }

    private fun detailSheetXml(
        requests: List<LeavePermitRequest>,
        filter: ReportFilter,
        summary: ReportSummary,
        generatedDate: String,
        stepHeaders: List<String>,
        stepCount: Int
    ): String {
        val totalCols = 13 + stepCount // A..L (12) + steps + notes (last col)
        val lastColLetter = colLetter(totalCols)

        val sb = StringBuilder(16_384)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView rightToLeft="1" tabSelected="1" workbookViewId="0">""")
        sb.append("""<pane ySplit="4" topLeftCell="A5" activePane="bottomLeft" state="frozen"/>""")
        sb.append("""</sheetView></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="22"/>""")

        // Column widths
        val widths = mutableListOf(
            6.0,   // A: م
            24.0,  // B: تاريخ الفترة
            11.0,  // C: نوع السجل
            18.0,  // D: التصنيف
            13.0,  // E: كود العامل
            24.0,  // F: اسم العامل
            18.0,  // G: الإدارة / القسم
            14.0,  // H: تاريخ البداية
            14.0,  // I: تاريخ النهاية
            11.0,  // J: عدد الأيام
            18.0,  // K: وقت التصريح / الساعات
            15.0   // L: القرار النهائي
        )
        repeat(stepCount) { widths.add(30.0) } // M.. : خطوات قرار الإدارات
        widths.add(28.0) // ملاحظات / السبب

        sb.append("<cols>")
        widths.forEachIndexed { idx, w ->
            val col = idx + 1
            sb.append("""<col min="$col" max="$col" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols>")

        sb.append("<sheetData>")

        // Row 1: Title Banner
        sb.append("""<row r="1" ht="34" customHeight="1">""")
        sb.append(strCell("A1", "تقرير الإجازات والتصاريح بين فترتين", STYLE_TITLE))
        for (c in 2..totalCols) sb.append(emptyCell("${colLetter(c)}1", STYLE_TITLE))
        sb.append("</row>")

        // Row 2: Period & Summary Metadata
        val metaText = "تاريخ الفترة: ${filter.periodLabel}   |   تاريخ الإصدار: $generatedDate   |   إجمالي السجلات: ${summary.totalRecords} (إجازات: ${summary.leaveCount} / تصاريح: ${summary.permitCount})   |   إجمالي الأيام: ${summary.totalDays}"
        sb.append("""<row r="2" ht="24" customHeight="1">""")
        sb.append(strCell("A2", metaText, STYLE_META))
        for (c in 2..totalCols) sb.append(emptyCell("${colLetter(c)}2", STYLE_META))
        sb.append("</row>")

        // Row 3: Blank spacer
        sb.append("""<row r="3" ht="8" customHeight="1"/>""")

        // Row 4: Table Headers
        val headers = mutableListOf(
            "م",
            "تاريخ الفترة",
            "نوع السجل",
            "نوع الإجازة / التصريح",
            "كود العامل",
            "اسم العامل",
            "الإدارة / القسم",
            "تاريخ البداية",
            "تاريخ النهاية",
            "عدد الأيام",
            "وقت التصريح / الساعات",
            "الحالة النهائية"
        )
        headers.addAll(stepHeaders)
        headers.add("السبب / ملاحظات")

        sb.append("""<row r="4" ht="30" customHeight="1">""")
        headers.forEachIndexed { idx, h ->
            sb.append(strCell("${colLetter(idx + 1)}4", h, STYLE_HEADER))
        }
        sb.append("</row>")

        // Data rows starting at row 5
        val sortedRequests = requests.sortedWith(
            compareBy<LeavePermitRequest> { it.startDate }.thenBy { it.employeeCode }
        )

        sortedRequests.forEachIndexed { idx, req ->
            val r = 5 + idx
            val baseStyle = if (idx % 2 == 0) STYLE_DATA_EVEN else STYLE_DATA_ODD
            val centerStyle = if (idx % 2 == 0) STYLE_CENTER_EVEN else STYLE_CENTER_ODD
            val statusStyle = statusCellStyle(req.statusEnum)
            val kindStyle = if (req.kindEnum == RecordKind.PERMIT) STYLE_PERMIT_BADGE else centerStyle

            sb.append("""<row r="$r" ht="36" customHeight="1">""")
            sb.append(numCell("A$r", (idx + 1).toDouble(), centerStyle))
            sb.append(strCell("B$r", filter.periodLabel, centerStyle))
            sb.append(strCell("C$r", req.kindEnum.labelAr, kindStyle))
            sb.append(strCell("D$r", req.requestType, baseStyle))
            sb.append(strCell("E$r", req.employeeCode, centerStyle))
            sb.append(strCell("F$r", req.employeeName, baseStyle))
            sb.append(strCell("G$r", req.department, centerStyle))
            sb.append(strCell("H$r", req.startDate, centerStyle))
            sb.append(strCell("I$r", req.endDate, centerStyle))
            sb.append(numCell("J$r", req.durationDays.toDouble(), centerStyle))
            sb.append(strCell("K$r", req.permitTimeDisplay, centerStyle))
            sb.append(strCell("L$r", req.statusEnum.labelAr, statusStyle))

            for (stepOrder in 1..stepCount) {
                val col = colLetter(12 + stepOrder)
                val step = req.steps.firstOrNull { it.stepOrder.toInt() == stepOrder }
                if (step != null) {
                    sb.append(strCell("$col$r", step.formatForExcel(), statusCellStyle(step.decisionEnum)))
                } else {
                    sb.append(strCell("$col$r", "-", centerStyle))
                }
            }

            val notesCol = colLetter(totalCols)
            sb.append(strCell("$notesCol$r", req.reason.ifBlank { "-" }, baseStyle))
            sb.append("</row>")
        }

        // Total Row
        val totalRow = 5 + sortedRequests.size
        sb.append("""<row r="$totalRow" ht="26" customHeight="1">""")
        sb.append(strCell("A$totalRow", "", STYLE_TOTAL))
        sb.append(strCell("B$totalRow", "الإجمالي العام", STYLE_TOTAL))
        sb.append(strCell("C$totalRow", "${summary.totalRecords} سجل", STYLE_TOTAL))
        sb.append(strCell("D$totalRow", "إجازات: ${summary.leaveCount} | تصاريح: ${summary.permitCount}", STYLE_TOTAL))
        for (c in 5..9) sb.append(emptyCell("${colLetter(c)}$totalRow", STYLE_TOTAL))
        if (sortedRequests.isNotEmpty()) {
            sb.append(formulaCell("J$totalRow", "SUM(J5:J${totalRow - 1})", summary.totalDays.toDouble(), STYLE_TOTAL))
        } else {
            sb.append(numCell("J$totalRow", 0.0, STYLE_TOTAL))
        }
        sb.append(strCell("K$totalRow", "${formatHours(summary.totalPermitHours)} ساعة", STYLE_TOTAL))
        sb.append(strCell("L$totalRow", "مقبول: ${summary.approvedCount} | مرفوض: ${summary.rejectedCount}", STYLE_TOTAL))
        for (c in 13..totalCols) sb.append(emptyCell("${colLetter(c)}$totalRow", STYLE_TOTAL))
        sb.append("</row>")

        sb.append("</sheetData>")

        // Merge title & metadata banners
        sb.append("""<mergeCells count="2">""")
        sb.append("""<mergeCell ref="A1:${lastColLetter}1"/>""")
        sb.append("""<mergeCell ref="A2:${lastColLetter}2"/>""")
        sb.append("""</mergeCells>""")

        sb.append("""<autoFilter ref="A4:${lastColLetter}${maxOf(4, totalRow - 1)}"/>""")
        sb.append("""<pageMargins left="0.3" right="0.3" top="0.4" bottom="0.4" header="0.2" footer="0.2"/>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun summarySheetXml(
        requests: List<LeavePermitRequest>,
        filter: ReportFilter,
        summary: ReportSummary,
        generatedDate: String,
        stepHeaders: List<String>,
        stepCount: Int
    ): String {
        val sb = StringBuilder(8_192)
        sb.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
        sb.append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
        sb.append("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>""")
        sb.append("""<sheetFormatPr defaultRowHeight="22"/>""")

        val widths = listOf(26.0, 14.0, 14.0, 14.0, 14.0, 14.0, 14.0)
        sb.append("<cols>")
        widths.forEachIndexed { i, w ->
            sb.append("""<col min="${i + 1}" max="${i + 1}" width="$w" customWidth="1"/>""")
        }
        sb.append("</cols>")

        sb.append("<sheetData>")

        // Title
        sb.append("""<row r="1" ht="32" customHeight="1">""")
        sb.append(strCell("A1", "ملخص تقرير الإجازات والتصاريح والإدارات", STYLE_TITLE))
        for (c in 2..7) sb.append(emptyCell("${colLetter(c)}1", STYLE_TITLE))
        sb.append("</row>")

        sb.append("""<row r="2" ht="22" customHeight="1">""")
        sb.append(strCell("A2", "الفترة: ${filter.periodLabel}   |   تاريخ الإصدار: $generatedDate", STYLE_META))
        for (c in 2..7) sb.append(emptyCell("${colLetter(c)}2", STYLE_META))
        sb.append("</row>")

        // KPI Section
        var row = 4
        sb.append("""<row r="$row" ht="26" customHeight="1">""")
        sb.append(strCell("A$row", "المؤشر", STYLE_HEADER))
        sb.append(strCell("B$row", "القيمة", STYLE_HEADER))
        sb.append("</row>")

        val kpis = listOf(
            "إجمالي السجلات" to summary.totalRecords.toDouble(),
            "عدد الإجازات" to summary.leaveCount.toDouble(),
            "عدد التصاريح" to summary.permitCount.toDouble(),
            "إجمالي الأيام" to summary.totalDays.toDouble(),
            "إجمالي ساعات التصاريح" to ((summary.totalPermitHours * 10).toLong() / 10.0),
            "السجلات المقبولة نهائياً" to summary.approvedCount.toDouble(),
            "السجلات المرفوضة" to summary.rejectedCount.toDouble(),
            "السجلات قيد الانتظار" to summary.pendingCount.toDouble()
        )
        kpis.forEachIndexed { idx, (label, value) ->
            row++
            val s = if (idx % 2 == 0) STYLE_DATA_EVEN else STYLE_DATA_ODD
            val sc = if (idx % 2 == 0) STYLE_CENTER_EVEN else STYLE_CENTER_ODD
            sb.append("""<row r="$row" ht="22" customHeight="1">""")
            sb.append(strCell("A$row", label, s))
            sb.append(numCell("B$row", value, sc))
            sb.append("</row>")
        }

        // Department Breakdown
        row += 2
        sb.append("""<row r="$row" ht="26" customHeight="1">""")
        listOf("الإدارة / القسم", "الإجمالي", "إجازات", "تصاريح", "أيام", "مقبول", "مرفوض").forEachIndexed { i, h ->
            sb.append(strCell("${colLetter(i + 1)}$row", h, STYLE_HEADER))
        }
        sb.append("</row>")

        val byDept = requests.groupBy { it.department.ifBlank { "غير محدد" } }.entries.sortedBy { it.key }
        byDept.forEachIndexed { idx, (dept, list) ->
            row++
            val s = if (idx % 2 == 0) STYLE_DATA_EVEN else STYLE_DATA_ODD
            val sc = if (idx % 2 == 0) STYLE_CENTER_EVEN else STYLE_CENTER_ODD
            sb.append("""<row r="$row" ht="22" customHeight="1">""")
            sb.append(strCell("A$row", dept, s))
            sb.append(numCell("B$row", list.size.toDouble(), sc))
            sb.append(numCell("C$row", list.count { it.kindEnum == RecordKind.LEAVE }.toDouble(), sc))
            sb.append(numCell("D$row", list.count { it.kindEnum == RecordKind.PERMIT }.toDouble(), sc))
            sb.append(numCell("E$row", list.sumOf { it.durationDays }.toDouble(), sc))
            sb.append(numCell("F$row", list.count { it.statusEnum == DecisionStatus.APPROVED }.toDouble(), STYLE_APPROVED))
            sb.append(numCell("G$row", list.count { it.statusEnum == DecisionStatus.REJECTED }.toDouble(), STYLE_REJECTED))
            sb.append("</row>")
        }

        // Step Breakdown
        row += 2
        sb.append("""<row r="$row" ht="26" customHeight="1">""")
        listOf("الخطوة / الإدارة المعتمدة", "مقبول", "مرفوض", "قيد الانتظار").forEachIndexed { i, h ->
            sb.append(strCell("${colLetter(i + 1)}$row", h, STYLE_HEADER))
        }
        sb.append("</row>")

        for (stepOrder in 1..stepCount) {
            row++
            val steps = requests.mapNotNull { r -> r.steps.firstOrNull { it.stepOrder.toInt() == stepOrder } }
            val label = stepHeaders.getOrNull(stepOrder - 1) ?: "خطوة $stepOrder"
            val s = if (stepOrder % 2 == 1) STYLE_DATA_EVEN else STYLE_DATA_ODD
            sb.append("""<row r="$row" ht="22" customHeight="1">""")
            sb.append(strCell("A$row", label, s))
            sb.append(numCell("B$row", steps.count { it.decisionEnum == DecisionStatus.APPROVED }.toDouble(), STYLE_APPROVED))
            sb.append(numCell("C$row", steps.count { it.decisionEnum == DecisionStatus.REJECTED }.toDouble(), STYLE_REJECTED))
            sb.append(numCell("D$row", steps.count { it.decisionEnum == DecisionStatus.PENDING }.toDouble(), STYLE_PENDING))
            sb.append("</row>")
        }

        sb.append("</sheetData>")
        sb.append("""<mergeCells count="2">""")
        sb.append("""<mergeCell ref="A1:G1"/>""")
        sb.append("""<mergeCell ref="A2:G2"/>""")
        sb.append("""</mergeCells>""")
        sb.append("</worksheet>")
        return sb.toString()
    }

    private fun statusCellStyle(status: DecisionStatus): Int = when (status) {
        DecisionStatus.APPROVED -> STYLE_APPROVED
        DecisionStatus.REJECTED -> STYLE_REJECTED
        DecisionStatus.PENDING -> STYLE_PENDING
    }

    private fun strCell(ref: String, text: String, styleId: Int): String =
        """<c r="$ref" t="inlineStr" s="$styleId"><is><t xml:space="preserve">${xmlEscape(text)}</t></is></c>"""

    private fun numCell(ref: String, value: Double, styleId: Int): String {
        val formatted = if (value % 1.0 == 0.0) {
            value.toLong().toString()
        } else {
            String.format(Locale.US, "%.2f", value)
        }
        return """<c r="$ref" s="$styleId"><v>$formatted</v></c>"""
    }

    private fun formulaCell(ref: String, formula: String, cachedValue: Double, styleId: Int): String =
        """<c r="$ref" s="$styleId"><f>$formula</f><v>${cachedValue.toLong()}</v></c>"""

    private fun emptyCell(ref: String, styleId: Int): String =
        """<c r="$ref" s="$styleId"/>"""

    private fun xmlEscape(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\u0000', '\u0001', '\u0002', '\u0003', '\u0004', '\u0005', '\u0006', '\u0007',
                '\u0008', '\u000B', '\u000C', '\u000E', '\u000F' -> {} // strip invalid XML 1.0 control chars
                else -> append(ch)
            }
        }
    }

    private fun colLetter(index1Based: Int): String {
        var n = index1Based
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.insert(0, ('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.toString()
    }

    private fun contentTypesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/worksheets/sheet2.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
</Types>"""

    private fun rootRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""

    private fun workbookXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="تقرير الإجازات والتصاريح" sheetId="1" r:id="rId1"/>
    <sheet name="ملخص الإدارات والخطوات" sheetId="2" r:id="rId2"/>
  </sheets>
</workbook>"""

    private fun workbookRelsXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet2.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""

    // Style indices
    private const val STYLE_TITLE = 1
    private const val STYLE_META = 2
    private const val STYLE_HEADER = 3
    private const val STYLE_DATA_EVEN = 4
    private const val STYLE_DATA_ODD = 5
    private const val STYLE_CENTER_EVEN = 6
    private const val STYLE_CENTER_ODD = 7
    private const val STYLE_APPROVED = 8
    private const val STYLE_REJECTED = 9
    private const val STYLE_PENDING = 10
    private const val STYLE_PERMIT_BADGE = 11
    private const val STYLE_TOTAL = 12

    private fun stylesXml(): String = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="7">
    <font><sz val="11"/><color rgb="FF102220"/><name val="Arial"/></font>
    <font><b/><sz val="15"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FF0B3D3B"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FF15803D"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FFB91C1C"/><name val="Arial"/></font>
    <font><b/><sz val="10"/><color rgb="FFB45309"/><name val="Arial"/></font>
  </fonts>
  <fills count="10">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF0B3D3B"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFD1F2EB"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF146C65"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFF4F7F5"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDCFCE7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFEE2E2"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFFEF3C7"/></patternFill></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FFDBEAFE"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border>
      <left style="thin"><color rgb="FFCBDAD5"/></left>
      <right style="thin"><color rgb="FFCBDAD5"/></right>
      <top style="thin"><color rgb="FFCBDAD5"/></top>
      <bottom style="thin"><color rgb="FFCBDAD5"/></bottom>
      <diagonal/>
    </border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="13">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="3" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="0" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="right" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="0" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="4" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="5" fillId="7" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="6" fillId="8" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="2" fillId="9" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
    <xf numFmtId="0" fontId="2" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1" readingOrder="2"/></xf>
  </cellXfs>
</styleSheet>"""
}
