package com.dronedirector.ledgerly.core

import com.dronedirector.ledgerly.core.pdf.InvoiceLayout
import com.dronedirector.ledgerly.core.pdf.PdfFactory
import com.dronedirector.ledgerly.core.pdf.ReportLayout
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Everything the accountant needs for one year in one zip: the report (PDF + CSV), all
 * documents as PDFs, spreadsheets of invoices, payments, expenses, bills and trips, and
 * every receipt photo — named by date and supplier.
 */
object YearEnd {
    fun build(pdf: PdfFactory, workDir: File, st: Store, year: Int, progress: (Float) -> Unit = {}): ByteArray {
        val from = LocalDate.of(year, 1, 1).toEpochDay()
        val to = LocalDate.of(year, 12, 31).toEpochDay()
        val p = Reports.Period(from, to, "$year")
        val bo = ByteArrayOutputStream()
        val tmp = File(workDir, "yearend-$year").apply { deleteRecursively(); mkdirs() }
        fun clean(s: String) = s.replace(Regex("[^A-Za-z0-9æøåÆØÅðÐ._ -]"), "_").trim().take(60)
        try {
            ZipOutputStream(bo).use { z ->
                fun put(name: String, bytes: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
                fun csv(name: String, s: String) = put(name, ("﻿" + s).toByteArray())
                put("README.txt", ("${st.company.name} — year-end pack $year\n" +
                    "Made with Ledgerly Pro ${LocalDate.now()}.\n\n" +
                    "Report-$year.pdf / .csv  — ${st.company.taxName}, profit & loss, unpaid invoices\n" +
                    "Documents/               — every invoice, credit note, quote and purchase order dated $year\n" +
                    "Receipts/                — receipt photos of the year's expenses and bills\n" +
                    "*.csv                    — spreadsheets (open in Excel or Google Sheets)\n").toByteArray())
                put("Report-$year.pdf", ReportLayout.write(pdf, tmp, st, p).readBytes())
                csv("Report-$year.csv", Reports.csv(st, p))
                val docs = st.docs.filter { it.issueDate in from..to && it.status != DocStatus.DRAFT }
                val yearStore = st // filters below
                csv("Documents-$year.csv", CsvExport.documents(yearStore).lines().let { l ->
                    (listOf(l.first()) + l.drop(1).filter { row -> docs.any { row.contains("\"${it.number}\"") } }).joinToString("\n")
                })
                csv("Payments-$year.csv", CsvExport.payments(st).lines().let { l ->
                    (listOf(l.first()) + l.drop(1).filter { it.endsWith(year.toString()) || it.split(",").firstOrNull()?.endsWith(year.toString()) == true }).joinToString("\n")
                })
                csv("Expenses-$year.csv", CsvExport.expenses(st).lines().let { l ->
                    (listOf(l.first()) + l.drop(1).filter { it.split(",").firstOrNull()?.endsWith(year.toString()) == true }).joinToString("\n")
                })
                csv("Trips-$year.csv", CsvExport.trips(st).lines().let { l ->
                    (listOf(l.first()) + l.drop(1).filter { it.split(",").firstOrNull()?.endsWith(year.toString()) == true }).joinToString("\n")
                })
                csv("Customers.csv", CsvExport.customers(st))
                val logo = st.logoBytes()
                docs.forEachIndexed { i, d ->
                    val f = InvoiceLayout.write(pdf, File(tmp, InvoiceLayout.fileName(d)), d, st.company, st.customer(d.customerId), logo)
                    put("Documents/${d.type.title.replace(" ", "")}s/${InvoiceLayout.fileName(d)}", f.readBytes())
                    f.delete()
                    progress(0.1f + 0.6f * (i + 1) / docs.size.coerceAtLeast(1))
                }
                val exps = st.expenses.filter { it.date in from..to }
                exps.forEachIndexed { i, e ->
                    e.receiptPaths.forEachIndexed { j, n ->
                        val b = st.receiptBytes(n) ?: return@forEachIndexed
                        val ext = n.substringAfterLast('.', "jpg")
                        put("Receipts/${LocalDate.ofEpochDay(e.date)}_${clean(e.vendor.ifBlank { e.category })}_${fmtNum(e.amount).replace(".", "").replace(",", "-")}${if (j > 0) "_${j + 1}" else ""}.$ext", b)
                    }
                    progress(0.7f + 0.3f * (i + 1) / exps.size.coerceAtLeast(1))
                }
            }
        } finally { tmp.deleteRecursively() }
        return bo.toByteArray()
    }
}
