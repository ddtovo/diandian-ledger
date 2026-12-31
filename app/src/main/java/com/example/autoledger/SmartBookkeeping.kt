package com.example.autoledger

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.charset.Charset
import java.text.SimpleDateFormat
import java.util.*
import java.util.zip.ZipInputStream

object SmartBookkeeping {

    data class Draft(
        val amountCents: Long,
        val direction: String,
        val category: String,
        val merchant: String,
        val note: String,
        val source: String,
        val createdAt: Long = System.currentTimeMillis(),
        val dedupKey: String = ""
    )

    // 中文数字转阿拉伯数字
    private fun cnToInt(s: String): Int {
        val map = mapOf('零' to 0, '一' to 1, '二' to 2, '两' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '七' to 7, '八' to 8, '九' to 9)
        var total = 0; var section = 0; var num = 0
        for (ch in s) {
            when {
                map.containsKey(ch) -> num = map[ch]!!
                ch == '十' -> { section += (if (num == 0) 1 else num) * 10; num = 0 }
                ch == '百' -> { section += (if (num == 0) 1 else num) * 100; num = 0 }
                ch == '千' -> { section += (if (num == 0) 1 else num) * 1000; num = 0 }
                ch == '万' -> { total += (section + num) * 10000; section = 0; num = 0 }
            }
        }
        return total + section + num
    }

    private fun extractAmountCents(text: String): Long? {
        val arabic = Regex("""(\d+(?:\.\d{1,2})?)""").findAll(text).mapNotNull { it.value.toDoubleOrNull() }.toList()
        // 优先带元/块/¥/RMB的
        val explicit = Regex("""[¥￥]?\s*(\d+(?:\.\d{1,2})?)\s*(?:元|块|块钱|rmb|RMB)?""").find(text)
        if (explicit != null) {
            val v = explicit.groupValues[1].toDoubleOrNull()
            if (v != null && v > 0) return (v * 100).toLong()
        }
        // 中文数字+块/元
        val cnMatch = Regex("""([零一二两三四五六七八九十百千万]+)\s*(?:块|元)([零一二三四五六七八九])?""").find(text)
        if (cnMatch != null) {
            val intPart = cnToInt(cnMatch.groupValues[1])
            val decStr = cnMatch.groupValues[2]
            val dec = if (decStr.isNotEmpty()) cnToInt(decStr) else 0
            val cents = intPart * 100L + if (dec > 0) dec * 10L else 0L
            if (cents > 0) return cents
        }
        return arabic.lastOrNull()?.takeIf { it > 0 }?.let { (it * 100).toLong() }
    }

    fun parseNatural(text: String, source: String = "AI记账"): List<Draft> {
        val chunks = text.split(Regex("""[；;。\n]|(?:，|,)\s*(?=(?:还有|然后|另外|以及|再记))""")).map { it.trim() }.filter { it.isNotEmpty() }
        val result = mutableListOf<Draft>()
        for (chunk in chunks) {
            val cents = extractAmountCents(chunk) ?: continue
            val income = listOf("收入", "收到", "工资", "奖金", "退款", "返现", "报销", "红包收", "赚了").any { chunk.contains(it) }
            val direction = if (income) "income" else "expense"
            val category = PaymentParser.guessCategory(chunk, direction)
            // 截取关键词作为商户/备注：去时间、金额、动词、废话
            var clean = chunk
            clean = clean.replace(Regex("""[¥￥]?\d+(?:\.\d{1,2})?\s*(?:元|块|块钱|RMB)?"""), " ")
            clean = clean.replace(Regex("""[零一二两三四五六七八九十百千万]+\s*(?:块|元)[零一二三四五六七八九]?"""), " ")
            val stopWords = listOf("今天", "昨天", "前天", "刚才", "早上", "上午", "中午", "下午", "晚上", "夜宵", "我", "花了", "用了", "付了", "消费", "买了", "买", "在", "的", "去", "给", "一笔", "记账", "记一笔", "大约", "大概", "块钱", "块", "元", "人民币")
            for (w in stopWords) clean = clean.replace(w, " ")
            clean = clean.replace(Regex("""\s+"""), " ").trim().trim('，', ',', '。', '.', '!', '！')
            val merchant = clean.take(20).ifEmpty { category }
            val note = clean.take(40)
            result.add(Draft(cents, direction, category, merchant, note, source))
        }
        return result
    }

