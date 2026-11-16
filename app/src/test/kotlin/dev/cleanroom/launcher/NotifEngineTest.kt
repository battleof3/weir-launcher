package dev.cleanroom.launcher

import dev.cleanroom.launcher.data.GroupPreview
import dev.cleanroom.launcher.notif.AppId
import dev.cleanroom.launcher.notif.Coalescer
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
        hidden: Boolean = false, noClear: Boolean = false, progress: Boolean = false, call: Boolean = false,
        autoGrouped: Boolean = false,
    ) = NotifData(
        key, a, groupKey = group, summaryFlag = summary, autoSummary = auto, importance = importance, ongoing = ongoing,
        conversation = conversation, title = title, text = text, sortKey = sort, postTime = time, canShowBadge = badge,
        media = media, hiddenBySystem = hidden, noClear = noClear, progress = progress, call = call, autoGrouped = autoGrouped,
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
        // B06.3: ongoing is never shown; minimum importance and badges off are listed but never the preview (T28)
        val e = engine(n("o", ongoing = true), n("min", importance = 1), n("nb", badge = false))
        assertNull(e.pv()); assertEquals(setOf("min", "nb"), e.pl().toSet())
        e.post(n("ok"))
        assertEquals("ok", e.pv()); assertEquals(setOf("min", "nb", "ok"), e.pl().toSet())
    }
    @Test fun onlyOngoingGivesNoPreviewAndNoPanel() {
        val e = engine(n("o", ongoing = true), n("fg", ongoing = false).copy(foregroundService = true))
        assertNull(e.pv()); assertTrue(e.pl().isEmpty()); assertNull(e.previewInfo(app))
    }
    @Test fun updateToOngoingRemovesEverywhere() { // T30
        val e = engine(n("a"))
        assertEquals("a", e.pv())
        e.post(n("a", ongoing = true))
        assertNull(e.pv()); assertTrue(e.pl().isEmpty())
    }
    @Test fun callAndProgressHiddenByDefault() { // T38
        val e = engine(n("c", call = true), n("p", progress = true), n("pg", progress = true, ongoing = true))
        assertNull(e.pv()); assertTrue(e.pl().isEmpty())
    }
    @Test fun callAndProgressShownWithSetting() { // T39, T40
        val e = engine(n("c", call = true, ongoing = true), n("p", progress = true, ongoing = true))
        e.showCallProgress = true
        assertEquals(setOf("c", "p"), e.pl().toSet())
        assertNotNull(e.pv()) // treated like ordinary ones
        assertFalse(e.previewInfo(app)!!.dismissable) // ongoing: springs back
        assertTrue(e.planDismiss(listOf("c")).cancel.isEmpty())
        e.post(n("m", media = true, call = true))
        assertFalse("m" in e.pl()) // media stays out
        e.showCallProgress = false
        assertTrue(e.pl().isEmpty())
    }
    @Test fun callWithSettingStillHonoursBadgeAndHiddenRules() {
        val e = engine(n("c", call = true, badge = false), n("h", progress = true, hidden = true))
        e.showCallProgress = true
        assertNull(e.pv()); assertEquals(listOf("c"), e.pl())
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
        assertNull(e.pv()); assertEquals(0, e.pl().size)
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
        assertEquals(listOf("c1", "c2", "c3"), e.pl()) // the panel never lists the summary while children exist
    }
    @Test fun groupPreviewSettingChoosesText() { // T31
        val e = group3()
        assertEquals("sum", e.pv()) // default: the summary
        e.groupPreview = GroupPreview.NEWEST; assertEquals("c3", e.pv())
        e.groupPreview = GroupPreview.OLDEST; assertEquals("c1", e.pv())
    }
    @Test fun newestAndOldestCountOnlyChildrenThatMayTakeThePreview() {
        val e = engine(n("sum", group = "g", summary = true), n("c1", group = "g", importance = 1), n("c2", group = "g"),
            n("c3", group = "g"), n("c4", group = "g", badge = false))
        e.groupPreview = GroupPreview.NEWEST; assertEquals("c3", e.pv())
        e.groupPreview = GroupPreview.OLDEST; assertEquals("c2", e.pv())
    }
    @Test fun appDefinedGroupSwipeClearsWholeGroupWhateverTextShown() { // T32
        val e = group3()
        for (g in GroupPreview.entries) {
            e.groupPreview = g
            val info = e.previewInfo(app)!!
            val p = e.planDismiss(info.dismissKeys)
            assertEquals(setOf("sum", "c1", "c2", "c3"), p.cancel.toSet())
            assertEquals(setOf("sum", "c1", "c2", "c3"), p.drop)
        }
    }
    @Test fun summaryWithoutUsableTextFallsBackToNewestChild() {
        val e = engine(n("sum", group = "g", summary = true, title = null, text = null), n("c1", group = "g"), n("c2", group = "g"))
        assertEquals("c2", e.pv())
    }
    @Test fun automaticGroupSettings() { // T33
        val s = n("auto", auto = true, group = "ranker", summary = true, title = null, text = null)
        val e = engine(s, *(1..5).map { n("a$it", group = "ranker", autoGrouped = true) }.toTypedArray())
        assertEquals("a5", e.pv()) // "summary": a real notification, never empty
        e.groupPreview = GroupPreview.NEWEST; assertEquals("a5", e.pv())
        e.groupPreview = GroupPreview.OLDEST; assertEquals("a1", e.pv())
        // swiping an automatic group's preview dismisses only that notification
        assertEquals(listOf("a1"), e.previewInfo(app)!!.dismissKeys)
        assertEquals(listOf("a1"), e.planDismiss(e.previewInfo(app)!!.dismissKeys).cancel)
    }
    @Test fun sortKeysOrderChildren() {
        val e = engine(n("c1", group = "g", sort = "b"), n("c2", group = "g", sort = "a"), n("c3", group = "g"))
        assertEquals(listOf("c2", "c1", "c3"), e.pl())
    }
    @Test fun ungroupedPreviewDismissesItself() {
        assertEquals(listOf("a"), engine(n("a")).previewInfo(app)!!.dismissKeys)
    }
    @Test fun singleNewChildShownItself() {
        val e = group3(); e.groupPreview = GroupPreview.NEWEST; e.markSeen(app); e.post(n("c4", group = "g"))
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
        assertEquals(setOf("sum", "c1", "c2", "c3"), p.cancel.toSet())
        assertEquals(setOf("sum", "c1", "c2", "c3"), p.drop)
    }
    @Test fun ongoingChildKeepsSummary() {
        val e = engine(n("s", group = "g", summary = true), n("c1", group = "g"), n("c2", group = "g", ongoing = true))
        assertEquals(listOf("c1"), e.planDismiss(listOf("c1")).cancel)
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
    @Test fun coalescerDebouncesWithCeiling() {
        val c = Coalescer(250, 700)
        assertEquals(250, c.onChange(0)); assertEquals(250, c.onChange(100)); assertEquals(200, c.onChange(500))
        assertEquals(100, c.onChange(600)) // ceiling: never later than 700 ms after the first change
        assertEquals(0, c.onChange(900))
        c.published()
        assertEquals(250, c.onChange(2000)) // a new burst
    }
    @Test fun burstOfTwentyEndsOnTheLastNotification() {
        val e = NotifEngine()
        for (i in 1..20) e.post(n("b$i", title = "Burst $i"))
        assertEquals("b20", e.pv())
        assertEquals(20, e.pl().size)
    }
    @Test fun toStringHidesContent() {
        assertFalse(n("k", title = "Secret title", text = "Secret text").toString().contains("Secret"))
    }
}
