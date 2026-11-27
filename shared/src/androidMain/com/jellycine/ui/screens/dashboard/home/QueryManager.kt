package com.jellycine.ui.screens.dashboard.home

import androidx.compose.runtime.*
import com.jellycine.data.preferences.NetworkPreferences
import kotlinx.coroutines.*

@Stable
@Immutable
data class QueryState<T>(
    val data: T? = null,
    val isLoading: Boolean = false,
    val isError: Boolean = false,
    val error: String? = null,
    val isStale: Boolean = false,
    val lastFetched: Long = 0L
) {
    val isSuccess: Boolean get() = data != null && !isError
    val isEmpty: Boolean get() = data == null && !isLoading && !isError
}

@Stable
@Immutable
data class QueryConfig(
    val staleTime: Long = 300_000L,
    val retryCount: Int = 1,
    val retryDelay: Long = 250L,
    val enabled: Boolean = true,
    val requestTimeoutMs: Long = NetworkPreferences.DEFAULT_REQUEST_TIMEOUT_MS.toLong()
)

class QueryManager(private val scope: CoroutineScope) {
    private val queries = mutableMapOf<String, QueryState<*>>()
    private val jobs = mutableMapOf<String, Job>()

    @Suppress("UNCHECKED_CAST")
    fun <T> getQuery(key: String): QueryState<T> {
        return queries[key] as? QueryState<T> ?: QueryState()
    }

    fun <T> setQuery(key: String, state: QueryState<T>) {
        queries[key] = state
    }

    fun <T> executeQuery(
        key: String,
        config: QueryConfig = QueryConfig(),
        fetcher: suspend () -> T
    ): QueryState<T> {
        val currentState = getQuery<T>(key)

        if (!config.enabled) {
            return currentState
        }

        val isStale = System.currentTimeMillis() - currentState.lastFetched > config.staleTime
        val hasNonEmptyData = when (val data = currentState.data) {
            is Collection<*> -> data.isNotEmpty()
            is Map<*, *> -> data.isNotEmpty()
            else -> data != null
        }
        if (hasNonEmptyData && !isStale) {
            return currentState
        }

        val isAlreadyFetching = jobs[key]?.isActive == true
        if (isAlreadyFetching) {
            return currentState
        }

        val newState = currentState.copy(isLoading = true, isError = false, error = null)
        setQuery(key, newState)

        jobs[key] = scope.launch {
            var lastException: Exception? = null
            var retryCount = 0

            while (retryCount <= config.retryCount) {
                try {
                    val result = withTimeout(config.requestTimeoutMs) {
                        withContext(Dispatchers.IO) { fetcher() }
                    }
                    setQuery(key, QueryState(
                        data = result,
                        isLoading = false,
                        isError = false,
                        error = null,
                        lastFetched = System.currentTimeMillis()
                    ))
                    break
                } catch (e: Exception) {
                    lastException = e
                    retryCount++

                    val Retry = when {
                        e.message?.contains("timeout", ignoreCase = true) == true -> true
                        e.message?.contains("connection", ignoreCase = true) == true -> true
                        e.message?.contains("network", ignoreCase = true) == true -> true
                        e.message?.contains("failed to connect", ignoreCase = true) == true -> true
                        e.message?.contains("unable to resolve host", ignoreCase = true) == true -> true
                        e is TimeoutCancellationException -> false
                        retryCount <= config.retryCount -> true
                        else -> false
                    }

                    if (Retry && retryCount <= config.retryCount) {
                        delay(config.retryDelay * retryCount)
                    } else {
                        setQuery(key, QueryState<T>(
                            data = currentState.data,
                            isLoading = false,
                            isError = true,
                            error = lastException.message ?: "Unknown error",
                            lastFetched = currentState.lastFetched
                        ))
                        break
                    }
                }
            }
        }

        return newState
    }

    fun invalidateQuery(key: String) {
        val currentState = queries[key]
        if (currentState != null) {
            queries[key] = currentState.copy(isStale = true, lastFetched = 0L)
        }
    }

    fun cancelQuery(key: String) {
        jobs[key]?.cancel()
        jobs.remove(key)
    }

    fun refreshStaleQueries() {
        val currentTime = System.currentTimeMillis()
        queries.forEach { (key, state) ->
            val isStale = currentTime - state.lastFetched > 300_000L
            if (isStale && !state.isLoading) {
                invalidateQuery(key)
            }
        }
    }

    fun cleanup() {
        jobs.values.forEach { it.cancel() }
        jobs.clear()
        queries.clear()
    }
}

@Composable
fun <T> useQuery(
    key: String,
    config: QueryConfig = QueryConfig(),
    fetcher: suspend () -> T
): QueryState<T> {
    val queryManager = LocalQueryManager.current
    var state by remember(key, queryManager) { mutableStateOf(queryManager.getQuery<T>(key)) }
    var hasInitiated by remember(key, queryManager) { mutableStateOf(false) }

    LaunchedEffect(key, config.enabled, queryManager) {
        if (!config.enabled) return@LaunchedEffect

        hasInitiated = true
        state = queryManager.executeQuery(key, config, fetcher)

        while (true) {
            delay(24)

            var currentState = queryManager.getQuery<T>(key)
            if (currentState.isStale && !currentState.isLoading) {
                currentState = queryManager.executeQuery(key, config, fetcher)
            }

            if (currentState != state) {
                state = currentState
            }
        }
    }

    return if (!hasInitiated && state.data == null && !state.isError) {
        state.copy(isLoading = true)
    } else {
        state
    }
}

val LocalQueryManager = compositionLocalOf<QueryManager> {
    error("QueryManager not provided")
}

object DashboardHomeQueryStore {
    private var ownerSessionKey: String? = null
    private var manager: QueryManager? = null

    @Synchronized
    fun get(sessionKey: String?): QueryManager {
        val existing = manager
        if (existing != null) {
            if (sessionKey == null) {
                return existing
            }
            if (ownerSessionKey == sessionKey) {
                return existing
            }
        }
        manager?.cleanup()
        ownerSessionKey = sessionKey
        manager = QueryManager(CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate))
        return manager!!
    }

}
