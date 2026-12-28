package dev.aether.feature.widgets

import dev.aether.feature.widgets.provider.WidgetUpdateScheduler
import dev.aether.feature.widgets.provider.WidgetUpdateScheduler.EventBurstCoalescer
import dev.aether.feature.widgets.provider.WidgetUpdateScheduler.RefreshKind
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

class EventBurstCoalescerTest {

    @Test
    fun coalesceWindowConstant_staysWithinTargetRange() {
        val window = WidgetUpdateScheduler.EVENT_COALESCE_WINDOW_MS
        assertTrue("Expected coalesce window in 250..350ms, got $window", window in 250L..350L)
    }

    @Test
    fun resolveCoalescedRefreshPlan_collapsesAllOverTargetedKinds() {
        val allPlan = WidgetUpdateScheduler.resolveCoalescedRefreshPlan(
            setOf(
                RefreshKind.BATTERY,
                RefreshKind.CONNECTIVITY,
                RefreshKind.MEDIA,
                RefreshKind.CALENDAR,
                RefreshKind.NOTIFICATIONS,
                RefreshKind.ALL
            )
        )
        assertTrue(allPlan.runAll)
        assertFalse(allPlan.runBattery)
        assertFalse(allPlan.runConnectivity)
        assertFalse(allPlan.runMedia)
        assertFalse(allPlan.runCalendar)
        assertFalse(allPlan.runNotifications)

        val comboPlan = WidgetUpdateScheduler.resolveCoalescedRefreshPlan(
            setOf(RefreshKind.CONNECTIVITY, RefreshKind.MEDIA)
        )
        assertFalse(comboPlan.runAll)
        assertTrue(comboPlan.runConnectivity)
        assertTrue(comboPlan.runMedia)

        val connOnly = WidgetUpdateScheduler.resolveCoalescedRefreshPlan(
            setOf(RefreshKind.CONNECTIVITY)
        )
        assertFalse(connOnly.runAll)
        assertTrue(connOnly.runConnectivity)
        assertFalse(connOnly.runMedia)
    }

    @Test
    fun submit_collapsesSimultaneousBurstIntoSingleFlush() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val flushes = Collections.synchronizedList(mutableListOf<Set<RefreshKind>>())
        val coalescer = EventBurstCoalescer<RefreshKind>(
            scope = this,
            windowMs = 300L,
            delayFn = { gate.await() },
            onFlush = { flushes.add(it) }
        )

        coalescer.submit(RefreshKind.CONNECTIVITY)
        coalescer.submit(RefreshKind.CONNECTIVITY)
        coalescer.submit(RefreshKind.MEDIA)
        coalescer.submit(RefreshKind.CONNECTIVITY)
        yield()
        assertTrue("Burst must wait for window before flushing", flushes.isEmpty())

        gate.complete(Unit)
        yield()

        assertEquals(1, flushes.size)
        assertEquals(setOf(RefreshKind.CONNECTIVITY, RefreshKind.MEDIA), flushes.single())
    }

    @Test
    fun submit_opensNewWindowAfterPreviousFlush() = runBlocking {
        val gates = listOf(CompletableDeferred<Unit>(), CompletableDeferred<Unit>())
        var windowIdx = 0
        val observedDelays = Collections.synchronizedList(mutableListOf<Long>())
        val flushes = Collections.synchronizedList(mutableListOf<Set<RefreshKind>>())
        val coalescer = EventBurstCoalescer<RefreshKind>(
            scope = this,
            windowMs = 300L,
            delayFn = { ms ->
                observedDelays.add(ms)
                gates[windowIdx++].await()
            },
            onFlush = { flushes.add(it) }
        )

        coalescer.submit(RefreshKind.CONNECTIVITY)
        coalescer.submit(RefreshKind.CONNECTIVITY)
        gates[0].complete(Unit)
        kotlinx.coroutines.yield()

        coalescer.submit(RefreshKind.MEDIA)
        coalescer.submit(RefreshKind.ALL)
        gates[1].complete(Unit)
        kotlinx.coroutines.yield()

        assertEquals(listOf(300L, 300L), observedDelays)
        assertEquals(2, flushes.size)
        assertEquals(setOf(RefreshKind.CONNECTIVITY), flushes[0])
        assertEquals(setOf(RefreshKind.MEDIA, RefreshKind.ALL), flushes[1])
    }

    @Test
    fun submit_withRealShortWindow_flushesOncePerBurst() = runBlocking {
        val flushes = Collections.synchronizedList(mutableListOf<Set<RefreshKind>>())
        val startMs = System.nanoTime() / 1_000_000L
        val done = CompletableDeferred<Long>()
        val coalescer = EventBurstCoalescer<RefreshKind>(
            scope = this,
            windowMs = 60L,
            onFlush = {
                flushes.add(it)
                done.complete(System.nanoTime() / 1_000_000L - startMs)
            }
        )

        coalescer.submit(RefreshKind.CONNECTIVITY)
        coalescer.submit(RefreshKind.MEDIA)
        coalescer.submit(RefreshKind.CONNECTIVITY)
        val elapsedMs = done.await()

        assertEquals(1, flushes.size)
        assertEquals(setOf(RefreshKind.CONNECTIVITY, RefreshKind.MEDIA), flushes.single())
        assertTrue("Expected flush >= 30ms after window open, got ${elapsedMs}ms", elapsedMs >= 30L)
    }

    @Test
    fun submit_cancellingScopeClearsPendingWithoutFlushing() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val childJob = Job(coroutineContext[Job])
        val childScope = CoroutineScope(coroutineContext + childJob)
        val flushes = Collections.synchronizedList(mutableListOf<Set<RefreshKind>>())
        val coalescer = EventBurstCoalescer<RefreshKind>(
            scope = childScope,
            windowMs = 300L,
            delayFn = { gate.await() },
            onFlush = { flushes.add(it) }
        )

        coalescer.submit(RefreshKind.CONNECTIVITY)
        yield()
        childScope.cancel()
        gate.complete(Unit)
        childJob.join()

        assertTrue("Cancelled burst must not flush", flushes.isEmpty())
    }
}
