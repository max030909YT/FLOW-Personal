package personal.flow

import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private fun xmlText(s: String) = s.filter { it == '\n' || it == '\r' || it == '\t' || it.code >= 32 }
    .replace("&","&amp;").replace("<","&lt;").replace(">","&gt;").replace("\"","&quot;")

fun writeWorkbook(out: OutputStream, d: FlowData) {
    val rows = listOf(listOf("Дата","Счёт","Название","Категория","Тип","Сумма","Валюта")) +
        d.entries.filter { !it.hidden }.sortedByDescending { it.date }.map { e ->
            listOf(dateText(e.date),d.accounts.find { it.id==e.account }?.name ?: "",e.title,e.category,e.kind,inputMoney(e.amount),d.currency)
        }
    ZipOutputStream(out).use { zip ->
        fun part(name: String, text: String) {
            zip.putNextEntry(ZipEntry(name)); zip.write(text.toByteArray(Charsets.UTF_8)); zip.closeEntry()
        }
        part("[Content_Types].xml","""<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Default Extension="xml" ContentType="application/xml"/><Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/><Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/></Types>""")
        part("_rels/.rels","""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/></Relationships>""")
        part("xl/workbook.xml","""<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets><sheet name="Операции" sheetId="1" r:id="rId1"/></sheets></workbook>""")
        part("xl/_rels/workbook.xml.rels","""<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/></Relationships>""")
        val sheet=buildString {
            append("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"><sheetData>""")
            rows.forEachIndexed { index,row ->
                append("<row r=\"").append(index+1).append("\">")
                row.forEachIndexed { col,value ->
                    val ref= ('A'.code+col).toChar().toString()+(index+1)
                    if(index>0 && col==5) append("<c r=\"").append(ref).append("\"><v>").append(value).append("</v></c>")
                    else append("<c r=\"").append(ref).append("\" t=\"inlineStr\"><is><t xml:space=\"preserve\">")
                        .append(xmlText(value)).append("</t></is></c>")
                }
                append("</row>")
            }
            append("</sheetData></worksheet>")
        }
        part("xl/worksheets/sheet1.xml",sheet)
    }
}
