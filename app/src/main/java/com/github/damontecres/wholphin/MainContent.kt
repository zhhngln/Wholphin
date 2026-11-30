package com.github.damontecres.wholphin

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import com.github.damontecres.wholphin.preferences.AppPreferences
import com.github.damontecres.wholphin.preferences.UserPreferences
import com.github.damontecres.wholphin.services.BackdropService
import com.github.damontecres.wholphin.services.NavigationManager
import com.github.damontecres.wholphin.services.ScreensaverService
import com.github.damontecres.wholphin.services.SetupDestination
import com.github.damontecres.wholphin.ui.components.AppScreensaver
import com.github.damontecres.wholphin.ui.nav.ApplicationContent
import com.github.damontecres.wholphin.ui.setup.SwitchServerContent
import com.github.damontecres.wholphin.ui.setup.SwitchUserContent
import com.github.damontecres.wholphin.ui.util.InterfaceCustomization
import com.github.damontecres.wholphin.ui.util.LocalInterfaceCustomization

@Composable
fun MainContent(
    backStack: MutableList<SetupDestination>,
    navigationManager: NavigationManager,
    userPreferences: UserPreferences,
    backdropService: BackdropService,
    screensaverService: ScreensaverService,
    modifier: Modifier = Modifier,
) {
    val preferences by rememberUpdatedState(userPreferences)
    Surface(
        modifier =
            modifier
                .background(MaterialTheme.colorScheme.background),
        shape = RectangleShape,
    ) {
//                            val backStack = rememberNavBackStack(SetupDestination.Loading)
//                            setupNavigationManager.backStack = backStack
        val interfaceCustomization =
            remember(userPreferences.appPreferences) { InterfaceCustomization(userPreferences.appPreferences) }
        CompositionLocalProvider(LocalInterfaceCustomization provides interfaceCustomization) {
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeLastOrNull() },
                entryDecorators =
                    listOf(
                        rememberSaveableStateHolderNavEntryDecorator(),
                        rememberViewModelStoreNavEntryDecorator(),
                    ),
                entryProvider = { key ->
                    key as SetupDestination
                    NavEntry(key) {
                        when (key) {
                            SetupDestination.Loading -> {
                                Box(
                                    modifier = Modifier.size(200.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.border,
                                        modifier = Modifier.align(Alignment.Center),
                                    )
                                }
                            }

                            SetupDestination.ServerList -> {
                                SwitchServerContent(Modifier.fillMaxSize())
                            }

                            is SetupDestination.UserList -> {
                                SwitchUserContent(
                                    server = key.server,
                                    Modifier.fillMaxSize(),
                                )
                            }

                            is SetupDestination.AppContent -> {
                                LaunchedEffect(Unit) {
                                    backdropService.clearBackdrop()
                                }
                                val current = key.current
                                var showContent by remember {
                                    mutableStateOf(true)
                                }
                                LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                                    if (!userPreferences.appPreferences.signInAutomatically) {
                                        showContent = false
                                    }
                                }

                                if (showContent) {
                                    ApplicationContent(
                                        user = current.user,
                                        server = current.server,
                                        navigationManager = navigationManager,
                                        preferences = preferences,
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    Box(
                                        modifier = Modifier.size(200.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        CircularProgressIndicator(
                                            color = MaterialTheme.colorScheme.border,
                                            modifier = Modifier.align(Alignment.Center),
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
            )
            ScreensaverDialog(screensaverService, userPreferences.appPreferences)
        }
    }
}

@Composable
internal fun ScreensaverDialog(
    screensaverService: ScreensaverService,
    preferences: AppPreferences,
) {
    val state by screensaverService.state.collectAsState()
    val screensaver = remember { MutableTransitionState(false) }
    val dim = remember { MutableTransitionState(false) }
    screensaver.targetState = state.show
    dim.targetState = state.showDim || (state.dimEnabled && state.show)

    // Keep the window until both exit animations finish.
    if (!state.show && !state.showDim && screensaver.isIdle && dim.isIdle) return

    val dismiss = {
        screensaverService.stop(false)
        screensaverService.pulse()
    }
    Dialog(
        onDismissRequest = dismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0f) }
        val focusRequester = remember { FocusRequester() }
        Box(
            modifier =
                Modifier
                    .fillMaxSize()
                    .onPreviewKeyEvent {
                        // Consume the entire press, including repeats, before returning focus.
                        if (it.type == KeyEventType.KeyUp) dismiss()
                        true
                    }.focusRequester(focusRequester)
                    .focusable()
                    .pointerInput(dismiss) {
                        detectTapGestures { dismiss() }
                    },
        ) {
            AnimatedVisibility(
                visibleState = screensaver,
                enter = ScreensaverService.enterAnimation,
                exit = ScreensaverService.exitAnimation,
                modifier = Modifier.fillMaxSize(),
            ) {
                AppScreensaver(preferences, Modifier.fillMaxSize())
            }
            AnimatedVisibility(
                visibleState = dim,
                enter = ScreensaverService.enterAnimation,
                exit = ScreensaverService.exitAnimation,
                modifier = Modifier.fillMaxSize(),
            ) {
                val alpha = preferences.interfacePreferences.screensaverPreference.dimPercent / 100f
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = alpha)),
                )
            }
        }
        LaunchedEffect(focusRequester) { focusRequester.requestFocus() }
    }
}
