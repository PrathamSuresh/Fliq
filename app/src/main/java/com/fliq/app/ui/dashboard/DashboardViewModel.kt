package com.fliq.app.ui.dashboard

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fliq.app.data.local.FliqDatabase
import com.fliq.app.data.local.currentDate
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** One bar in the weekly chart. */
data class DayStat(
    val date: LocalDate,
    val reels: Int,
    val ads: Int,
    val isToday: Boolean
)

/** Everything the dashboard shows, ready to draw. */
data class DashboardState(
    val todayReels: Int = 0,
    val todayAds: Int = 0,
    val week: List<DayStat> = emptyList(),   // oldest first, today last (always 7 days)
    val weekTotal: Int = 0,
    val dailyAverage: Int = 0
)

/**
 * MVVM: the ViewModel reads from the Room database and turns rows into
 * screen-ready numbers. The screen just observes [state].
 * Updates live while Reels are counted, and rolls over at midnight.
 */
class DashboardViewModel(app: Application) : AndroidViewModel(app) {

    private val dao = FliqDatabase.get(app).reelDao()

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<DashboardState> = currentDate()
        .flatMapLatest { today ->
            val firstDay = today.minusDays(6)
            dao.dailyCountsSince(firstDay.toString()).map { rows ->
                val byDay = rows.associateBy { it.day }

                // Fill in all 7 days, including days with 0 Reels
                val week = (0L..6L).map { offset ->
                    val date = firstDay.plusDays(offset)
                    val row = byDay[date.toString()]
                    DayStat(
                        date = date,
                        reels = row?.reels ?: 0,
                        ads = row?.ads ?: 0,
                        isToday = date == today
                    )
                }

                val todayStat = week.last()
                val total = week.sumOf { it.reels }
                DashboardState(
                    todayReels = todayStat.reels,
                    todayAds = todayStat.ads,
                    week = week,
                    weekTotal = total,
                    dailyAverage = total / 7
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardState())
}
