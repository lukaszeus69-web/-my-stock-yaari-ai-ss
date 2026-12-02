package com.mystockyaari.ai.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "signal_history")
data class SignalEntity(
    @PrimaryKey val id: String,
    val stockName: String,
    val symbol: String,
    val action: String,
    val style: String,
    val entryLow: Double,
    val entryHigh: Double,
    val stopLoss: Double,
    val target1: Double,
    val target2: Double,
    val target3: Double,
    val currentPrice: Double,
    val riskReward: Double,
    val confidence: Int,
    val regime: String,
    val positionQty: Int,
    val reasoning: String,
    val generatedAt: Long,
    val expiresAt: Long,
    val status: String,
    val dataSourceLabel: String
)

@Entity(tableName = "watchlist")
data class WatchlistEntity(
    @PrimaryKey val symbol: String,
    val stockName: String,
    val supportAlert: Double?,
    val resistanceAlert: Double?,
    val addedAt: Long
)

@Entity(tableName = "paper_portfolio")
data class PortfolioPositionEntity(
    @PrimaryKey val id: String,
    val symbol: String,
    val action: String,
    val entryPrice: Double,
    val quantity: Int,
    val stopLoss: Double,
    val target1: Double,
    val currentPrice: Double,
    val openedAt: Long,
    val isOpen: Boolean = true,
    val closedPnl: Double = 0.0
)
