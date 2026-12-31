package com.example.autoledger

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.zip.ZipInputStream

object AlipayBillParser {

    data class ParseResult(val events: List<PaymentEvent>, val skipped: Int, val message: String)

    fun parseBytes(raw: ByteArray): ParseResult {
        val bytes = if (isZip(raw)) unzipFirstCsv(raw) else raw
        if (bytes == null || bytes.isEmpty()) {
            return ParseResult(emptyList(), 0, "文件为空或 ZIP 里没有 CSV")
        }
        val text = decodeBytes(bytes)
        val lines = text.split("\r\n", "\n", "\r")
        var headerIndex = -1
        var cols: List<String> = emptyList()
        for (i in lines.indices) {
            val parsed = parseCsvLine(lines[i])
            if (parsed.any { it.contains("交易时间") } && parsed.any { it.contains("金额") } &&
                parsed.any { it.contains("收/支") || it.contains("收支") }
            ) {
                headerIndex = i
                cols = parsed.map { it.trim().removePrefix("\uFEFF") }
                break
            }
        }
        if (headerIndex < 0) {
            return ParseResult(emptyList(), 0, "没有识别到支付宝账单表头")
        }

        fun idx(vararg names: String): Int {
            for (n in names) {
                val i = cols.indexOfFirst { it == n || it.contains(n) }
                if (i >= 0) return i
            }
            return -1
        }

        val iTime = idx("交易时间", "付款时间")
        val iCategory = idx("交易分类", "分类")
        val iMerchant = idx("交易对方", "对方")
        val iItem = idx("商品说明", "商品名称", "商品")
        val iDir = idx("收/支", "收支")
        val iAmount = idx("金额")
        val iStatus = idx("交易状态", "当前状态")
        val iOrder = idx("交易订单号", "交易号", "订单号")
        val iNote = idx("备注")

        val events = mutableListOf<PaymentEvent>()
        var skipped = 0
        val df = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
        val df2 = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.CHINA)

        for (i in headerIndex + 1 until lines.size) {
            val row = parseCsvLine(lines[i])
            if (row.size <= maxOf(iTime, iAmount)) { skipped++; continue }
            val status = if (iStatus >= 0 && iStatus < row.size) row[iStatus].trim() else ""
            if (status.contains("关闭") || status.contains("失败") || status.contains("取消") || status.contains("等待")) {
                skipped++; continue
            }
            val dirRaw = if (iDir >= 0 && iDir < row.size) row[iDir].trim() else ""
            val direction = when {
                dirRaw.contains("支出") -> "expense"
                dirRaw.contains("收入") -> "income"
                dirRaw.contains("不计") -> { skipped++; continue }
                else -> "expense"
            }
            val amountRaw = row[iAmount].replace("¥", "").replace("￥", "").replace(",", "").trim()
            val amountVal = amountRaw.toDoubleOrNull()
if (amountVal == null) {
    skipped++
    continue
}
            val cents = (amountVal * 100).toLong()
            if (cents <= 0) { skipped++; continue }

            val timeRaw = row[iTime].trim()
            val createdAt = try { df.parse(timeRaw)?.time } catch (_: Exception) {
                try { df2.parse(timeRaw)?.time } catch (_: Exception) { null }
            } ?: System.currentTimeMillis()

            val merchant = if (iMerchant >= 0 && iMerchant < row.size) row[iMerchant].trim().ifEmpty { "支付宝商户" } else "支付宝商户"
            val item = if (iItem >= 0 && iItem < row.size) row[iItem].trim() else ""
            val noteRaw = if (iNote >= 0 && iNote < row.size) row[iNote].trim() else ""
            val note = listOf(item, noteRaw).filter { it.isNotEmpty() }.distinct().joinToString(" / ")

            val aliCat = if (iCategory >= 0 && iCategory < row.size) row[iCategory].trim() else ""
            val category = mapAlipayCategory(aliCat, merchant, item, note, direction)
            val orderId = if (iOrder >= 0 && iOrder < row.size) row[iOrder].trim() else ""
            val dedup = if (orderId.isNotEmpty()) "alipay_$orderId" else "alipay_${createdAt}_${cents}_${merchant.hashCode()}"

            events.add(
                PaymentEvent(
                    amountCents = cents,
                    merchant = merchant,
                    source = "支付宝账单",
                    category = category,
                    direction = direction,
                    note = note,
                    createdAt = createdAt,
                    dedupKey = dedup
                )
            )
        }
        return ParseResult(events, skipped, "解析完成：${events.size} 条")
    }

    private fun mapAlipayCategory(aliCat: String, merchant: String, item: String, note: String, direction: String): String {
        val text = "$aliCat $merchant $item $note"
        if (direction == "income") {
            return when {
                text.contains("退款") -> "退款"
                text.contains("工资") -> "工资"
                text.contains("奖金") -> "奖金"
                text.contains("兼职") -> "兼职"
                text.contains("理财") || text.contains("收益") -> "理财"
                text.contains("红包") -> "红包"
                else -> "收入"
            }
        }
        return PaymentParser.guessCategory(text, direction)
    }

    private fun isZip(raw: ByteArray): Boolean =
        raw.size >= 2 && raw[0] == 0x50.toByte() && raw[1] == 0x4B.toByte()

    private fun unzipFirstCsv(raw: ByteArray): ByteArray? {
        try {
            ZipInputStream(ByteArrayInputStream(raw)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory && entry.name.lowercase().endsWith(".csv")) {
                        val out = ByteArrayOutputStream()
                        val buf = ByteArray(8192)
                        while (true) {
                            val n = zis.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                        }
                        return out.toByteArray()
                    }
                    entry = zis.nextEntry
                }
            }
        } catch (_: Exception) {}
        return null
    }

    private fun decodeBytes(bytes: ByteArray): String {
        return try {
            val decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
            decoder.decode(ByteBuffer.wrap(bytes)).toString()
        } catch (_: CharacterCodingException) {
            String(bytes, Charset.forName("GB18030"))
        } catch (_: Exception) {
            String(bytes, Charsets.UTF_8)
        }
    }

    private fun parseCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (c == '"') {
                if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                    cur.append('"'); i++
                } else {
                    inQuotes = !inQuotes
                }
            } else if (c == ',' && !inQuotes) {
                out.add(cur.toString()); cur.setLength(0)
            } else {
                cur.append(c)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }
}
