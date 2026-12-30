package com.slopnotes.app

import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.slopnotes.app.data.prefs.AppPreferencesState
import com.slopnotes.app.domain.share.SharedPayload
import com.slopnotes.app.ui.common.labelRes
import com.slopnotes.app.ui.feed.FeedScreen
import com.slopnotes.app.ui.feed.FeedViewModel
import com.slopnotes.app.ui.onboarding.OnboardingScreen
import com.slopnotes.app.ui.security.LockScreen
import com.slopnotes.app.ui.settings.PromptTemplateScreen
import com.slopnotes.app.ui.settings.SettingsScreen
import com.slopnotes.app.ui.settings.SettingsViewModel
import com.slopnotes.app.ui.theme.SlopNotesTheme
import com.slopnotes.app.ui.theme.isDark
import com.slopnotes.app.ui.trash.TrashScreen
import com.slopnotes.app.ui.trash.TrashViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.runBlocking

private const val ROUTE_ONBOARDING = "onboarding"
private const val ROUTE_FEED = "feed"
private const val ROUTE_SETTINGS = "settings"
private const val ROUTE_TRASH = "trash"
private const val ROUTE_PROMPT_TEMPLATE = "prompt_template"

class MainActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_OPEN_EXPORT = "com.slopnotes.app.EXTRA_OPEN_EXPORT"
        const val ACTION_OPEN_NOTE = "com.slopnotes.app.ACTION_OPEN_NOTE"
        const val EXTRA_SCROLL_NOTE_ID = "com.slopnotes.app.EXTRA_SCROLL_NOTE_ID"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as SlopNotesApp).container
        handleIntent(intent, container)

        // Read initial preferences synchronously to prevent theme/onboarding/lock flash on launch.
        val initialPrefs = runBlocking { container.preferences.readState() }
        if (initialPrefs.appLockEnabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
        container.appLockManager.initializeOnLaunch(initialPrefs.appLockEnabled)

        setContent {
            val prefs by container.preferences.state
                .collectAsStateWithLifecycle(initialValue = initialPrefs)
            val isLocked by container.appLockManager.isLocked.collectAsStateWithLifecycle()
            var hasUnlockedOnce by rememberSaveable { mutableStateOf(!isLocked) }
            LaunchedEffect(isLocked) {
                if (!isLocked) hasUnlockedOnce = true
            }

            val dark = prefs.themeMode.isDark()
            DisposableEffect(dark) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                    navigationBarStyle = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark },
                )
                onDispose { }
            }

            DisposableEffect(prefs.appLockEnabled) {
                if (prefs.appLockEnabled) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
                onDispose { }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            val latestLockEnabled by rememberUpdatedState(prefs.appLockEnabled)
            val latestLockTimeout by rememberUpdatedState(prefs.appLockTimeout)
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_STOP -> {
                            if (!isChangingConfigurations) {
                                container.audioPlayerController.stop()
                                container.appLockManager.onAppBackgrounded()
                            }
                        }
                        Lifecycle.Event.ON_START -> {
                            container.appLockManager.onAppForegrounded(latestLockEnabled, latestLockTimeout)
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val resolvedAppTitle = prefs.customAppTitle.trim()
                .ifEmpty { stringResource(prefs.appIconPreset.labelRes()) }

            SlopNotesTheme(
                themeMode = prefs.themeMode,
                dyslexiaMode = prefs.dyslexiaMode,
                fontScale = prefs.fontScale,
                bubbleDensity = prefs.bubbleDensity,
                reduceMotion = prefs.reduceMotion,
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        if (hasUnlockedOnce) {
                            SlopNotesNavHost(
                                container = container,
                                prefs = prefs,
                                startOnFeed = initialPrefs.onboardingCompleted,
                                appTitle = resolvedAppTitle,
                                isLocked = isLocked,
                            )
                        }
                        if (isLocked) {
                            BackHandler { finish() }
                            LockScreen(
                                appTitle = resolvedAppTitle,
                                onUnlockClick = {
                                    container.appLockManager.authenticate(
                                        activity = this@MainActivity,
                                        title = getString(R.string.lock_prompt_title, resolvedAppTitle),
                                        subtitle = getString(R.string.lock_prompt_subtitle),
                                        onSuccess = { container.appLockManager.onUnlocked() },
                                    )
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val container = (application as SlopNotesApp).container
        handleIntent(intent, container)
    }

    private fun handleIntent(intent: Intent?, container: AppContainer) {
        if (intent == null) return
        if (intent.getBooleanExtra(EXTRA_OPEN_EXPORT, false)) {
            intent.removeExtra(EXTRA_OPEN_EXPORT)
            container.pendingOpenExport.value = true
        }
        val scrollId = intent.getLongExtra(EXTRA_SCROLL_NOTE_ID, -1L)
        if (scrollId > 0L) {
            intent.removeExtra(EXTRA_SCROLL_NOTE_ID)
            container.pendingScrollNoteId.value = scrollId
        }
        val action = intent.action ?: return
        if (action != Intent.ACTION_SEND && action != Intent.ACTION_SEND_MULTIPLE) return

        val payload = extractSharedPayload(intent, action)
        // Clear the action so configuration changes do not re-import the same share.
        intent.action = null
        if (payload != null) {
            container.pendingShare.value = payload
        }
    }

    private fun extractSharedPayload(intent: Intent, action: String): SharedPayload? {
        val extraText = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim()?.takeIf { it.isNotEmpty() }
        val extraSubject = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.takeIf { it.isNotEmpty() }
        val combinedText = when {
            extraSubject != null && extraText != null && !extraText.contains(extraSubject) ->
                "$extraSubject\n$extraText"
            else -> extraText ?: extraSubject
        }
        val mediaUris: List<Uri> = when (action) {
            Intent.ACTION_SEND -> listOfNotNull(
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java),
            )
            Intent.ACTION_SEND_MULTIPLE -> IntentCompat
                .getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
                .orEmpty()
            else -> emptyList()
        }
        if (combinedText == null && mediaUris.isEmpty()) return null
        return SharedPayload(text = combinedText, mediaUris = mediaUris, mimeType = intent.type)
    }
}

@Composable
private fun SlopNotesNavHost(
    container: AppContainer,
    prefs: AppPreferencesState,
    startOnFeed: Boolean,
    appTitle: String,
    isLocked: Boolean,
) {
    val navController = rememberNavController()

    LaunchedEffect(container) {
        container.pendingShare.filterNotNull().collect {
            val current = navController.currentDestination?.route
            if (current != ROUTE_FEED) {
                if (!navController.popBackStack(ROUTE_FEED, inclusive = false)) {
                    navController.navigate(ROUTE_FEED) {
                        popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
        }
    }

    LaunchedEffect(container, isLocked, prefs.onboardingCompleted) {
        if (isLocked) return@LaunchedEffect
        container.pendingOpenExport.filter { it }.collect {
            if (!prefs.onboardingCompleted) {
                container.pendingOpenExport.value = false
            } else {
                val current = navController.currentDestination?.route
                if (current != null && current != ROUTE_FEED) {
                    navController.popBackStack(ROUTE_FEED, inclusive = false)
                }
            }
        }
    }

    LaunchedEffect(container, isLocked, prefs.onboardingCompleted) {
        if (isLocked) return@LaunchedEffect
        container.pendingScrollNoteId.filterNotNull().collect {
            if (!prefs.onboardingCompleted) {
                container.pendingScrollNoteId.value = null
            } else {
                val current = navController.currentDestination?.route
                if (current != null && current != ROUTE_FEED) {
                    navController.popBackStack(ROUTE_FEED, inclusive = false)
                }
            }
        }
    }

    val reduceMotion = prefs.reduceMotion
    NavHost(
        navController = navController,
        startDestination = if (startOnFeed) ROUTE_FEED else ROUTE_ONBOARDING,
        enterTransition = { if (reduceMotion) EnterTransition.None else fadeIn(tween(180)) },
        exitTransition = { if (reduceMotion) ExitTransition.None else fadeOut(tween(150)) },
        popEnterTransition = { if (reduceMotion) EnterTransition.None else fadeIn(tween(180)) },
        popExitTransition = { if (reduceMotion) ExitTransition.None else fadeOut(tween(150)) },
    ) {
        composable(ROUTE_ONBOARDING) {
            OnboardingScreen(
                preferences = container.preferences,
                onFinish = {
                    navController.navigate(ROUTE_FEED) {
                        popUpTo(ROUTE_ONBOARDING) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
        composable(ROUTE_FEED) { backStackEntry ->
            val viewModel: FeedViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        FeedViewModel(
                            repository = container.repository,
                            preferences = container.preferences,
                            shareManager = container.exportShareManager,
                            mediaManager = container.mediaStorageManager,
                            linkTitleFetcher = container.linkTitleFetcher,
                            pendingShare = container.pendingShare,
                            pendingDraftInsert = container.pendingDraftInsert,
                            dataClearedEvents = container.dataClearedEvents,
                            appScope = container.appScope,
                        )
                    }
                },
            )
            FeedScreen(
                viewModel = viewModel,
                mediaManager = container.mediaStorageManager,
                audioPlayerController = container.audioPlayerController,
                appTitle = appTitle,
                pendingOpenExport = container.pendingOpenExport,
                pendingScrollNoteId = container.pendingScrollNoteId,
                isLocked = isLocked,
                onOpenSettings = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(ROUTE_SETTINGS) { launchSingleTop = true }
                    }
                },
                onOpenTrash = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(ROUTE_TRASH) { launchSingleTop = true }
                    }
                },
            )
        }
        composable(ROUTE_SETTINGS) { backStackEntry ->
            val viewModel: SettingsViewModel = viewModel(
                factory = viewModelFactory {
                    initializer {
                        SettingsViewModel(
                            preferences = container.preferences,
                            repository = container.repository,
                            backupManager = container.backupManager,
                            appLockManager = container.appLockManager,
                            dataClearedEvents = container.dataClearedEvents,
                            appScope = container.appScope,
                        )
                    }
                },
            )
            SettingsScreen(
                viewModel = viewModel,
                appLockManager = container.appLockManager,
                onOpenPromptTemplate = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(ROUTE_PROMPT_TEMPLATE) { launchSingleTop = true }
                    }
                },
                onOpenTrash = {
                    if (backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED) {
                        navController.navigate(ROUTE_TRASH) { launchSingleTop = true }
                    }
                },
                onBack = {
                    if (
                        backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED &&
                        navController.previousBackStackEntry != null
                    ) {
                        navController.popBackStack(ROUTE_SETTINGS, inclusive = true)
                    }
                },
            )
        }
        composable(ROUTE_PROMPT_TEMPLATE) { backStackEntry ->
            PromptTemplateScreen(
                preferences = container.preferences,
                shareManager = container.exportShareManager,
                dyslexiaMode = prefs.dyslexiaMode,
                onBack = {
                    if (
                        backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED &&
                        navController.previousBackStackEntry != null
                    ) {
                        navController.popBackStack(ROUTE_PROMPT_TEMPLATE, inclusive = true)
                    }
                },
            )
        }
        composable(ROUTE_TRASH) { backStackEntry ->
            val viewModel: TrashViewModel = viewModel(
                factory = viewModelFactory { initializer { TrashViewModel(container.repository) } },
            )
            TrashScreen(
                viewModel = viewModel,
                onInsertDraft = { draftText ->
                    container.pendingDraftInsert.value = draftText
                    navController.popBackStack(ROUTE_FEED, inclusive = false)
                },
                onBack = {
                    if (
                        backStackEntry.lifecycle.currentState == Lifecycle.State.RESUMED &&
                        navController.previousBackStackEntry != null
                    ) {
                        navController.popBackStack(ROUTE_TRASH, inclusive = true)
                    }
                },
            )
        }
    }
}
