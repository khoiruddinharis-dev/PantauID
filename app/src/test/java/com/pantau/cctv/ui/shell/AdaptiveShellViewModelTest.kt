package com.pantau.cctv.ui.shell

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import com.pantau.cctv.core.AppLogger
import com.pantau.cctv.core.TestDispatcherProvider
import com.pantau.cctv.domain.grid.GridDensityMode
import com.pantau.cctv.ui.navigation.PantauNavTab
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

private class RecordingLogger : AppLogger {
    val logs = mutableListOf<String>()
    override fun info(tag: String, message: String) {
        logs.add("I/$tag: $message")
    }

    override fun warn(tag: String, message: String, throwable: Throwable?) {
        logs.add("W/$tag: $message")
    }

    override fun error(tag: String, message: String, throwable: Throwable?) {
        logs.add("E/$tag: $message")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AdaptiveShellViewModelTest {

    @Test
    fun resolveGreetingCoversAllIndonesianDayPeriods() {
        assertEquals("Selamat Pagi", AdaptiveShellViewModel.resolveGreeting(6))
        assertEquals("Selamat Siang", AdaptiveShellViewModel.resolveGreeting(12))
        assertEquals("Selamat Sore", AdaptiveShellViewModel.resolveGreeting(16))
        assertEquals("Selamat Malam", AdaptiveShellViewModel.resolveGreeting(21))
        assertEquals("Selamat Malam", AdaptiveShellViewModel.resolveGreeting(2))
    }

    @Test
    fun shellEventsUpdateTabDensityAndShortcutState() = runTest {
        withTestShellViewModel(initialTime = { LocalTime.of(9, 15, 30) }) { viewModel ->
            assertEquals(PantauNavTab.MONITOR, viewModel.uiState.value.selectedTab)
            assertEquals(GridDensityMode.AUTO, viewModel.uiState.value.densityMode)
            assertEquals("Selamat Pagi", viewModel.uiState.value.greetingText)
            assertEquals("09:15:30", viewModel.uiState.value.formattedClock)

            viewModel.onEvent(AdaptiveShellEvent.SelectTab(PantauNavTab.LIST))
            assertEquals(PantauNavTab.LIST, viewModel.uiState.value.selectedTab)

            viewModel.onEvent(AdaptiveShellEvent.SelectDensityMode(GridDensityMode.COMPACT))
            assertEquals(GridDensityMode.COMPACT, viewModel.uiState.value.densityMode)

            viewModel.onEvent(AdaptiveShellEvent.OpenShortcut(QuickShortcutAction.ROUTE_MAP))
            assertEquals(QuickShortcutAction.ROUTE_MAP, viewModel.uiState.value.activeShortcut)

            viewModel.onEvent(AdaptiveShellEvent.DismissShortcut)
            assertNull(viewModel.uiState.value.activeShortcut)
        }
    }

    @Test
    fun clockTickerUpdatesFormattedTimeEverySecond() = runTest {
        var currentTime = LocalTime.of(13, 59, 59)
        withTestShellViewModel(initialTime = { currentTime }) { viewModel ->
            assertEquals("13:59:59", viewModel.uiState.value.formattedClock)

            currentTime = LocalTime.of(14, 0, 0)
            advanceTimeBy(1_000L)
            runCurrent()

            assertEquals("14:00:00", viewModel.uiState.value.formattedClock)
        }
    }

    private inline fun TestScope.withTestShellViewModel(
        noinline initialTime: () -> LocalTime,
        block: (AdaptiveShellViewModel) -> Unit
    ) {
        val testDispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(testDispatcher)
        val store = ViewModelStore()
        try {
            val provider = ViewModelProvider(
                store = store,
                factory = object : ViewModelProvider.Factory {
                    @Suppress("UNCHECKED_CAST")
                    override fun <T : ViewModel> create(modelClass: Class<T>): T {
                        return AdaptiveShellViewModel(
                            dispatcherProvider = TestDispatcherProvider(testDispatcher),
                            logger = RecordingLogger(),
                            timeProvider = initialTime
                        ) as T
                    }
                }
            )
            val viewModel = provider[AdaptiveShellViewModel::class.java]
            block(viewModel)
        } finally {
            store.clear()
            Dispatchers.resetMain()
        }
    }
}
