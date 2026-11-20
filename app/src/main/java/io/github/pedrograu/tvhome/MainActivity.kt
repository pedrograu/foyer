package io.github.pedrograu.tvhome

import android.content.ActivityNotFoundException
import android.content.Intent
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
import io.github.pedrograu.tvhome.plex.PlexIntents
import io.github.pedrograu.tvhome.ui.HomeActions
import io.github.pedrograu.tvhome.ui.HomeScreen
import io.github.pedrograu.tvhome.ui.SignInScreen

class MainActivity : ComponentActivity() {

    private val viewModel: HomeViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val actions = HomeActions(
            openApp = { app -> launch(app.launchIntent()) },
            openPoster = { poster ->
                val plex = viewModel.state.value.plex as? PlexState.Ready
                val opened = plex != null && PlexIntents.open(this, plex.machineId, poster.item)
                if (!opened) toast("Install the Plex app to play this.")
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

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
}
