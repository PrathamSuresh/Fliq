package com.fliq.app.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fliq.app.data.local.FliqDatabase
import com.fliq.app.data.local.currentDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** One day: a strip in the weekly chart, and what the spool draws when it's selected. */
data class DayStat(
    val date: LocalDate,
    val adMarks: List<Boolean>,     // one per Reel in the order watched, true = ad
    val isToday: Boolean
) {
    val reels: Int = adMarks.size
    val ads: Int = adMarks.count { it }
}

/** Everything the dashboard shows, ready to draw. */
data class DashboardState(
    val todayReels: Int = 0,
    val todayAds: Int = 0,
    val week: List<DayStat> = emptyList(),   // oldest first, today last (always 7 days)
    val weekTotal: Int = 0,
    val dailyAverage: Int = 0,
    val weeksAvailable: Int = 1              // how far back the chart can be swiped, this week included
)

/**
 * MVVM: the ViewModel reads from the Room database and turns rows into
 * screen-ready numbers. The screen just observes [state] and [week].
 * Updates live while Reels are counted, and rolls over at midnight.
 */
class DashboardViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = FliqDatabase.get(app).reelDao()
    private val weeks = mutableMapOf<Int, StateFlow<List<DayStat>>>()

    val state: StateFlow<DashboardState> =
        combine(week(0), dao.firstDay(), currentDate()) { week, firstDay, today ->
            val total = week.sumOf { it.reels }
            DashboardState(
                todayReels = week.lastOrNull()?.reels ?: 0,
                todayAds = week.lastOrNull()?.ads ?: 0,
                week = week,
                weekTotal = total,
                dailyAverage = total / 7,
                weeksAvailable = weeksSince(firstDay, today)
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())

    /**
     * Seven days ending [back] weeks ago: 0 = the last 7 days, 1 = the 7 days before that.
     * Each week is only read from the database while it is on screen, so a long
     * history doesn't slow the dashboard down. Empty until the first read finishes.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun week(back: Int): StateFlow<List<DayStat>> = weeks.getOrPut(back) {
        currentDate()
            .flatMapLatest { today ->
                val lastDay = today.minusWeeks(back.toLong())
                val firstDay = lastDay.minusDays(6)
                dao.reelsBetween(firstDay.toString(), lastDay.toString()).map { rows ->
                    val byDay = rows.groupBy({ it.day }, { it.isAd })

                    // Fill in all 7 days, including days with 0 Reels
                    (0L..6L).map { offset ->
                        val date = firstDay.plusDays(offset)
                        DayStat(
                            date = date,
                            adMarks = byDay[date.toString()].orEmpty(),
                            isToday = date == today
                        )
                    }
                }
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    }

    private fun weeksSince(firstDay: String?, today: LocalDate): Int {
        if (firstDay == null) return 1
        val days = ChronoUnit.DAYS.between(LocalDate.parse(firstDay), today).coerceAtLeast(0)
        return (days / 7).toInt() + 1
    }
}
