package com.focuscoin.app.data

import androidx.room.RoomDatabase
import androidx.room.withTransaction

/** Runs a block of DAO calls atomically. */
interface Transactor {
    suspend fun <R> inTransaction(block: suspend () -> R): R
}

/** [Transactor] backed by a Room database transaction. */
class RoomTransactor(private val db: RoomDatabase) : Transactor {
    override suspend fun <R> inTransaction(block: suspend () -> R): R = db.withTransaction { block() }
}

/**
 * Signals that the in-memory state of the profile, session, blocked-app or blocked-site repository
 * changed. The repositories fire it synchronously after every change, so [ActiveBlockTracker] is
 * already current when the repository call returns.
 */
class StateChanges {
    @Volatile private var listener: () -> Unit = {}

    fun listen(listener: () -> Unit) {
        this.listener = listener
    }

    fun fire() = listener()
}
