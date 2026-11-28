package bg.sofia.transit.ui.common

import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayout

/**
 * Tabs over the pages of a ViewPager2 — a stop's window, Спирки — in place
 * of Material's TabLayoutMediator (the owner, 29 Nov 2026: with TalkBack's
 * two-finger swipe, a tab was said twice, the first time cut short). The
 * mediator marked the tab reached as the page was still being dragged, past
 * its half — a view selected tells TalkBack — and again as it settled. Here
 * the tab is marked once, when the page is decided (onPageSelected: the
 * gesture ended); a tab chosen shows its page at once, without the pages
 * sliding.
 */
object PagerTabs {

    fun attach(tabs: TabLayout, pager: ViewPager2, titles: List<String>) {
        tabs.removeAllTabs()
        titles.forEach { tabs.addTab(tabs.newTab().setText(it), false) }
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
