package com.example.autoledger

data class PaymentEvent(val amountCents: Long, val merchant: String, val source: String = "微信")

object PaymentParser {
    private val amountRegex = Regex("""[¥￥]?\s*(\d{1,3}(,\d{3})*|\d+)\.(\d{2})""")
    private val merchantPatterns = listOf(
        Regex("""付款给(.+?)(?:[,，。]|$)"""),
        Regex("""收款方[:：]\s*(.+?)(?:[,，。]|$)"""),
        Regex("""商户[:：]\s*(.+?)(?:[,，。]|$)""")
    )

    fun parse(text: String): PaymentEvent? {
        val m = amountRegex.find(text) ?: return null
        val intPart = m.groupValues[1].replace(",", "")
        val dec = m.groupValues[3]
        val cents = intPart.toLongOrNull()?.times(100)?.plus(dec.toLongOrNull() ?: 0) ?: return null
        var merchant = "未知商户"
        for (p in merchantPatterns) {
            val mm = p.find(text)
            if (mm != null) { merchant = mm.groupValues[1].trim(); break }
        }
        return PaymentEvent(cents, merchant)
    }
}
