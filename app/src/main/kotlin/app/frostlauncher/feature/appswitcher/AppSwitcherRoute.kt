package app.frostlauncher.feature.appswitcher

import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.frostlauncher.core.designsystem.rememberReduceMotion
import app.frostlauncher.data.apps.LaunchableApp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The switcher wired to its [AppSwitcherViewModel] and [AppSwitcherCoordinator], while [request]
 * is open. [state] comes from the view model, collected by the launcher all along so the cards
 * are there the moment the switcher opens.
 *
 * @param isLeaving the request was closed; the switcher is fading out and then calls [onGone].
 */
@Composable
fun AppSwitcherRoute(
    request: AppSwitcherRequest,
    state: AppSwitcherUiState,
    viewModel: AppSwitcherViewModel,
    coordinator: AppSwitcherCoordinator,
    homeLayer: GraphicsLayer,
    pictureHome: suspend () -> ImageBitmap?,
    onCovering: (Boolean) -> Unit,
    isLeaving: Boolean,
    onGone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val reduceMotion = rememberReduceMotion()
    var closingApp by remember(request) { mutableStateOf<String?>(null) }
    val firstPackage = remember(request) { viewModel.firstCard(request.fromPackage) }
    // The app Home was pressed in, once its card was removed: Back still returns to it.
    var removedFrom by remember(request) { mutableStateOf<LaunchableApp?>(null) }

    // On opening, and on coming back from App info: stopped apps leave, a card left up drops back.
    LifecycleResumeEffect(request) {
        viewModel.refresh()
        closingApp = null
        onPauseOrDispose {}
    }

    // Opening an app makes it the newest; the row holds still while the switcher fades away.
    val appsAtClose = remember(request) { arrayOf(state.apps) }
    SideEffect { if (!isLeaving) appsAtClose[0] = state.apps }

    AppSwitcher(
        apps = if (isLeaving) appsAtClose[0] else state.apps,
        initialPackage = firstPackage,
        homeLayer = homeLayer,
        pictureHome = pictureHome,
        onCovering = onCovering,
        closingApp = closingApp,
        loadedArtwork = viewModel::loadedArtwork,
        loadArtwork = viewModel::loadArtwork,
        holdsFocus = { coordinator.request.value != null },
        onOpenApp = { app ->
            coordinator.close()
            viewModel.open(app)
        },
        onCloseApp = { app ->
            closingApp = app.packageName
            scope.launch {
                // App info opens once the card has risen away.
                if (!reduceMotion) delay(LIFT_MILLIS)
                if (!viewModel.close(app)) closingApp = null
            }
        },
        onRemoveApp = { app ->
            if (app.packageName == request.fromPackage) removedFrom = app
            viewModel.remove(app)
        },
        onClearAll = {
            coordinator.close()
            viewModel.clear()
        },
        onStayHome = coordinator::close,
        onBack = {
            coordinator.close()
            val from = state.apps.firstOrNull { it.packageName == request.fromPackage }
            (from ?: removedFrom)?.let(viewModel::open)
        },
        modifier = modifier,
        isLeaving = isLeaving,
        onGone = onGone,
    )
}

/** As long as the card takes to rise off the screen. */
internal const val LIFT_MILLIS = 280L
