package app.frostlauncher

import android.util.Log
import android.view.ViewConfiguration
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.IntOffset
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.frostlauncher.core.designsystem.rememberLingering
import app.frostlauncher.core.designsystem.rememberReduceMotion
import app.frostlauncher.feature.appswitcher.AppSwitcherCoordinator
import app.frostlauncher.feature.appswitcher.AppSwitcherRoute
import app.frostlauncher.feature.appswitcher.AppSwitcherViewModel
import app.frostlauncher.feature.home.HomeRoute
import app.frostlauncher.feature.home.rememberHomeScreenState
import app.frostlauncher.feature.quicksettings.QuickSettingsCoordinator
import app.frostlauncher.feature.quicksettings.QuickSettingsRoute
import app.frostlauncher.system.MenuKey
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter

/**
 * The launcher's root: the home screen, with Quick Settings floating above it and, after a double
 * press of Home, the recent-apps switcher over everything. The home screen is recorded into a
 * backdrop layer that Quick Settings' glass samples, and while the switcher is open, into a layer
 * its home screen card draws.
 *
 * @param homePresses increments each time Home is pressed while the launcher is showing.
 */
@Composable
fun LauncherApp(
    homePresses: Int,
    quickSettings: QuickSettingsCoordinator,
    appSwitcher: AppSwitcherCoordinator,
) {
    val homeState = rememberHomeScreenState()
    val backdrop = rememberLayerBackdrop()
    val isQuickSettingsOpen by quickSettings.isOpenInLauncher.collectAsStateWithLifecycle()
    val switcherRequest by appSwitcher.request.collectAsStateWithLifecycle()
    val lingeringSwitcher = rememberLingering(switcherRequest)
    val switcherViewModel: AppSwitcherViewModel = viewModel(factory = AppSwitcherViewModel.Factory)
    val switcherState by switcherViewModel.uiState.collectAsStateWithLifecycle()
    val homeLayer = rememberGraphicsLayer()
    // Once the switcher hides the home screen, it isn't drawn at all: the switcher shows a picture
    // of it, and it is recorded again only while a new picture is taken.
    var isHomeCovered by remember { mutableStateOf(false) }
    var isPicturingHome by remember { mutableStateOf(false) }

    suspend fun pictureHome(): ImageBitmap? {
        isPicturingHome = true
        return try {
            // The frame after next has recorded the home screen as it now looks.
            repeat(2) { withFrameNanos {} }
            homeLayer.toImageBitmap()
        } catch (e: CancellationException) {
            throw e
        } catch (
            @Suppress("TooGenericExceptionCaught") e: RuntimeException,
        ) {
            // The graphics driver's refusal: the switcher then draws the home screen itself.
            Log.w("LauncherApp", "No picture of the home screen", e)
            null
        } finally {
            isPicturingHome = false
        }
    }

    // Back from App info or anywhere else: apps force stopped meanwhile leave the switcher.
    LifecycleResumeEffect(switcherViewModel) {
        switcherViewModel.refresh()
        onPauseOrDispose {}
    }
    // When the switcher closes, hand focus back to the tile that had it.
    LaunchedEffect(appSwitcher, homeState) {
        appSwitcher.request
            .drop(1)
            .filter { it == null }
            .collect { homeState.restoreFocus() }
    }

    LifecycleResumeEffect(quickSettings) {
        quickSettings.isLauncherResumed = true
        onPauseOrDispose {
            quickSettings.isLauncherResumed = false
            quickSettings.closeInLauncher()
        }
    }
    // Quick Settings takes the app menu's place: under it, the menu would be left without focus.
    LaunchedEffect(isQuickSettingsOpen) { if (isQuickSettingsOpen) homeState.menu = null }
    // Home closes Quick Settings first; HomeRoute also returns the grid to the top.
    LaunchedEffect(homePresses) { quickSettings.closeInLauncher() }
    // When Quick Settings closes, hand focus back to the tile that had it.
    LaunchedEffect(quickSettings, homeState) {
        quickSettings.isOpenInLauncher
            .drop(1)
            .filter { isOpen -> !isOpen }
            .collect { homeState.restoreFocus() }
    }

    // The remote's Menu button, for remotes whose Home button never reaches Frost (Fire TV): hold
    // it for Quick Settings, press it for the focused app's menu (the app's tile answers that), or
    // to close Quick Settings.
    val menuKey = remember { MenuKey(ViewConfiguration.getLongPressTimeout().toLong()) }

    fun onMenuKey(event: KeyEvent): Boolean {
        if (event.key != Key.Menu) return false
        if (appSwitcher.request.value != null) return true
        val heldMillis = event.nativeKeyEvent.run { eventTime - downTime }
        if (event.type == KeyEventType.KeyDown) {
            val isHold = menuKey.onDown(event.nativeKeyEvent.repeatCount, heldMillis)
            if (isHold) quickSettings.toggleInLauncher()
            return true
        }
        when (menuKey.onUp(heldMillis)) {
            MenuKey.Release.Press -> {
                if (!quickSettings.isOpenInLauncher.value) return false
                quickSettings.closeInLauncher()
            }

            MenuKey.Release.Hold -> quickSettings.toggleInLauncher()

            MenuKey.Release.None -> Unit
        }
        return true
    }

    val reduceMotion = rememberReduceMotion()
    Box(modifier = Modifier.fillMaxSize().onPreviewKeyEvent(::onMenuKey)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithContent {
                    val isCovered = isHomeCovered && !lingeringSwitcher.isLeaving
                    if (lingeringSwitcher.shown == null) {
                        drawContent()
                    } else if (!isCovered || isPicturingHome) {
                        homeLayer.record { this@drawWithContent.drawContent() }
                        if (!isCovered) drawLayer(homeLayer)
                    }
                },
        ) {
            HomeRoute(
                homePresses = homePresses,
                isQuickSettingsOpen = isQuickSettingsOpen,
                isAppSwitcherOpen = switcherRequest != null,
                isAppSwitcherLeaving = lingeringSwitcher.run { shown != null && isLeaving },
                state = homeState,
                modifier = Modifier.layerBackdrop(backdrop),
            )
        }
        AnimatedVisibility(
            visible = isQuickSettingsOpen,
            enter = if (reduceMotion) {
                fadeIn()
            } else {
                slideInHorizontally(panelSpring) { it / PANEL_TRAVEL_DIVISOR } + fadeIn()
            },
            exit = if (reduceMotion) {
                fadeOut()
            } else {
                slideOutHorizontally(panelSpring) { it / PANEL_TRAVEL_DIVISOR } + fadeOut()
            },
        ) {
            BackHandler { quickSettings.closeInLauncher() }
            QuickSettingsRoute(
                backdrop = backdrop,
                onDismiss = quickSettings::closeInLauncher,
                // Read as focus moves, so the grid can take focus back as soon as it closes.
                holdsFocus = { quickSettings.isOpenInLauncher.value },
            )
        }
        lingeringSwitcher.shown?.let { request ->
            key(request) {
                AppSwitcherRoute(
                    request = request,
                    state = switcherState,
                    viewModel = switcherViewModel,
                    coordinator = appSwitcher,
                    homeLayer = homeLayer,
                    pictureHome = ::pictureHome,
                    onCovering = { isHomeCovered = it },
                    isLeaving = lingeringSwitcher.isLeaving,
                    onGone = lingeringSwitcher.onGone,
                )
            }
        }
    }
}

/** By eye: the panel glides in from a quarter of the screen width away. */
private const val PANEL_TRAVEL_DIVISOR = 4

private val panelSpring = spring<IntOffset>(
    dampingRatio = Spring.DampingRatioNoBouncy,
    stiffness = Spring.StiffnessMediumLow,
    visibilityThreshold = IntOffset.VisibilityThreshold,
)
