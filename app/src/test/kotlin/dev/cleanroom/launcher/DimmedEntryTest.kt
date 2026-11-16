package dev.cleanroom.launcher

import dev.cleanroom.launcher.list.AppListBuilder
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue

class DimmedEntryTest {
    @Test fun withDimmedKeepsIdentityAndContent() {
        val e = entry("Slack", work = true)
        assertSame(e, e.withDimmed(false))
        val d = e.withDimmed(true)
        assertTrue(d.dimmed)
        assertEquals(e.key, d.key)
        assertEquals(e.label, d.label)
        assertEquals(e.norm, d.norm)
    }

    @Test fun dimmedEntriesStayInTheList() {
        val list = listOf(entry("Alpha"), entry("Slack", work = true).withDimmed(true))
        val model = AppListBuilder.build(list, false, emptyMap(), 0)
        assertTrue(model.rows.size >= 2)
    }
}
