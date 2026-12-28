package com.mejdi14.liquidglass

import com.mejdi14.liquidglass.GlassSearchResults.Error
import com.mejdi14.liquidglass.GlassSearchResults.Loading
import com.mejdi14.liquidglass.GlassSearchResults.Ready
import com.mejdi14.liquidglass.GlassSearchSource.Provider
import com.mejdi14.liquidglass.GlassSearchSource.Supplied
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.coroutines.Continuation
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SearchSessionTest {
    private val strings = GlassSearchStrings("Clear", "Loading", "No matches", "Offline")
    private val match = GlassSearchItem("a", "Reef")
    private val ready = Ready(listOf(match, match.copy(key = "b")))
    private val local = Supplied("local", "Sites", "reef", ready)
    private val scope = CoroutineScope(Dispatchers.Unconfined)

    @Test
    fun onlyExactSuppliedQueriesPublishAndLabelsNeverDetermineOrder() {
        assertEquals(Loading, local.forQuery("reef "))
        assertEquals(Loading, local.forQuery("RE"))
        assertEquals(ready, local.forQuery("reef"))
        assertEquals(ready.items, local.rows(ready, strings).map { it.item })
        assertEquals("No matches", local.rows(Ready(emptyList()), strings).single().status)
        assertEquals("Offline", local.rows(Error, strings).single().status)
    }

    @Test
    fun lateFailureDoesNotDisplaceAnotherAnswer() {
        val gate = CompletableDeferred<Unit>()
        val remote = SearchRequest("r", Provider("late", "Places", 0) { gate.await(); error("private") })
        val fast = SearchRequest("r", Provider("fast", "Maps", 0) { listOf(match) })
        scope.launch { remote.load() }
        scope.launch { fast.load() }
        assertEquals(Ready(listOf(match)), fast.results)
        assertEquals(Loading, remote.results)
        gate.complete(Unit)
        assertEquals(Error, remote.results)
        assertEquals(Ready(listOf(match)), fast.results)
    }

    @Test
    fun cancelledGenerationCannotPublishEvenWhenTheProviderIgnoresCancellation() {
        lateinit var suspended: Continuation<List<GlassSearchItem>>
        val first = SearchRequest("r", Provider("id", "Places", 0) { suspendCoroutine { suspended = it } })
        val job = scope.launch { first.load() }
        job.cancel()
        val next = SearchRequest("r", Provider("id", "Places", 0) { emptyList() })
        scope.launch { next.load() }
        suspended.resume(listOf(match))
        assertTrue(job.isCancelled && job.isCompleted)
        assertEquals(Loading, first.results)
        assertEquals(Ready(emptyList()), next.results)
    }

    @Test
    fun cursorSkipsStatusesAndSurvivesLateInsertionBySourceAndItemKey() {
        val other = local.copy(key = "other")
        val cursor = SearchCursor()
        val pending = local.rows(Loading, strings)
        val answers = other.rows(ready, strings)
        assertEquals(-1, cursor.index(pending))
        cursor.move(pending + answers, forward = false)
        val updated = local.rows(ready, strings) + answers
        assertEquals(3, cursor.index(updated))
        cursor.move(updated, forward = true)
        assertEquals(0, cursor.index(updated))
        cursor.reconcile(answers)
        assertNull(cursor.chosen)
        assertEquals(0, cursor.index(answers))
    }

    @Test
    fun validatesIdentitiesAndIntervals() {
        assertFailsWith<IllegalArgumentException> { listOf(local, local.copy(label = "New")).checkSources() }
        assertFailsWith<IllegalArgumentException> { listOf(local.copy(label = " ")).checkSources() }
        assertFailsWith<IllegalArgumentException> { Ready(listOf(match, match.copy(label = "Different"))) }
        assertFailsWith<IllegalArgumentException> { Provider("id", "Places", -1) { emptyList() } }
        assertFailsWith<IllegalArgumentException> { match.copy(key = "") }
        assertFailsWith<IllegalArgumentException> { strings.copy(error = "") }
    }
}
