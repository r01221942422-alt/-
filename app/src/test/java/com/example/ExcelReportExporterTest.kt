package com.example

import com.example.export.ExcelReportExporter
import com.example.model.ApprovalStep
import com.example.model.DateUtils
import com.example.model.DecisionStatus
import com.example.model.LeavePermitRequest
import com.example.model.RecordKind
import com.example.model.ReportFilter
import com.example.model.ReportSummary
import com.example.model.deriveOverallStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory

class ExcelReportExporterTest {

    @Test
    fun dateRangeAndWorkflowHelpersWorkCorrectly() {
        assertEquals(5L, DateUtils.daysBetweenInclusive("2026-12-01", "2026-12-05"))
        assertEquals(1L, DateUtils.daysBetweenInclusive("2026-12-10", "2026-12-10"))
        assertTrue(DateUtils.overlapsPeriod("2026-11-28", "2026-12-02", "2026-12-01", "2026-12-31"))
        assertFalse(DateUtils.overlapsPeriod("2026-11-01", "2026-11-25", "2026-12-01", "2026-12-31"))
        assertEquals(2.5, DateUtils.computePermitHours("09:00", "11:30"), 0.01)

        val approved = listOf(
            ApprovalStep(1, "المدير المباشر", DecisionStatus.APPROVED.name),
            ApprovalStep(2, "الموارد البشرية", DecisionStatus.APPROVED.name)
        )
        assertEquals(DecisionStatus.APPROVED, deriveOverallStatus(approved))

        val rejected = approved + ApprovalStep(3, "الإدارة العامة", DecisionStatus.REJECTED.name)
        assertEquals(DecisionStatus.REJECTED, deriveOverallStatus(rejected))

        val pending = approved + ApprovalStep(3, "الإدارة العامة", DecisionStatus.PENDING.name)
        assertEquals(DecisionStatus.PENDING, deriveOverallStatus(pending))
    }

    @Test
    fun exportedXlsxIsValidOoxmlWithRtlAndAllRequiredColumns() {
        val requests = listOf(
            LeavePermitRequest(
                id = "r1",
                recordKind = RecordKind.LEAVE.name,
                requestType = "إجازة سنوية",
                employeeCode = "EMP-101",
                employeeName = "أحمد & محمود",
                department = "الإنتاج",
                startDate = "2026-12-01",
                endDate = "2026-12-04",
                durationDays = 4L,
                reason = "ظروف <خاصة>",
                overallStatus = DecisionStatus.APPROVED.name,
                steps = listOf(
                    ApprovalStep(1, "المدير المباشر", DecisionStatus.APPROVED.name, "طارق", "2026-12-01", "موافق"),
                    ApprovalStep(2, "مدير الإدارة", DecisionStatus.APPROVED.name, "نادية", "2026-12-01", ""),
                    ApprovalStep(3, "إدارة الموارد البشرية", DecisionStatus.APPROVED.name, "كريم", "2026-12-01", "الرصيد متاح"),
                    ApprovalStep(4, "الإدارة العامة", DecisionStatus.APPROVED.name, "شريف", "2026-12-01", "")
                )
            ),
            LeavePermitRequest(
                id = "r2",
                recordKind = RecordKind.PERMIT.name,
                requestType = "تصريح خروج خاص",
                employeeCode = "EMP-202",
                employeeName = "فاطمة علي",
                department = "الجودة",
                startDate = "2026-12-10",
                endDate = "2026-12-10",
                durationDays = 1L,
                permitTimeFrom = "10:00",
                permitTimeTo = "12:30",
                permitHours = 2.5,
                reason = "مراجعة طبية",
                overallStatus = DecisionStatus.PENDING.name,
                steps = listOf(
                    ApprovalStep(1, "المدير المباشر", DecisionStatus.APPROVED.name, "حسن", "2026-12-10", "موافق"),
                    ApprovalStep(2, "مدير الإدارة", DecisionStatus.PENDING.name, "", "", ""),
                    ApprovalStep(3, "إدارة الموارد البشرية", DecisionStatus.PENDING.name, "", "", ""),
                    ApprovalStep(4, "الإدارة العامة", DecisionStatus.PENDING.name, "", "", "")
                )
            )
        )
        val filter = ReportFilter(periodFrom = "2026-12-01", periodTo = "2026-12-31")
        val summary = ReportSummary(
            totalRecords = 2,
            leaveCount = 1,
            permitCount = 1,
            totalDays = 5L,
            totalPermitHours = 2.5,
            approvedCount = 1,
            rejectedCount = 0,
            pendingCount = 1
        )

        val bytes = ExcelReportExporter.generateReportBytes(requests, filter, summary, "2026-12-22")
        assertTrue(bytes.isNotEmpty())

        val entries = mutableMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                entries[entry.name] = zis.readBytes().toString(Charsets.UTF_8)
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val expectedFiles = listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "xl/workbook.xml",
            "xl/_rels/workbook.xml.rels",
            "xl/styles.xml",
            "xl/worksheets/sheet1.xml",
            "xl/worksheets/sheet2.xml"
        )
        expectedFiles.forEach { file ->
            assertTrue("Missing OOXML entry: $file", entries.containsKey(file))
            // Parse strictly as XML to guarantee Excel opens cleanly
            val doc = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
            }.newDocumentBuilder().parse(ByteArrayInputStream(entries[file]!!.toByteArray(Charsets.UTF_8)))
            assertTrue(doc.documentElement.tagName.isNotEmpty())
        }

        val sheet1 = entries["xl/worksheets/sheet1.xml"]!!
        assertTrue(sheet1.contains("""rightToLeft="1""""))
        assertTrue(sheet1.contains("تاريخ الفترة"))
        assertTrue(sheet1.contains("كود العامل"))
        assertTrue(sheet1.contains("EMP-101"))
        assertTrue(sheet1.contains("EMP-202"))
        assertTrue(sheet1.contains("تصريح خروج خاص"))
        assertTrue(sheet1.contains("SUM(J5:J6)"))
        assertTrue(sheet1.contains("أحمد &amp; محمود"))
        assertTrue(sheet1.contains("المدير المباشر"))
    }
}
