package app.frostlauncher.feature.appswitcher

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.frostlauncher.FrostApplication
import app.frostlauncher.data.apps.AppArtwork
import app.frostlauncher.data.apps.AppArtworkRepository
import app.frostlauncher.data.apps.AppInfoPages
import app.frostlauncher.data.apps.AppLauncher
import app.frostlauncher.data.apps.AppsRepository
import app.frostlauncher.data.apps.LaunchableApp
import app.frostlauncher.data.apps.RecentApps
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The switcher's apps, oldest first, so the newest sits next to the home screen at the end. */
data class AppSwitcherUiState(
    val apps: List<LaunchableApp> = emptyList(),
    /** Open on the app used before the one Home was pressed in (a setting). */
    val startOnPreviousApp: Boolean = false,
)

class AppSwitcherViewModel(
    appsRepository: AppsRepository,
    private val recentApps: RecentApps,
    private val appArtworkRepository: AppArtworkRepository,
    private val appLauncher: AppLauncher,
    private val appInfoPages: AppInfoPages,
    startOnPreviousApp: Flow<Boolean> = flowOf(false),
) : ViewModel() {

    /** Packages of the apps on the TV, as last listed. */
    private var installed: Set<String> = emptySet()

    val uiState: StateFlow<AppSwitcherUiState> = combine(
        appsRepository.getAppsStream(),
        recentApps.packages,
        startOnPreviousApp,
    ) { apps, recent, startOnPrevious ->
        val byPackage = apps.associateBy { it.packageName }
        installed = byPackage.keys
        // Uninstalled apps drop out here; their package stays harmlessly in the recent list.
        AppSwitcherUiState(
            apps = recent.mapNotNull { byPackage[it] }.asReversed(),
            startOnPreviousApp = startOnPrevious,
        )
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        AppSwitcherUiState(),
    )

    fun loadArtwork(app: LaunchableApp): Flow<AppArtwork?> =
        appArtworkRepository.getLargeArtwork(app)

    /** [app]'s artwork if it is already loaded, so its card has it in the first frame. */
    fun loadedArtwork(app: LaunchableApp): AppArtwork? =
        appArtworkRepository.getLoadedLargeArtwork(app)

    /**
     * The switcher opened, or the launcher came back (from App info, say): apps force stopped
     * since leave the list, and Settings opening App info counts as opening an app again.
     */
    fun refresh() {
        recentApps.stopIgnoring()
        recentApps.packages.value
            .filter(appInfoPages::isStopped)
            .forEach(recentApps::remove)
    }

    /**
     * The card to open on when Home was pressed in [from]: see [firstCard]. Reads the recent list
     * itself, as [uiState] stands still while the launcher is hidden.
     */
    fun firstCard(from: String?): String? = firstCard(
        apps = recentApps.packages.value.filter { it in installed }.asReversed(),
        from = from,
        startOnPrevious = uiState.value.startOnPreviousApp,
    )

    fun open(app: LaunchableApp) = appLauncher.launch(app)

    /**
     * Swiping an app away: opens its App info page, where the user can press Force stop. Settings
     * showing it doesn't make Settings the newest app. False if App info couldn't open.
     */
    fun close(app: LaunchableApp): Boolean {
        val settingsPackage = appInfoPages.open(app.packageName) ?: return false
        recentApps.ignore(settingsPackage)
        return true
    }

    /** Takes [app] off the list; the app itself is left as it is. */
    fun remove(app: LaunchableApp) = recentApps.remove(app.packageName)

    /** Takes every app off the list. */
    fun clear() = recentApps.clear()

    companion object {
        private const val STOP_TIMEOUT_MILLIS = 5_000L

        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val container = (this[APPLICATION_KEY] as FrostApplication).container
                AppSwitcherViewModel(
                    appsRepository = container.appsRepository,
                    recentApps = container.recentApps,
                    appArtworkRepository = container.appArtworkRepository,
                    appLauncher = container.appLauncher,
                    appInfoPages = container.appInfoPages,
                    startOnPreviousApp = container.settingsRepository.settings
                        .map { it.startOnPreviousApp }
                        .distinctUntilChanged(),
                )
            }
        }
    }
}
