package com.example.core

import com.example.data.model.TradingSession
import java.util.Calendar
import java.util.TimeZone

data class MarketSessionStatus(
    val name: String,
    val sessionEnum: TradingSession,
    val isOpen: Boolean,
    val isKillzone: Boolean,
    val countdownLabel: String,
    val windowUtc: String
)

object SessionClock {
    fun getSessionStatuses(nowMillis: Long = System.currentTimeMillis()): List<MarketSessionStatus> {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMillis
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        val minute = cal.get(Calendar.MINUTE)
        val second = cal.get(Calendar.SECOND)
        val currentSecOfDay = hour * 3600 + minute * 60 + second

        return listOf(
            buildStatus(
                name = "Asian",
                sessionEnum = TradingSession.ASIAN,
                openHour = 0,
                closeHour = 9,
                killzoneStartHour = 0,
                killzoneEndHour = 3,
                currentSecOfDay = currentSecOfDay,
                windowUtc = "00:00 - 09:00 UTC"
            ),
            buildStatus(
                name = "London",
                sessionEnum = TradingSession.LONDON,
                openHour = 7,
                closeHour = 16,
                killzoneStartHour = 7,
                killzoneEndHour = 10,
                currentSecOfDay = currentSecOfDay,
                windowUtc = "07:00 - 16:00 UTC"
            ),
            buildStatus(
                name = "New York",
                sessionEnum = TradingSession.NEW_YORK,
                openHour = 12,
                closeHour = 21,
                killzoneStartHour = 12,
                killzoneEndHour = 15,
                currentSecOfDay = currentSecOfDay,
                windowUtc = "12:00 - 21:00 UTC"
            )
        )
    }

    fun activeSession(nowMillis: Long = System.currentTimeMillis()): TradingSession {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            timeInMillis = nowMillis
        }
        val hour = cal.get(Calendar.HOUR_OF_DAY)
        return when {
            hour in 12..15 -> TradingSession.OVERLAP
            hour in 7..11 -> TradingSession.LONDON
            hour in 16..20 -> TradingSession.NEW_YORK
            else -> TradingSession.ASIAN
        }
    }

    private fun buildStatus(
        name: String,
        sessionEnum: TradingSession,
        openHour: Int,
        closeHour: Int,
        killzoneStartHour: Int,
        killzoneEndHour: Int,
        currentSecOfDay: Int,
        windowUtc: String
    ): MarketSessionStatus {
        val openSec = openHour * 3600
        val closeSec = closeHour * 3600
        val isOpen = currentSecOfDay in openSec until closeSec
        val isKillzone = currentSecOfDay in (killzoneStartHour * 3600) until (killzoneEndHour * 3600)

        val remainingSec = if (isOpen) {
            closeSec - currentSecOfDay
        } else if (currentSecOfDay < openSec) {
            openSec - currentSecOfDay
        } else {
            (24 * 3600 - currentSecOfDay) + openSec
        }
        val h = remainingSec / 3600
        val m = (remainingSec % 3600) / 60
        val s = remainingSec % 60
        val prefix = if (isOpen) "Closes" else "Opens"
        val countdown = "$prefix %02d:%02d:%02d".format(h, m, s)

        return MarketSessionStatus(
            name = name,
            sessionEnum = sessionEnum,
            isOpen = isOpen,
            isKillzone = isKillzone,
            countdownLabel = countdown,
            windowUtc = windowUtc
        )
    }
}
