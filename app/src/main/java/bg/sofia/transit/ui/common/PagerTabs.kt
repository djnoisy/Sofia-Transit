package bg.sofia.transit.ui.common

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import android.os.Build
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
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
 * fingers and again as it slides on to its place, and maybe the page coming
 * in, its list laid out. While a page turns they are dropped; it turned, one
 * is sent, the new page in it (QuietWhileTurning); a tab chosen — the same.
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
     * The pager's list ([rv]) and its pages quiet on scrolling while a page
     * turns: their scroll events dropped (the pager's own sent per frame or
     * every 100 ms; a page coming in, laid out, its list's) — [quiet], set
     * as the turn starts, cleared [SETTLE_MS] after it ends, when the last
     * events posted by the throttle are past; then, the page changed, one
     * scroll event of the pager's, with the new page in it ([click]). The
     * pages' lists scrolled at rest — as before. All else — the pages for
     * TalkBack, their actions — its old delegate's.
     */
    private class QuietWhileTurning(rv: RecyclerView, val old: RecyclerViewAccessibilityDelegate) :
        RecyclerViewAccessibilityDelegate(rv) {
        var quiet = false
        // Asked by the constructor too, before [old] is set: then its own.
        @Suppress("USELESS_CAST", "UNNECESSARY_SAFE_CALL", "USELESS_ELVIS")
        override fun getItemDelegate(): AccessibilityDelegateCompat =
            (old as RecyclerViewAccessibilityDelegate?)?.itemDelegate ?: super.getItemDelegate()
        override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfoCompat) =
            old.onInitializeAccessibilityNodeInfo(host, info)
        override fun onInitializeAccessibilityEvent(host: View, event: AccessibilityEvent) =
            old.onInitializeAccessibilityEvent(host, event)
        override fun performAccessibilityAction(host: View, action: Int, args: Bundle?): Boolean =
            old.performAccessibilityAction(host, action, args)
        override fun sendAccessibilityEventUnchecked(host: View, event: AccessibilityEvent) {
            if (quiet && event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) return
            old.sendAccessibilityEventUnchecked(host, event)
        }
        override fun onRequestSendAccessibilityEvent(host: ViewGroup, child: View, event: AccessibilityEvent): Boolean =
            if (quiet && event.eventType == AccessibilityEvent.TYPE_VIEW_SCROLLED) false
            else old.onRequestSendAccessibilityEvent(host, child, event)
        /**
         * The one click of a page turned: the pager's scroll event, the new
         * page in it (the pager fills it in) and how far it went ([dx], as
         * the real ones; review of 4 Dec 2026).
         */
        fun click(host: View, dx: Int) {
            val am = host.context.getSystemService(AccessibilityManager::class.java)
            if (am?.isEnabled != true) return
            val event = AccessibilityEvent.obtain(AccessibilityEvent.TYPE_VIEW_SCROLLED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) event.scrollDeltaX = dx
            host.sendAccessibilityEventUnchecked(event)
        }
    }

    /** Past the last scroll event the throttle (100 ms) may post after the page stops. */
    private const val SETTLE_MS = 150L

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
        // Quiet while a page turns: a turn starts with the fingers on the
        // page (dragging) or, a tab chosen, with the page sent (settling from
        // rest — ViewPager2 says so even for a page shown at once), and ends
        // at rest; one click then, if the page changed.
        val rv = pager.getChildAt(0) as? RecyclerView
        // Attached again to the same pager: the first one's replaced, not wrapped.
        val old = rv?.compatAccessibilityDelegate?.let { (it as? QuietWhileTurning)?.old ?: it }
        val turning = if (rv != null && old != null) QuietWhileTurning(rv, old).also { rv.setAccessibilityDelegateCompat(it) } else null
        var lastState = ViewPager2.SCROLL_STATE_IDLE
        var changed = false
        var clickedAt = pager.currentItem   // the page of the last click
        val end = Runnable {
            turning?.quiet = false
            if (changed && rv != null && pager.currentItem != clickedAt) {
                turning?.click(rv, (pager.currentItem - clickedAt) * rv.width)
                clickedAt = pager.currentItem
            }
            changed = false
        }
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageScrollStateChanged(state: Int) {
                if (turning != null && rv != null) {
                    if (state == ViewPager2.SCROLL_STATE_DRAGGING ||
                        (state == ViewPager2.SCROLL_STATE_SETTLING && lastState == ViewPager2.SCROLL_STATE_IDLE)) {
                        rv.removeCallbacks(end)
                        if (!turning.quiet) changed = false
                        turning.quiet = true
                    } else if (state == ViewPager2.SCROLL_STATE_IDLE) {
                        rv.removeCallbacks(end)
                        rv.postDelayed(end, SETTLE_MS)
                    }
                }
                lastState = state
            }
            override fun onPageSelected(position: Int) {
                changed = true
                if (tabs.selectedTabPosition == position) return
                fromPage = true
                tabs.getTabAt(position)?.select()
                fromPage = false
            }
        })
    }
}
