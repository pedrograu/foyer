package io.github.pedrograu.foyer

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.darkColorScheme
import io.github.pedrograu.foyer.plex.PlexIntents
import io.github.pedrograu.foyer.plex.PlexItem
import io.github.pedrograu.foyer.apps.TvInputs
import io.github.pedrograu.foyer.ui.HomeActions
import io.github.pedrograu.foyer.ui.HomeScreen
import io.github.pedrograu.foyer.ui.SignInScreen

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Started by the Home button (e.g. the first one after the TV turns on): open on the apps.
        if (savedInstanceState == null && intent?.hasCategory(Intent.CATEGORY_HOME) == true) viewModel.showAppsPanel()
        // The screen paints its own background; the window's would be one more full-screen fill.
        window.setBackgroundDrawable(null)

        val actions = HomeActions(
            openApp = { app -> launch(app.launchIntent()) },
            openPoster = { poster ->
                if (poster.item.type == "show" || poster.item.type == "season") {
                    viewModel.openShow(poster.item)
                } else {
                    viewModel.play(poster.item) { item -> openInPlex(item, fromStart = false) }
                }
            },
            signIn = viewModel::startSignIn,
            signOut = viewModel::signOut,
            refresh = viewModel::refreshPlex,
            openSettings = { launch(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
            addToTopBar = viewModel::addToTopBar,
            removeFromTopBar = viewModel::removeFromTopBar,
            moveInTopBar = viewModel::moveInTopBar,
            showTab = viewModel::showTab,
            refreshLibrary = viewModel::refreshLibrary,
            toggleLibrary = viewModel::toggleLibrary,
            selectSeason = viewModel::selectSeason,
            closeShow = viewModel::closeShow,
            retryShow = viewModel::retryShow,
            playFromStart = { poster ->
                viewModel.play(poster.item) { item -> openInPlex(item, fromStart = true) }
            },
            setWatched = { poster, watched -> viewModel.setWatched(poster.item, watched) },
            clearNotice = viewModel::clearNotice,
            openSearch = viewModel::openSearch,
            switchInput = { input -> launch(TvInputs.switchIntent(input)) },
            closeSearch = viewModel::closeSearch,
            openWeatherSearch = viewModel::openWeatherSearch,
            closeWeatherSearch = viewModel::closeWeatherSearch,
            searchWeatherPlace = viewModel::searchWeatherPlace,
            chooseWeatherPlace = viewModel::chooseWeatherPlace,
            openServers = viewModel::openServers,
            closeServers = viewModel::closeServers,
            chooseServer = viewModel::chooseServer,
            installUpdate = ::installUpdate,
            checkForUpdate = { viewModel.checkForUpdate(manual = true) },
            openHomeSetup = viewModel::openHomeSetup,
            startHomeSetup = viewModel::startHomeSetup,
            closeHomeSetup = viewModel::closeHomeSetup,
            openDeveloperOptions = ::openDeveloperOptions,
            search = viewModel::search,
            goToShow = { poster ->
                val item = poster.item
                val showKey = item.showKey
                if (showKey != null) viewModel.openShow(item.copy(ratingKey = showKey, type = "show"))
            },
        )

        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val signIn = state.signIn
                if (signIn != null) {
                    BackHandler { viewModel.cancelSignIn() }
                    SignInScreen(signIn, onRetry = viewModel::startSignIn, onCancel = viewModel::cancelSignIn)
                } else {
                    // This is the Home screen: Back has nowhere to go.
                    BackHandler { }
                    HomeScreen(state, actions)
                }
            }
        }
    }

    // The Home button on the remote arrives here (launchMode singleTask) when Foyer is already running.
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME) && viewModel.state.value.signIn == null) viewModel.onHomePressed()
    }

    override fun onResume() {
        super.onResume()
        viewModel.onResume()
    }

    private fun launch(intent: Intent) {
        try {
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            toast("Can't open that app.")
        } catch (e: SecurityException) {
            toast("Can't open that app.")
        }
    }

    private fun openInPlex(item: PlexItem, fromStart: Boolean) {
        val plex = viewModel.state.value.plex as? PlexState.Ready
        val opened = plex != null && PlexIntents.open(this, plex.machineId, item, fromStart)
        if (!opened) toast("Install the Plex app to play this.")
    }

    private fun installUpdate() {
        if (packageManager.canRequestPackageInstalls()) return viewModel.installUpdate()
        try {
            startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName")))
            toast("Allow Foyer to install apps, then choose Update Foyer again.")
        } catch (e: ActivityNotFoundException) {
            toast("Allow Foyer to install apps in TV settings › Apps › Security, or run foyer.sh install --latest.")
        }
    }

    private fun openDeveloperOptions() {
        val developerOptionsOn = Settings.Global.getInt(contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) == 1
        val first = if (developerOptionsOn) Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS else Settings.ACTION_DEVICE_INFO_SETTINGS
        for (action in listOf(first, Settings.ACTION_SETTINGS)) {
            try {
                return startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: ActivityNotFoundException) {
                continue
            }
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
