package com.berlin2100.recallkit.data.repository

import com.berlin2100.recallkit.domain.exception.DataAccessException
import com.berlin2100.recallkit.domain.exception.NotFoundException
import com.berlin2100.recallkit.domain.exception.ValidationException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch

/**
 * Executes a persistence call and translates unexpected storage failures into
 * [DataAccessException]. Cancellation and intentional domain errors are
 * preserved so callers can handle them correctly.
 */
internal suspend fun <T> dbCall(operation: String, block: suspend () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: NotFoundException) {
        throw e
    } catch (e: ValidationException) {
        throw e
    } catch (e: DataAccessException) {
        throw e
    } catch (e: Throwable) {
        throw DataAccessException("Failed to $operation", e)
    }

/**
 * Translates upstream Flow failures (for example a corrupted database) into
 * [DataAccessException] without swallowing coroutine cancellation.
 */
internal fun <T> Flow<T>.mapDatabaseErrors(operation: String): Flow<T> =
    catch { error ->
        if (error is CancellationException) throw error
        if (error is DataAccessException) throw error
        throw DataAccessException("Failed to $operation", error)
    }
