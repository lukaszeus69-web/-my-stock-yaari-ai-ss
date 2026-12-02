package com.mystockyaari.ai.data.local

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SignalDao {
    @Query("SELECT * FROM signal_history ORDER BY generatedAt DESC")
    fun observeAll(): Flow<List<SignalEntity>>

    @Query("SELECT * FROM signal_history ORDER BY generatedAt DESC")
    suspend fun getAllOnce(): List<SignalEntity>

    @Query("SELECT * FROM signal_history WHERE status IN ('ACTIVE', 'ENTRY_REACHED', 'T1_HIT', 'T2_HIT') ORDER BY generatedAt DESC")
    suspend fun getOpenSignals(): List<SignalEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIfNew(entity: SignalEntity)

    @Query("UPDATE signal_history SET status = :status, currentPrice = :currentPrice WHERE id = :id")
    suspend fun updateStatus(id: String, status: String, currentPrice: Double)
}

@Dao
interface WatchlistDao {
    @Query("SELECT * FROM watchlist ORDER BY addedAt DESC")
    fun observeAll(): Flow<List<WatchlistEntity>>

    @Query("SELECT * FROM watchlist")
    suspend fun getAllOnce(): List<WatchlistEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: WatchlistEntity)

    @Query("DELETE FROM watchlist WHERE symbol = :symbol")
    suspend fun delete(symbol: String)
}

@Dao
interface PortfolioDao {
    @Query("SELECT * FROM paper_portfolio ORDER BY openedAt DESC")
    fun observeAll(): Flow<List<PortfolioPositionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: PortfolioPositionEntity)

    @Query("UPDATE paper_portfolio SET isOpen = 0, closedPnl = :pnl, currentPrice = :exitPrice WHERE id = :id")
    suspend fun closePosition(id: String, exitPrice: Double, pnl: Double)
}
