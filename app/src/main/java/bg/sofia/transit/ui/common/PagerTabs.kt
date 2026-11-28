package bg.sofia.transit.ui.common

import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityEvent
import androidx.core.view.AccessibilityDelegateCompat
import androidx.core.view.ViewCompat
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
        pager.registerOnPageChangeCallback(object : ViewPager2.OnPageChangeCallback() {
            override fun onPageSelected(position: Int) {
                if (tabs.selectedTabPosition == position) return
                fromPage = true
                tabs.getTabAt(position)?.select()
                fromPage = false
            }
        })
    }
}
