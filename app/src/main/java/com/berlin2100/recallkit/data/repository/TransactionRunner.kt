package com.berlin2100.recallkit.data.repository

import androidx.room.withTransaction
import com.berlin2100.recallkit.core.database.RecallKitDatabase

/**
 * Executes a block atomically. Production uses Room's transaction support;
 * tests can provide a direct or fault-injecting implementation.
 */
interface TransactionRunner {
    suspend fun <T> run(block: suspend () -> T): T
}

/**
 * [TransactionRunner] backed by a real [RecallKitDatabase] transaction.
 */
class RoomTransactionRunner(
    private val database: RecallKitDatabase,
) : TransactionRunner {
    override suspend fun <T> run(block: suspend () -> T): T =
        database.withTransaction { block() }
}
