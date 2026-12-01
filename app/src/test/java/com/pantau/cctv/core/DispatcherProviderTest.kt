package com.pantau.cctv.core

import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Deterministic [DispatcherProvider] backed by a single [TestDispatcher] for JVM unit tests.
 */
class TestDispatcherProvider(
    testDispatcher: TestDispatcher
) : DispatcherProvider {
    override val main: CoroutineDispatcher = testDispatcher
    override val io: CoroutineDispatcher = testDispatcher
    override val default: CoroutineDispatcher = testDispatcher
    override val unconfined: CoroutineDispatcher = testDispatcher
}

@OptIn(ExperimentalCoroutinesApi::class)
class DispatcherProviderTest {

    @Test
    fun defaultDispatcherProviderMapsStandardKotlinDispatchers() {
        val provider = DefaultDispatcherProvider()

        assertSame(Dispatchers.Main, provider.main)
        assertSame(Dispatchers.IO, provider.io)
        assertSame(Dispatchers.Default, provider.default)
        assertSame(Dispatchers.Unconfined, provider.unconfined)
    }

    @Test
    fun testDispatcherProviderControlsCoroutineExecutionDeterministically() = runTest {
        val schedulerDispatcher = StandardTestDispatcher(testScheduler)
        val provider = TestDispatcherProvider(schedulerDispatcher)
        val executedSteps = mutableListOf<String>()

        val jobIo = launch(provider.io) {
            executedSteps.add("io")
        }
        val jobDefault = launch(provider.default) {
            executedSteps.add("default")
        }

        // StandardTestDispatcher queues work until scheduler advances.
        assertTrue(executedSteps.isEmpty())
        assertFalse(jobIo.isCompleted)
        assertFalse(jobDefault.isCompleted)

        advanceUntilIdle()

        assertEquals(listOf("io", "default"), executedSteps)
        assertTrue(jobIo.isCompleted)
        assertTrue(jobDefault.isCompleted)
    }
}
