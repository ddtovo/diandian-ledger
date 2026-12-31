package com.example.autoledger

data class PaymentEvent(
    val amountCents: Long,
    val merchant: String,
    val source: String,
    val category: String,
    val direction: String = "expense",
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val dedupKey: String = ""
)

object PaymentParser {
    private val amountRegex = Regex("""[¥￥]?\s*-?(\d{1,3}(,\d{3})*|\d+)\.(\d{2})""")
    private val merchantPatterns = listOf(
        Regex("""付款给\s*([^\s,，。¥￥\d-]{2,24})"""),
        Regex("""收款方[:：]?\s*([^\s,，。¥￥\d-]{2,24})"""),
        Regex("""商户[:：]?\s*([^\s,，。¥￥\d-]{2,24})"""),
        Regex("""交易对方[:：]?\s*([^\s,，。¥￥\d-]{2,24})"""),
        Regex("""向\s*([^\s,，。¥￥\d-]{2,24})\s*付款""")
    )

    fun parse(text: String, source: String): PaymentEvent? {
        val m = amountRegex.find(text) ?: return null
        val intPart = m.groupValues[1].replace(",", "")
        val dec = m.groupValues[3]
        val cents = intPart.toLongOrNull()?.times(100)?.plus(dec.toLongOrNull() ?: 0) ?: return null
        if (cents <= 0) return null

        val combined = text.trim()
        val isPaymentLike = listOf(
            "支付成功", "付款成功", "交易成功", "已支付", "已付款",
            "支付", "付款", "扣款", "消费", "转账", "退款", "收款"
        ).any { combined.contains(it) }
        if (!isPaymentLike) return null

        val direction = if (combined.contains("退款") || combined.contains("收款到账") ||
            combined.contains("收入") || combined.contains("已收款")
        ) "income" else "expense"

        var merchant = "未知商户"
        for (p in merchantPatterns) {
            val mm = p.find(combined)
            if (mm != null) {
                merchant = mm.groupValues[1].trim()
                break
            }
        }
        if (merchant == "未知商户") {
            merchant = when (source) {
                "支付宝" -> "支付宝商户"
                "微信" -> "微信支付"
                else -> source
            }
        }

        val category = guessCategory("$combined $merchant", direction)
        return PaymentEvent(cents, merchant, source, category, direction, combined.replace(Regex("\\s+"), " ").take(80))
    }

    fun guessCategory(text: String, direction: String = "expense"): String {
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
        val rules = listOf(
            "宠物医疗" to listOf("宠物医院", "兽医", "驱虫", "疫苗"),
            "宠物食品" to listOf("猫条", "猫粮", "狗粮", "宠物食品", "罐头", "冻干"),
            "宠物用品" to listOf("猫砂", "逗猫棒", "牵引绳", "宠物用品"),
            "宠物" to listOf("宠物", "猫", "狗"),
            "外卖" to listOf("美团外卖", "饿了么", "外卖"),
            "零食饮品" to listOf("奶茶", "咖啡", "瑞幸", "蜜雪", "喜茶", "霸王茶姬", "零食", "饮料", "水果"),
            "三餐" to listOf("美团", "餐厅", "肯德基", "麦当劳", "食堂", "饭店", "小吃", "面馆", "火锅", "烧烤", "胡辣汤", "肉夹馍", "鸭脖", "早餐", "午餐", "晚餐", "三餐", "快餐"),
            "打车" to listOf("滴滴", "花小猪", "曹操出行", "T3", "打车", "出租车"),
            "加油停车" to listOf("加油", "中石化", "中石油", "停车", "ETC", "高速"),
            "交通" to listOf("高德", "地铁", "公交", "12306", "铁路", "出行", "机票", "火车票"),
            "日用百货" to listOf("超市", "便利店", "日用", "纸巾", "洗衣液", "牙膏", "百货"),
            "购物" to listOf("淘宝", "天猫", "京东", "拼多多", "商场", "唯品会", "得物"),
            "房租房贷" to listOf("房租", "房贷", "月供", "租房"),
            "水电燃气" to listOf("水费", "电费", "燃气", "物业"),
            "居住" to listOf("居住", "住房"),
            "通讯" to listOf("话费", "中国移动", "中国联通", "中国电信", "宽带", "流量"),
            "医疗" to listOf("医院", "药房", "药店", "挂号", "诊所", "体检"),
            "娱乐" to listOf("电影", "游戏", "会员", "视频", "音乐", "KTV", "剧本杀", "网吧"),
            "学习" to listOf("书", "课程", "考试", "教育", "培训", "文具"),
            "服饰" to listOf("衣服", "鞋", "优衣库", "耐克", "阿迪", "裤子", "外套"),
            "美容" to listOf("美发", "理发", "美容", "化妆", "护肤"),
            "运动" to listOf("健身", "运动", "球", "游泳", "瑜伽"),
            "旅行" to listOf("酒店", "机票", "旅行", "景区", "门票", "民宿"),
            "人情" to listOf("礼物", "份子钱", "人情"),
            "保险" to listOf("保险", "医保", "社保"),
            "数码" to listOf("手机", "电脑", "耳机", "数码", "充电器"),
            "育儿" to listOf("奶粉", "尿不湿", "母婴", "儿童"),
            "还款" to listOf("还款", "信用卡还款", "花呗", "借呗", "白条"),
            "转账" to listOf("转账", "红包")
        )
        for ((cat, keys) in rules) {
            if (keys.any { text.contains(it, ignoreCase = true) }) return cat
        }
        return "其他"
    }

    val categoryIcons = mapOf(
        "三餐" to "🍜", "外卖" to "🥡", "零食饮品" to "🧋",
        "宠物食品" to "🐾", "宠物用品" to "🧸", "宠物医疗" to "🏥", "宠物" to "🐶",
        "交通" to "🚇", "打车" to "🚕", "加油停车" to "⛽",
        "购物" to "🛒", "日用百货" to "🧴",
        "居住" to "🏠", "房租房贷" to "🏘️", "水电燃气" to "💡",
        "通讯" to "📱", "医疗" to "💊", "娱乐" to "🎮", "学习" to "📚",
        "服饰" to "👕", "美容" to "💄", "运动" to "🏃", "旅行" to "✈️",
        "人情" to "🎁", "转账" to "💸", "还款" to "💳", "保险" to "🛡️",
        "数码" to "💻", "育儿" to "🍼",
        "工资" to "💰", "奖金" to "🧧", "退款" to "↩️", "兼职" to "💼",
        "理财" to "📈", "红包" to "🧧", "收入" to "💵", "其他" to "📦"
    )

    val allCategories = listOf(
        "三餐", "外卖", "零食饮品", "宠物食品", "宠物用品", "宠物医疗", "宠物",
        "交通", "打车", "加油停车", "购物", "日用百货",
        "居住", "房租房贷", "水电燃气", "通讯", "医疗", "娱乐", "学习",
        "服饰", "美容", "运动", "旅行", "人情", "转账", "还款",
        "保险", "数码", "育儿", "其他"
    )

    val incomeCategories = listOf("工资", "奖金", "退款", "兼职", "理财", "红包", "收入", "转账", "其他")
}