    fun recognizePhoto(context: Context, uri: Uri, onDone: (String) -> Unit) {
        try {
            val image = InputImage.fromFilePath(context, uri)
            val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            recognizer.process(image)
                .addOnSuccessListener { onDone(it.text) }
                .addOnFailureListener { onDone("") }
        } catch (e: Exception) { onDone("") }
    }

    fun recognizeBitmap(context: Context, bitmap: android.graphics.Bitmap, onDone: (String) -> Unit) {
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            recognizer.process(image)
                .addOnSuccessListener { onDone(it.text) }
                .addOnFailureListener { onDone("") }
        } catch (e: Exception) { onDone("") }
    }

    // 通用多记账 App 账单导入（CSV/TSV/JSON/ZIP/支付宝）
    data class ImportResult(val drafts: List<Draft>, val skipped: Int, val summary: String)

    fun importAnyBill(raw: ByteArray, fileName: String): ImportResult {
        val bytes = if (isZip(raw)) unzipFirst(raw) ?: raw else raw
        val text = decode(bytes).trim()
        if (text.startsWith("{") || text.startsWith("[")) {
            return parseJsonBill(text)
        }
        val lines = text.split("\r\n", "\n", "\r").filter { it.isNotBlank() }
        if (lines.isEmpty()) return ImportResult(emptyList(), 0, "空文件")

        val first = parseCsvLine(lines[0])
        val hasHeader = first.any { it.contains("时间") || it.contains("金额") || it.contains("分类") || it.contains("备注") || it.contains("商户") || it.lowercase().contains("amount") }
        var cols = if (hasHeader) first.map { it.trim().removePrefix("\uFEFF") } else listOf("时间", "类型", "分类", "金额", "商户", "备注", "来源")
        val startLine = if (hasHeader) 1 else 0
        val delimTab = lines[0].contains("\t") && !lines[0].contains(",")

        fun idx(vararg names: String): Int {
            for (n in names) {
                val i = cols.indexOfFirst { it.equals(n, true) || it.contains(n, true) }
                if (i >= 0) return i
            }
            return -1
        }

        val iTime = idx("交易时间", "时间", "日期", "date", "time", "created_at")
        val iDir = idx("收/支", "类型", "收支", "direction", "type")
        val iCat = idx("分类", "交易分类", "category")
        val iAmt = idx("金额", "amount", "金额(元)", "money")
        val iMer = idx("交易对方", "商户", "商家", "merchant", "shop", "对方")
        val iNote = idx("备注", "商品说明", "商品名称", "说明", "note", "remark", "desc")
        val iStatus = idx("交易状态", "当前状态", "status")
        val iOrder = idx("交易订单号", "订单号", "交易号", "id", "order_id")
        val iSource = idx("来源", "支付方式", "账户", "account", "source")

        val drafts = mutableListOf<Draft>()
        var skipped = 0
        val df1 = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
        val df2 = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)
        val df3 = SimpleDateFormat("yyyy/MM/dd HH:mm:ss", Locale.CHINA)
        val df4 = SimpleDateFormat("yyyy/MM/dd HH:mm", Locale.CHINA)

        for (i in startLine until lines.size) {
            val row = if (delimTab) lines[i].split("\t") else parseCsvLine(lines[i])
            if (row.size <= maxOf(iTime, iAmt)) { skipped++; continue }
            val status = if (iStatus >= 0 && iStatus < row.size) row[iStatus].trim() else ""
            if (status.contains("关闭") || status.contains("失败") || status.contains("取消") || status.contains("等待") || status.equals("refunded", true)) { skipped++; continue }
            val amtRaw = if (iAmt >= 0 && iAmt < row.size) row[iAmt].replace("¥", "").replace("￥", "").replace(",", "").replace("元", "").trim() else ""
            val amt = amtRaw.toDoubleOrNull()
if (amt == null) { skipped++; continue }
            val cents = kotlin.math.abs(amt * 100).toLong()
            if (cents <= 0) { skipped++; continue }

            val dirRaw = if (iDir >= 0 && iDir < row.size) row[iDir].trim() else ""
            val income = dirRaw.contains("收入") || dirRaw.contains("income") || dirRaw.contains("+") || amt < 0
            val direction = if (income) "income" else "expense"

            val merchant = if (iMer >= 0 && iMer < row.size) row[iMer].trim() else ""
            val noteRaw = if (iNote >= 0 && iNote < row.size) row[iNote].trim() else ""
            val catRaw = if (iCat >= 0 && iCat < row.size) row[iCat].trim() else ""
            val srcRaw = if (iSource >= 0 && iSource < row.size) row[iSource].trim().ifEmpty { "导入" } else "导入"
            val category = if (catRaw.isNotEmpty() && (PaymentParser.allCategories.contains(catRaw) || PaymentParser.incomeCategories.contains(catRaw))) catRaw
            else PaymentParser.guessCategory("$catRaw $merchant $noteRaw", direction)

            val timeRaw = if (iTime >= 0 && iTime < row.size) row[iTime].trim() else ""
            val createdAt = listOf(df1, df2, df3, df4).firstNotNullOfOrNull { f -> try { f.parse(timeRaw)?.time } catch (_: Exception) { null } }
                ?: (timeRaw.toLongOrNull()?.let { if (it < 10000000000L) it * 1000 else it }) ?: System.currentTimeMillis()

            val order = if (iOrder >= 0 && iOrder < row.size) row[iOrder].trim() else ""
            val dedup = if (order.isNotEmpty()) "imp_${fileName.hashCode()}_$order" else "imp_${createdAt}_${cents}_${merchant.hashCode()}"

            drafts.add(Draft(cents, direction, category, merchant.ifEmpty { "导入商户" }, noteRaw, srcRaw, createdAt, dedup))
        }
        return ImportResult(drafts, skipped, "共解析 ${drafts.size} 条，跳过 $skipped 条")
    }

    private fun parseJsonBill(text: String): ImportResult {
        val drafts = mutableListOf<Draft>()
        try {
            val arr = if (text.trim().startsWith("[")) JSONArray(text) else JSONArray().put(JSONObject(text))
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val amt = o.optDouble("amount", o.optDouble("money", 0.0))
                if (amt == 0.0) continue
                val cents = kotlin.math.abs(amt * 100).toLong()
                val dir = if (o.optString("direction", o.optString("type", "")).contains("收") || amt < 0) "income" else "expense"
                val mer = o.optString("merchant", o.optString("shop", "导入商户"))
                val note = o.optString("note", o.optString("remark", ""))
                val cat = o.optString("category", PaymentParser.guessCategory("$mer $note", dir))
                val time = o.optLong("createdAt", o.optLong("time", System.currentTimeMillis()))
                drafts.add(Draft(cents, dir, cat, mer, note, o.optString("source", "导入"), time, "json_${time}_${cents}_${mer.hashCode()}"))
            }
        } catch (_: Exception) {}
        return ImportResult(drafts, 0, "JSON 导入 ${drafts.size} 条")
    }

    private fun isZip(raw: ByteArray): Boolean = raw.size >= 2 && raw[0] == 0x50.toByte() && raw[1] == 0x4B.toByte()

    private fun unzipFirst(raw: ByteArray): ByteArray? {
        try {
            ZipInputStream(ByteArrayInputStream(raw)).use { zis ->
                var e = zis.nextEntry
                while (e != null) {
                    if (!e.isDirectory && (e.name.endsWith(".csv", true) || e.name.endsWith(".txt", true) || e.name.endsWith(".json", true))) {
                        val out = ByteArrayOutputStream(); val buf = ByteArray(8192)
                        while (true) { val n = zis.read(buf); if (n <= 0) break; out.write(buf, 0, n) }
                        return out.toByteArray()
                    }
                    e = zis.nextEntry
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun decode(bytes: ByteArray): String = try {
        String(bytes, Charsets.UTF_8).removePrefix("\uFEFF")
    } catch (_: Exception) { String(bytes, Charset.forName("GB18030")) }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>(); val cur = StringBuilder(); var q = false; var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') { if (q && i + 1 < line.length && line[i + 1] == '"') { cur.append('"'); i++ } else q = !q }
            else if (c == ',' && !q) { out.add(cur.toString()); cur.setLength(0) }
            else cur.append(c)
            i++
        }
        out.add(cur.toString()); return out
    }
}
