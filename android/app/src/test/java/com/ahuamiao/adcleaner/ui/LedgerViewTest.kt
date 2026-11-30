package com.ahuamiao.adcleaner.ui

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ADR-0046：完成页「这次改了什么」与还原面板逐条还原读的字段怎么从账本记录里取。
 * 纯派生，不需要 Android 运行时。 */
class LedgerViewTest {
    private fun record(): JSONObject {
        val items = JSONArray()
            .put(
                JSONObject().put("kind", "channel").put("pkg", "com.test.browser").put("id", "ch1")
                    .put("name", "热门资讯").put("app", "浏览器").put("before", "开").put("after", "已关")
                    .put("undo", JSONObject().put("method", "chan_on")),
            )
            .put(
                JSONObject().put("kind", "channel").put("pkg", "com.test.browser").put("id", "ch2")
                    .put("name", "").put("app", "").put("before", "开").put("after", "未确认")
                    .put("undo", JSONObject().put("method", "chan_on")),
            )
            .put(
                JSONObject().put("kind", "package").put("pkg", "com.ms.msa")
                    .put("name", "").put("app", "").put("before", "运行").put("after", "已挂起")
                    .put("undo", JSONObject().put("method", "unsuspend")),
            )
        return JSONObject().put("t0", "20261201-093000").put("items", items)
    }

    @Test fun channelsAndPackagesTakeTheirDisplayNames() {
        val view = LedgerView.of(record())!!
        assertEquals("20261201-093000", view.t0)
        assertEquals("浏览器", view.items[0].title)
        assertEquals("热门资讯", view.items[0].sub)
        assertEquals("渠道名缺失时退包名、渠道名缺失时退 id", "com.test.browser", view.items[1].title)
        assertEquals("ch2", view.items[1].sub)
        assertEquals("广告组件标题就是包名，sub 留空", "com.ms.msa", view.items[2].title)
        assertEquals("", view.items[2].sub)
        assertEquals(1, view.unconfirmed)
        assertTrue(view.items[0].confirmed)
        assertFalse(view.items[1].confirmed)
    }

    @Test fun checkedArrayCarriesTheRawEntriesTheUserTicked() {
        val view = LedgerView.of(record())!!
        val arr = view.checkedArray(listOf(true, false, true))
        assertEquals(2, arr.length())
        assertTrue("勾选条目原样进参数，不重组字段", arr.get(0) === view.items[0].raw)
        assertEquals("com.ms.msa", arr.getJSONObject(1).optString("pkg"))
        // 全部按 confirmed 取默认勾选：未确认的那条不在里面
        val defaults = view.checkedArray(view.items.map { it.confirmed })
        assertEquals(2, defaults.length())
        assertEquals("com.ms.msa", defaults.getJSONObject(1).optString("pkg"))
    }

    @Test fun uncheckedPositionsAndMissingEntriesStayOut() {
        val view = LedgerView.of(record())!!
        assertEquals(0, view.checkedArray(listOf(false, false, false)).length())
        assertEquals(0, view.checkedArray(emptyList()).length())
    }

    @Test fun emptyRecordYieldsNull() {
        assertNull(LedgerView.of(null))
        assertNull(LedgerView.of(JSONObject()))
        assertNull("没有条目按「没有记录」处理", LedgerView.of(JSONObject().put("items", JSONArray())))
    }
}
