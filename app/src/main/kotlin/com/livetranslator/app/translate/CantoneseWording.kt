package com.livetranslator.app.translate

/**
 * Best-effort Cantonese wording after Mandarin translation.
 * The translator itself is Mandarin. This step rewrites common phrases and
 * particles. It is not a full Cantonese translator.
 */
object CantoneseWording {
    fun apply(mandarin: String): String {
        var text = mandarin.trim()
        if (text.isEmpty()) return text
        for ((from, to) in PHRASES) {
            text = text.replace(from, to)
        }
        return text
    }

    private val PHRASES = listOf(
        "火车站" to "火車站",
        "在哪里" to "喺邊度",
        "在哪儿" to "喺邊度",
        "在哪裡" to "喺邊度",
        "什么" to "咩",
        "什麼" to "咩",
        "怎么" to "點樣",
        "怎麼" to "點樣",
        "为什么" to "點解",
        "為什麼" to "點解",
        "没有" to "冇",
        "沒有" to "冇",
        "不是" to "唔係",
        "不要" to "唔好",
        "不知道" to "唔知",
        "谢谢" to "唔該",
        "謝謝" to "唔該",
        "对不起" to "對唔住",
        "對不起" to "對唔住",
        "请问" to "請問",
        "我们" to "我哋",
        "我們" to "我哋",
        "他们" to "佢哋",
        "他們" to "佢哋",
        "这个" to "呢個",
        "這個" to "呢個",
        "那个" to "嗰個",
        "那個" to "嗰個",
        "这里" to "呢度",
        "這裡" to "呢度",
        "那里" to "嗰度",
        "那裡" to "嗰度",
        "现在" to "而家",
        "現在" to "而家",
        "今天" to "今日",
        "明天" to "聽日",
        "昨天" to "尋日",
        "多少钱" to "幾多錢",
        "多少錢" to "幾多錢",
        "你好吗" to "你好嗎",
        "早上好" to "早晨",
        "晚安" to "早抖",
        "再见" to "再見",
        "的" to "嘅",
        "了" to "咗",
        "在" to "喺",
        "不" to "唔",
        "是" to "係",
        "他" to "佢",
        "她" to "佢",
        "看" to "睇",
        "吃" to "食",
        "喝" to "飲",
    )
}
