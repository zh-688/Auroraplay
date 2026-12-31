package com.github.tvbox.osc.mobile.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryPreloadTest {
    private fun favorite(id: String) = FavoriteItem(
        apiUrl = "api",
        vodId = id,
        sourceKey = "source",
        name = "片$id",
        pic = "",
        updateTime = 1L,
        sourceName = null,
    )

    @Test fun emptyPreloadSettlesBothPagesSoFirstEntryDoesNotFlashTools() {
        val result = LibraryUiState().applyLibraryPreload(
            apiUrl = "api",
            favorites = emptyList(),
            history = emptyList(),
            totalWatchedMs = 0L,
            watchedByVod = emptyMap(),
            favoritesLoadStarted = false,
            historyLoadStarted = false,
        )

        assertEquals("api", result.favoritesApi)
        assertEquals("api", result.historyApi)
        assertFalse(result.favoritesLoading)
        assertFalse(result.historyLoading)
        assertTrue(result.favorites.isEmpty())
        assertTrue(result.history.isEmpty())
    }

    @Test fun preloadDoesNotOverwritePagesUserAlreadyEntered() {
        val current = LibraryUiState(
            favorites = listOf(favorite("current")),
            favoritesLoading = false,
            favoritesApi = "api",
            historyLoading = false,
            historyApi = "api",
            totalWatchedMs = 42L,
        )

        val result = current.applyLibraryPreload(
            apiUrl = "api",
            favorites = listOf(favorite("stale")),
            history = emptyList(),
            totalWatchedMs = 0L,
            watchedByVod = emptyMap(),
            favoritesLoadStarted = true,
            historyLoadStarted = true,
        )

        assertEquals(current, result)
    }

    @Test fun preloadForOldApiDoesNotReplaceCurrentApiState() {
        val current = LibraryUiState(
            favorites = listOf(favorite("current")),
            favoritesLoading = false,
            favoritesApi = "new-api",
            historyLoading = false,
            historyApi = "new-api",
        )

        val result = current.applyLibraryPreload(
            apiUrl = "old-api",
            favorites = emptyList(),
            history = emptyList(),
            totalWatchedMs = 0L,
            watchedByVod = emptyMap(),
            favoritesLoadStarted = false,
            historyLoadStarted = false,
        )

        assertEquals(current, result)
    }

    @Test fun oneSideCanPreloadWhileOtherSideAlreadyEntered() {
        val current = LibraryUiState(
            favorites = listOf(favorite("current")),
            favoritesLoading = false,
            favoritesApi = "api",
        )

        val result = current.applyLibraryPreload(
            apiUrl = "api",
            favorites = emptyList(),
            history = emptyList(),
            totalWatchedMs = 123L,
            watchedByVod = mapOf("source\u0000id" to 123L),
            favoritesLoadStarted = true,
            historyLoadStarted = false,
        )

        assertEquals(listOf(favorite("current")), result.favorites)
        assertFalse(result.historyLoading)
        assertEquals(123L, result.totalWatchedMs)
        assertEquals(mapOf("source\u0000id" to 123L), result.watchedByVod)
    }
}
