package dev.cleanroom.launcher

import dev.cleanroom.launcher.notif.AppId
import dev.cleanroom.launcher.notif.NotifData
import dev.cleanroom.launcher.notif.NotifEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NotifEngineTest {
    private val app = AppId("test.app", 0)
    private val work = AppId("test.app", 10)
    private var clock = 1000L

    private fun n(
        key: String, title: String? = "T$key", text: String? = "x$key", group: String? = null, summary: Boolean = false,
        auto: Boolean = false, importance: Int = 3, ongoing: Boolean = false, conversation: Boolean = false,
        a: AppId = app, sort: String? = null, time: Long = ++clock, badge: Boolean = true, media: Boolean = false,
        hidden: Boolean = false, noClear: Boolean = false, progress: Boolean = false,
    ) = NotifData(
        key, a, groupKey = group, summaryFlag = summary, autoSummary = auto, importance = importance, ongoing = ongoing,
        conversation = conversation, title = title, text = text, sortKey = sort, postTime = time, canShowBadge = badge,
        media = media, hiddenBySystem = hidden, noClear = noClear, progress = progress,
    )

    private fun engine(vararg ns: NotifData) = NotifEngine().also { e -> ns.forEach { e.post(it) } }
    private fun NotifEngine.pv(a: AppId = app) = preview(a)?.key
    private fun NotifEngine.pl(a: AppId = app) = panel(a).map { it.n.key }

    // ---- §2
    @Test fun appsAndProfilesAreSeparate() {
        val e = engine(n("a", a = app), n("b", a = work))
        assertEquals("a", e.pv(app)); assertEquals("b", e.pv(work))
        assertEquals(listOf("a"), e.pl(app))
    }

    // ---- §3
    @Test fun excludedNeverShown() {
        val e = engine(n("m", media = true), n("h", hidden = true), n("s", auto = true, group = "g", summary = true))
        assertNull(e.pv()); assertTrue(e.pl().isEmpty())
    }
    @Test fun backgroundInPanelNotPreview() {
        val e = engine(n("o", ongoing = true), n("min", importance = 1), n("nb", badge = false), n("p", progress = true))
        assertNull(e.pv()); assertEquals(4, e.pl().size)
        e.post(n("ok"))
        assertEquals("ok", e.pv()); assertEquals(5, e.pl().size)
    }
    @Test fun emptyContentNeverShown() {
        val e = engine(n("e", title = null, text = ""))
        assertNull(e.pv()); assertTrue(e.pl().isEmpty())
    }

    // ---- §5 order and preview
    @Test fun newerWinsAtSameImportance() {
        val e = engine(n("a"), n("b"))
        assertEquals("b", e.pv()); assertEquals(listOf("b", "a"), e.pl())
    }
    @Test fun importanceBeatsNewer() {
        val e = engine(n("hi", importance = 4), n("new"))
        assertEquals("hi", e.pv()); assertEquals(listOf("hi", "new"), e.pl())
    }
    @Test fun conversationBeatsNewerAndLouder() {
        val e = engine(n("c", conversation = true, importance = 3), n("loud", importance = 4), n("new"))
        assertEquals("c", e.pv()); assertEquals("c", e.pl()[0])
    }
    @Test fun tieBreakStable() {
        val e = engine(n("b", time = 5), n("a", time = 5))
        assertEquals(listOf("a", "b"), e.pl())
        val e2 = engine(n("a", time = 5), n("b", time = 5))
        assertEquals(e.pl(), e2.pl())
    }
    @Test fun newBeatsSeen() {
        val e = engine(n("hi", importance = 4), n("lo"))
        e.markSeen(app)
        assertEquals("hi", e.pv())
        e.post(n("fresh", importance = 2))
        assertEquals("fresh", e.pv())
        e.markSeen(app)
        assertEquals("hi", e.pv())
    }
    @Test fun updateCountsAsNew() {
        val e = engine(n("hi", importance = 4), n("lo"))
        e.markSeen(app)
        e.post(n("lo", text = "changed"))
        assertEquals("lo", e.pv()); assertEquals(2, e.size)
    }
    @Test fun syncKeepsSeenState() {
        val a = n("hi", importance = 4); val b = n("lo")
        val e = engine(a, b)
        e.markSeen(app)
        e.sync(listOf(a, b))
        assertEquals("hi", e.pv())
        e.sync(listOf(a, b.copy(postTime = b.postTime + 10)))
        assertEquals("lo", e.pv())
    }
    @Test fun rankingChangeReappliesRules() {
        val a = n("a"); val e = engine(a)
        assertEquals("a", e.pv())
        e.sync(listOf(a.copy(hiddenBySystem = true)))
        assertNull(e.pv())
        e.sync(listOf(a))
        assertEquals("a", e.pv())
        e.sync(listOf(a.copy(ongoing = true)))
        assertNull(e.pv()); assertEquals(1, e.pl().size)
    }
    @Test fun removalFallsBack() {
        val e = engine(n("a"), n("b"))
        e.remove("b"); assertEquals("a", e.pv())
        e.remove("a"); assertNull(e.pv())
    }

    // ---- §4 groups
    private fun group3() = engine(
        n("sum", group = "g", summary = true, title = "Group summary", text = "3 new"),
        n("c1", group = "g", sort = "1"), n("c2", group = "g", sort = "2"), n("c3", group = "g", sort = "3"),
    )

    @Test fun summaryHiddenWhileChildrenPresent() {
        val e = group3()
        assertEquals(listOf("c1", "c2", "c3"), e.pl())
        assertNotEquals("sum", e.pv()) // never the summary while children exist (DECISIONS)
        assertEquals("c3", e.pv()) // best child: the newest of the equally ranked children
    }
    @Test fun sortKeysOrderChildren() {
        val e = engine(n("c1", group = "g", sort = "b"), n("c2", group = "g", sort = "a"), n("c3", group = "g"))
        assertEquals(listOf("c2", "c1", "c3"), e.pl())
    }
    @Test fun singleNewChildShownItself() {
        val e = group3(); e.markSeen(app); e.post(n("c4", group = "g"))
        assertEquals("c4", e.pv())
    }
    @Test fun emptySummaryNeverShown() {
        val e = engine(n("s", group = "g", summary = true, title = null, text = null))
        assertNull(e.pv()); assertTrue(e.pl().isEmpty())
    }
    @Test fun summaryAloneIsAnOrdinaryRow() {
        val e = engine(n("s", group = "g", summary = true))
        assertEquals("s", e.pv()); assertEquals(listOf("s"), e.pl())
    }
    @Test fun summaryFlagWithoutGroupIsOrdinary() {
        val x = n("s", summary = true)
        assertFalse(x.isSummary)
    }
    @Test fun groupStaysTogetherInPanel() {
        val e = engine(n("g1", group = "g"), n("x", importance = 4), n("g2", group = "g"), n("y", time = 1))
        // x (high) first, then the group at the position of its best member, then y
        assertEquals(listOf("x", "g2", "g1", "y"), e.pl())
    }
    @Test fun autoGroup() {
        val s = n("auto", auto = true, group = "ranker", summary = true, title = null, text = null)
        val e = engine(s, *(1..5).map { n("a$it", group = "ranker") }.toTypedArray())
        assertEquals(5, e.pl().size); assertTrue("auto" !in e.pl())
        assertEquals("a5", e.pv())
    }
    @Test fun overrideKeyClearedUngroups() {
        val kids = (1..4).map { n("a$it", group = "ranker") }
        val e = engine(*kids.toTypedArray())
        e.sync(kids.map { it.copy(groupKey = null) })
        assertEquals(4, e.pl().size)
    }

    // ---- §8 dismissal
    @Test fun dismissOnlyDismissable() {
        val e = engine(n("o", ongoing = true), n("nc", noClear = true), n("ok"))
        assertTrue(e.planDismiss(listOf("o")).cancel.isEmpty())
        assertTrue(e.planDismiss(listOf("nc")).cancel.isEmpty())
        assertEquals(listOf("ok"), e.planDismiss(listOf("ok")).cancel)
    }
    @Test fun dismissChildLeavesOthers() {
        val e = group3()
        val p = e.planDismiss(listOf("c1"))
        assertEquals(listOf("c1"), p.cancel)
    }
    @Test fun lastChildTakesSummary() {
        val e = group3()
        e.remove(e.planDismiss(listOf("c1")).drop); e.remove(e.planDismiss(listOf("c2")).drop)
        assertEquals(listOf("c3", "sum"), e.planDismiss(listOf("c3")).cancel)
    }
    @Test fun autoSummaryNeverCancelled() {
        val s = n("auto", auto = true, group = "r", summary = true)
        val e = engine(s, n("a1", group = "r"), n("a2", group = "r"))
        assertEquals(listOf("a1"), e.planDismiss(listOf("a1")).cancel)
        e.remove("a1")
        assertEquals(listOf("a2"), e.planDismiss(listOf("a2")).cancel)
        assertTrue(e.planDismiss(listOf("auto")).cancel.isEmpty())
    }
    @Test fun dismissingSummaryDropsGroup() {
        val e = group3()
        val p = e.planDismiss(listOf("sum"))
        assertEquals(listOf("sum"), p.cancel)
        assertEquals(setOf("sum", "c1", "c2", "c3"), p.drop)
    }
    @Test fun ongoingChildKeepsSummary() {
        val e = engine(n("s", group = "g", summary = true), n("c1", group = "g"), n("c2", group = "g", ongoing = true))
        assertEquals(listOf("c1"), e.planDismiss(listOf("c1")).cancel)
    }
    @Test fun clearAllSkipsOngoingAndTakesEmptySummary() {
        val e = engine(n("o", ongoing = true), n("a"), n("b"),
            n("s", group = "g", summary = true), n("c1", group = "g"), n("c2", group = "g"))
        assertTrue(e.canClearAll(app))
        val p = e.planClearAll(app)
        assertEquals(setOf("a", "b", "c1", "c2", "s"), p.cancel.toSet())
        assertFalse("o" in p.cancel)
        e.remove(p.drop)
        assertFalse(e.canClearAll(app)); assertEquals(listOf("o"), e.pl())
    }
    @Test fun clearAllNotOfferedWhenOnlyOngoing() {
        assertFalse(engine(n("o", ongoing = true)).canClearAll(app))
    }
    @Test fun dismissThenPreviewFallsBack() {
        val e = engine(n("a"), n("b"))
        e.remove(e.planDismiss(listOf(e.pv()!!)).drop)
        assertEquals("a", e.pv())
    }
    @Test fun previewDismissableFlag() {
        val e = engine(n("a"))
        assertTrue(e.previewInfo(app)!!.dismissable)
        assertNotNull(e.previewInfo(app)!!.panelCount)
    }
    @Test fun toStringHidesContent() {
        assertFalse(n("k", title = "Secret title", text = "Secret text").toString().contains("Secret"))
    }
}
