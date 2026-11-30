package com.ahuamiao.adcleaner.ui

import org.json.JSONArray
import org.json.JSONObject

/** 账本条目给界面用的形状（ADR-0046）：kind 分营销通知渠道与挂起的广告组件两类；
 * confirmed 是「after 不含未确认」，还原面板按它定默认勾选；raw 原样留给逐条还原的参数
 * ——参数只认账本白名单方法，这里不挑字段重组。 */
internal data class LedgerItem(
    val kind: String,
    val title: String,
    val sub: String,
    val after: String,
    val confirmed: Boolean,
    val raw: JSONObject,
)

/** 完成页「这次改了什么」与还原面板逐条还原共用的派生（ADR-0046）。纯派生，JVM 单测直接验；
 * record 为空或没有条目时给 null，界面按「没有记录」处理。 */
internal data class LedgerView(val t0: String, val items: List<LedgerItem>) {
    val unconfirmed: Int get() = items.count { !it.confirmed }

    /** 勾选集 → restore_items 的参数：与界面上勾的逐位对应，勾了的条目原样放进数组。 */
    fun checkedArray(checked: List<Boolean>): JSONArray {
        val arr = JSONArray()
        items.forEachIndexed { i, item -> if (checked.getOrNull(i) == true) arr.put(item.raw) }
        return arr
    }

    companion object {
        fun of(record: JSONObject?): LedgerView? {
            record ?: return null
            val arr = record.optJSONArray("items") ?: return null
            val items = (0 until arr.length()).mapNotNull { n ->
                val o = arr.optJSONObject(n) ?: return@mapNotNull null
                val after = o.optString("after")
                LedgerItem(
                    kind = o.optString("kind"),
                    title = o.optString("app").ifEmpty { o.optString("pkg") },
                    sub = o.optString("name").ifEmpty { o.optString("id") },
                    after = after,
                    confirmed = !after.contains("未确认"),
                    raw = o,
                )
            }
            if (items.isEmpty()) return null
            return LedgerView(record.optString("t0"), items)
        }
    }
}
