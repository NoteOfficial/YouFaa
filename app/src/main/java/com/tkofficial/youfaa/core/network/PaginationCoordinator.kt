package com.tkofficial.youfaa.core.network

import com.tkofficial.youfaa.core.model.PaginationState
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Mutex

class PaginationCoordinator {
    private val states = ConcurrentHashMap<String, PaginationState>()
    private val mutexes = ConcurrentHashMap<String, Mutex>()

    fun stateFor(key: String): PaginationState {
        return states[key] ?: PaginationState(key = key)
    }

    fun reset(key: String) {
        states[key] = PaginationState(key = key, isLoadingInitial = true)
    }

    suspend fun <T> runInitial(
        key: String,
        block: suspend () -> Pair<T, String?>?,
    ): T? {
        val mutex = mutexes.getOrPut(key) { Mutex() }
        if (!mutex.tryLock()) return null
        return try {
            states[key] = PaginationState(key = key, currentPage = 1, isLoadingInitial = true)
            val result = block()
            if (result != null) {
                val (data, nextToken) = result
                states[key] = PaginationState(
                    key = key,
                    nextPageToken = nextToken,
                    currentPage = 1,
                    isLoadingInitial = false,
                    isLoadingMore = false,
                    endReached = nextToken.isNullOrBlank(),
                )
                data
            } else {
                states[key] = PaginationState(key = key, isLoadingInitial = false)
                null
            }
        } finally {
            mutex.unlock()
        }
    }

    suspend fun <T> runNextPage(
        key: String,
        block: suspend (nextToken: String, nextPageNumber: Int) -> Pair<T, String?>?,
    ): T? {
        val current = states[key] ?: return null
        val token = current.nextPageToken?.takeIf { it.isNotBlank() } ?: return null
        if (current.endReached || current.isLoadingMore || current.isLoadingInitial) return null

        val mutex = mutexes.getOrPut(key) { Mutex() }
        if (!mutex.tryLock()) return null
        return try {
            val latest = states[key] ?: return null
            val latestToken = latest.nextPageToken?.takeIf { it.isNotBlank() } ?: return null
            if (latest.endReached) return null

            states[key] = latest.copy(isLoadingMore = true)
            val nextPage = latest.currentPage + 1
            val result = block(latestToken, nextPage)
            if (result != null) {
                val (data, newToken) = result
                states[key] = latest.copy(
                    nextPageToken = newToken,
                    currentPage = nextPage,
                    isLoadingMore = false,
                    endReached = newToken.isNullOrBlank(),
                )
                data
            } else {
                states[key] = latest.copy(isLoadingMore = false)
                null
            }
        } finally {
            mutex.unlock()
        }
    }
}
