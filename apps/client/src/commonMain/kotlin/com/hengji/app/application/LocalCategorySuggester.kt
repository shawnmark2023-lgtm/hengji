package com.hengji.app.application

import com.hengji.app.model.DemoTransaction
import com.hengji.app.model.HengjiCategories

/**
 * Recommends a lifestyle category on-device using prior local merchant history first,
 * falling back to deterministic Chinese keyword rules without leaving the device.
 */
object LocalCategorySuggester {
    private val keywordRules: List<Pair<String, Regex>> = listOf(
        "餐饮" to Regex(
            """(?:餐饮|早餐|午餐|晚餐|夜宵|外卖|饭店|餐厅|米线|面馆|拉面|饺子|快餐|小吃|火锅|烧烤|咖啡|奶茶|面包|烘焙|美团|饿了么|瑞幸|星巴克|霸王茶姬|喜茶|蜜雪|麦当劳|肯德基|海底捞|盒马|叮咚|山姆|食堂|\b(?:coffee|cafe|restaurant|starbucks|costa|pret|deliveroo|foodpanda|just\s*eat|tesco|aldi|sainsburys?|whole\s*foods|mcdonalds?|kfc|biryani|chai)\b)""",
            RegexOption.IGNORE_CASE,
        ),
        "交通" to Regex(
            """(?:交通|地铁|公交|一卡通|乘车|打车|加油|停车|滴滴|出行|高德|曹操|哈啰|青桔|12306|高铁|火车|动车|机票|航空|高速|过路费|充电桩|\b(?:metro|taxi|rail|train|bus|uber|careem|bykea|indrive|shell|petrol|fuel|easyjet|airline|emirates|tfl)\b)""",
            RegexOption.IGNORE_CASE,
        ),
        "医疗" to Regex(
            """(?:医疗|医院|诊所|挂号|药店|药房|买药|体检|牙科|口腔|眼科|医保|\b(?:pharmacy|clinic|hospital|medical|doctor|panadol|boots)\b)""",
            RegexOption.IGNORE_CASE,
        ),
        "学习" to Regex(
            """(?:学习|书店|图书|书籍|课程|网课|培训|考试|报名费|学费|文具|资料|\b(?:tuition|course|courses|textbook|bookstore|books?)\b)""",
            RegexOption.IGNORE_CASE,
        ),
        "服饰" to Regex(
            """(?:服饰|衣服|服装|裤子|鞋子|球鞋|运动鞋|羽绒服|优衣库|帽子|包包|穿搭|\b(?:clothes|clothing|apparel|uniqlo|nike|adidas|zara)\b)""",
            RegexOption.IGNORE_CASE,
        ),
        "娱乐" to Regex(
            """(?:娱乐|电影|影院|游戏|剧本杀|密室|演唱会|门票|旅游|酒店|景区|哔哩哔哩|腾讯视频|爱奇艺|优酷|网易云|QQ音乐|\b(?:movie|movies|game|games|cinema|concert|hotel|netflix|spotify|gym|puregym|steam|switch)\b)""",
            RegexOption.IGNORE_CASE,
        ),
        "数码" to Regex(
            """(?:数码|手机|电脑|笔记本|平板|相机|镜头|键盘|鼠标|耳机|显示器|软件|会员|充值|云盘|苹果|华为|小米|\b(?:software|digital|adobe|openai|chatgpt|cursor|figma|icloud|app\s*store|cloud\s*storage)\b)""",
            RegexOption.IGNORE_CASE,
        ),
        "居家" to Regex(
            """(?:居家|家居|日用|百货|超市|便利店|全家|罗森|宜家|水电|水费|电费|燃气|煤气|物业|房租|房东|房贷|宽带|话费|联通|移动|电信|顺丰|快递|菜鸟|亲属卡|亲情卡|\b(?:grocery|groceries|super\s*market|supermarket|home|ikea|amazon|amzn|target|walmart|bazaar|daraz|rent|leasing|hostel|water|electric|electricity|gas|internet|airbnb)\b)""",
            RegexOption.IGNORE_CASE,
        ),
    )

    class MerchantCategoryIndex internal constructor(
        private val exactCategories: Map<String, String>,
        private val uniqueEntries: List<Pair<String, String>>,
    ) {
        fun suggest(merchantInput: String): String {
            val normalized = merchantInput.trim().lowercase()
            if (normalized.isEmpty()) return "其他"

            exactCategories[normalized]?.let { return it }

            if (normalized.length >= 2) {
                for ((itemName, category) in uniqueEntries) {
                    if (itemName.contains(normalized) || normalized.contains(itemName)) {
                        return category
                    }
                }
            }

            return suggestByKeyword(merchantInput)
        }
    }

    fun buildIndex(history: List<DemoTransaction>): MerchantCategoryIndex {
        if (history.isEmpty()) return MerchantCategoryIndex(emptyMap(), emptyList())
        val byMerchant = HashMap<String, MutableList<DemoTransaction>>()
        for (item in history) {
            val normalized = item.merchant.trim().lowercase()
            if (normalized.isNotEmpty()) {
                byMerchant.getOrPut(normalized) { ArrayList(2) }.add(item)
            }
        }
        val exact = HashMap<String, String>(byMerchant.size * 2 + 1)
        val entries = ArrayList<Pair<String, String>>(byMerchant.size)
        for ((merchantName, matches) in byMerchant) {
            val dominant = dominantCategory(matches)
            exact[merchantName] = dominant
            entries.add(merchantName to dominant)
        }
        return MerchantCategoryIndex(exact, entries)
    }

    fun suggest(
        merchantInput: String,
        history: List<DemoTransaction> = emptyList(),
    ): String {
        val normalized = merchantInput.trim().lowercase()
        if (normalized.isEmpty()) return "其他"

        if (history.isNotEmpty()) {
            var exactMatches: MutableList<DemoTransaction>? = null
            var partialMatches: MutableList<DemoTransaction>? = null
            val allowPartial = normalized.length >= 2
            for (item in history) {
                val itemName = item.merchant.trim().lowercase()
                if (itemName == normalized) {
                    (exactMatches ?: ArrayList<DemoTransaction>(4).also { exactMatches = it }).add(item)
                } else if (exactMatches == null && allowPartial && itemName.isNotEmpty() &&
                    (itemName.contains(normalized) || normalized.contains(itemName))
                ) {
                    (partialMatches ?: ArrayList<DemoTransaction>(4).also { partialMatches = it }).add(item)
                }
            }
            exactMatches?.let { return dominantCategory(it) }
            partialMatches?.let { return dominantCategory(it) }
        }

        return suggestByKeyword(merchantInput)
    }

    private fun suggestByKeyword(merchantInput: String): String =
        keywordRules.firstOrNull { (_, pattern) -> pattern.containsMatchIn(merchantInput) }?.first
            ?: "其他"

    private fun dominantCategory(matches: List<DemoTransaction>): String {
        val valid = matches.filter { it.category in HengjiCategories.labels }
        val pool = valid.ifEmpty { matches }
        return pool.groupBy { it.category }
            .entries
            .sortedWith(
                compareByDescending<Map.Entry<String, List<DemoTransaction>>> { it.value.size }
                    .thenByDescending { entry -> entry.value.maxOf { it.bookedOn } },
            )
            .first()
            .key
    }
}
