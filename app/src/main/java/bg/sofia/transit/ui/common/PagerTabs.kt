package bg.sofia.transit.ui.common

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.os.Bundle
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
import androidx.core.view.accessibility.AccessibilityNodeInfoCompat
import androidx.recyclerview.widget.RecyclerView
import androidx.recyclerview.widget.RecyclerViewAccessibilityDelegate
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout

/**
 * Tabs over the pages of a ViewPager2 — a stop's window, Спирки — in place
 * of Material's TabLayoutMediator (the owner, 29 Nov 2026: with TalkBack's
 * two-finger swipe, a tab was said twice, the first time cut short). The
 * mediator marked the tab reached as the page was still being dragged, past
 * its half — a view selected tells TalkBack — and again at each crossing
 * of the half, dragged back. Here
 * the tab is marked once, when the page is decided (onPageSelected: the
 * gesture ended); a tab chosen shows its page at once, without the pages
 * sliding.
 *
 * And a tab marked tells TalkBack twice: its text, a child of it, is
 * marked with it and sends its own "selected" before the tab's — TalkBack
 * began the one and broke it off for the other (review of 29 Nov 2026).
 * The child's is dropped (quiet): the tab's alone is said.
 *
 * And the pages, swiped, clicked twice, almost at once (the owner, 4 Dec
 * 2026, in both windows): TalkBack's sound for "scrolled", once for each
 * of the pager's own scroll events — sent while the page follows the
 * fingers and again as it slides on to its place. One a turn of the page
 * is passed on (OneScrollPerTurn): the first; a tab chosen still clicks once.
 */
object PagerTabs {

    /** [tab]'s children's "selected" not passed on to TalkBack: the tab's own only. */
    private fun quiet(tab: ViewGroup) {
        ViewCompat.setAccessibilityDelegate(tab, object : AccessibilityDelegateCompat() {
            override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent): Boolean =
                if (event.eventType == AccessibilityEvent.TYPE_VIEW_SELECTED && child !== host) false
                else super.onRequestSendAccessibilityEvent(host, child, event)
        })
    }

    /**
     * The pager's own list ([rv]) tells TalkBack of its scrolling at most
     * once a turn of the page: [left] set to 1 as the turn starts, the rest
     * of its scroll events dropped. Its own events only (the pages' lists
     * scroll as before: theirs pass through [rv] as a parent, not here); all
     * else — the pages for TalkBack, their actions — its old delegate's.
     */
    private class OneScrollPerTurn(rv: RecyclerView, val old: RecyclerViewAccessibilityDelegate) :
        RecyclerViewAccessibilityDelegate(rv) {
        var left = 0
        // Asked by the constructor too, before [old] is set: then its own.
        @Suppress("UNNECESSARY_SAFE_CALL", "USELESS_ELVIS")
        override fun getItemDelegate(): AccessibilityDelegateCompat =
            (old as RecyclerViewAccessibilityDelegate?)?.itemDelegate ?: super.getItemDelegate()
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) =
            old.onInitializeAccessibilityNodeInfo(host, info)
        override fun onInitializeAccessibilityEvent(host: View, event: AccessibilityEvent) =
            old.onInitializeAccessibilityEvent(host, event)
        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean =
            old.performAccessibilityAction(host, action, args)
        override fun sendAccessibilityEventUnchecked(host: View, event: AccessibilityEvent) {
            if (event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) {
                if (left == 0) return
                left--
            }
            old.sendAccessibilityEventUnchecked(host, event)
        }
    }

    fun attach(tabs: TabLayout, pager: ViewPager2, titles: List<String>) {
        tabs.removeAllTabs()
        titles.forEach { title ->
            val tab = tabs.newTab().setText(title)
            tabs.addTab(tab, false)
            quiet(tab.view)
        }
        tabs.getTabAt(pager.currentItem)?.select()
        // The tab marked from the page: not sent back to the pager.
        var fromPage = false
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                if (!fromPage && pager.currentItem != tab.position) pager.setCurrentItem(tab.position, false)
            }
            override fun onTabUnselected(tab: TabLayout.Tab) {}
            override fun onTabReselected(tab: TabLayout.Tab) {}
        })
        // One click a turn of the page: a turn starts with the fingers on
        // the page (dragging) or, a tab chosen, with the page sent (settling
        // from rest — ViewPager2 says so even for a page shown at once).
        val rv = pager.getChildAt(0) as? RecyclerView
        // Attached again to the same pager: the first one's replaced, not wrapped.
        val old = rv?.compatAccessibilityDelegate?.let { (it as? OneScrollPerTurn)?.old ?: it }
        val oneScroll = if (rv != null && old != null) OneScrollPerTurn(rv, old).also { rv.setAccessibilityDelegateCompat(it) } else null
        var lastState = ViewPager2.SCROLL_STATE_IDLE
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrollStateChanged(state: Int) {
                if (state == ViewPager2.SCROLL_STATE_DRAGGING ||
                    (state == ViewPager2.SCROLL_STATE_SETTLING && lastState == ViewPager2.SCROLL_STATE_IDLE)) oneScroll?.left = 1
                lastState = state
            }
            override fun onPageSelected(position: Int) {
                if (tabs.selectedTabPosition == position) return
                fromPage = true
                tabs.getTabAt(position)?.select()
                fromPage = false
            }
        })
    }
}
