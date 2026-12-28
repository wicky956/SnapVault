package app.snapvault.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.snapvault.R
import app.snapvault.ads.Ads
import app.snapvault.store.Store
import app.snapvault.work.Actions
import app.snapvault.work.Background
import app.snapvault.work.Notices

private enum class MainTab(val label: String, @param:DrawableRes val icon: Int) {
    LIBRARY("Library", R.drawable.ic_library),
    SEARCH("Search", R.drawable.ic_search),
    FOLDERS("Folders", R.drawable.ic_folder),
    SETTINGS("Settings", R.drawable.ic_settings),
}

/** The parts of the app that differ between the release, a test build and the automated tests. */
class AppParts(
    val store: Store,
    /** Null when the app has no ads. */
    val ads: Ads? = null,
    /** False in a build without a server. Then the phone's own reading is all there is. */
    val hasAi: Boolean = true,
    val privacyUrl: String = "",
    /** Tools for testers at the end of Settings. */
    val testPanel: @Composable () -> Unit = {},
)

@Composable
fun SnapVaultUi(model: VaultViewModel, parts: AppParts) = SnapVaultTheme {
    val screen by model.screen.collectAsStateWithLifecycle()
    val context = LocalContext.current
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        when (val s = screen) {
            Screen.Loading -> Box(Modifier.fillMaxSize())
            Screen.Welcome -> {
                LaunchedEffect(Unit) { Background.stop(context) }
                WelcomeScreen(parts.hasAi) { model.finishWelcome(it) }
            }
            is Screen.Ready -> Library(s.vault, model, parts)
        }
    }
}

@Composable
private fun Library(vault: Vault, model: VaultViewModel, parts: AppParts) {
    val nav = rememberNavController()
    val context = LocalContext.current
    val activity = LocalActivity.current
    val scan by model.scan.collectAsStateWithLifecycle()
    val moreWaiting by model.moreWaiting.collectAsStateWithLifecycle()
    val ads = parts.ads.takeUnless { vault.isPro }
    val settings = vault.settings

    LaunchedEffect(ads, settings.firstScanDone) { if (activity != null && settings.firstScanDone) ads?.prepare(activity) }
    LaunchedEffect(settings.firstScanDone) { if (settings.firstScanDone) Background.start(context) }
    LaunchedEffect(moreWaiting) { if (moreWaiting) Background.readRest(context) }
    LaunchedEffect(vault.isPro, settings.aiOn) { if (vault.isPro && settings.aiOn && parts.hasAi) Background.readOldDetails(context) }

    val snackbar = remember { SnackbarHostState() }
    val message by model.message.collectAsStateWithLifecycle()
    LaunchedEffect(message) {
        message?.let {
            model.message.value = null
            snackbar.showSnackbar(it)
        }
    }

    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(50)) { model.addPictures(it) }
    val pickPictures = { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
    val askAccess = rememberAccessRequest { model.refresh() }
    val noticePermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        model.updateSettings { it.copy(noticesAsked = true, newsOn = allowed) }
        if (!allowed) model.message.value = "You can allow notifications later in your phone's settings."
    }
    fun setNotices(on: Boolean) {
        if (on && Build.VERSION.SDK_INT >= 33 && !Notices.allowed(context)) {
            noticePermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            model.updateSettings { it.copy(noticesAsked = true, newsOn = on) }
        }
    }

    var reason by rememberSaveable { mutableStateOf(UpgradeReason.MENU) }
    fun openUpgrade(why: UpgradeReason) {
        reason = why
        nav.navigate("upgrade") { launchSingleTop = true }
    }
    fun openShot(id: Long, act: Boolean = false) = nav.navigate("shot/$id?act=$act") { launchSingleTop = true }

    val page by nav.currentBackStackEntryAsState()
    val route = page?.destination?.route
    val suggested by model.upgrade.collectAsStateWithLifecycle()
    LaunchedEffect(suggested, route) {
        if (route != null) suggested?.let {
            model.upgrade.value = null
            openUpgrade(it)
        }
    }
    val wanted by model.open.collectAsStateWithLifecycle()
    LaunchedEffect(wanted, route != null) {
        if (route != null) wanted?.let {
            model.open.value = null
            openShot(it.shotId, it.act)
        }
    }
    // The first look at a result is over when the person comes back from it.
    var opened by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(route) {
        if (route?.startsWith("shot/") == true) opened = true
        if (opened && route == MainTab.LIBRARY.name && settings.firstScanDone && !vault.isPro) model.firstResultSeen()
    }

    val back = { nav.popBackStack(); Unit }
    Scaffold(
        bottomBar = {
            AnimatedVisibility(settings.firstScanDone && (page == null || MainTab.entries.any { it.name == route }), enter = expandVertically(), exit = shrinkVertically()) { Tabs(route, nav) }
        },
        snackbarHost = { SnackbarHost(snackbar, if (MainTab.entries.any { it.name == route }) Modifier else Modifier.navigationBarsPadding()) },
        // Each page keeps clear of the status bar by itself.
        contentWindowInsets = WindowInsets(0),
    ) { padding ->
        NavHost(
            nav,
            startDestination = MainTab.LIBRARY.name,
            modifier = Modifier.padding(padding).consumeWindowInsets(padding),
            // Tabs fade into each other. Pages above them slide in from the right and leave the same way.
            enterTransition = { fadeIn(tween(220, 60)) + if (toTab()) scaleIn(tween(280), 0.97f) else slideInHorizontally(tween(320)) { it / 4 } },
            exitTransition = { fadeOut(tween(120)) },
            popEnterTransition = { fadeIn(tween(220, 60)) },
            popExitTransition = { fadeOut(tween(160)) + slideOutHorizontally(tween(260)) { it / 4 } },
        ) {
            composable(MainTab.LIBRARY.name) {
                if (!settings.firstScanDone) {
                    FirstScanScreen(vault, scan, onOpen = { model.finishFirstScan(); openShot(it) }, onDone = { model.finishFirstScan() }, onPick = pickPictures)
                } else {
                    LibraryScreen(
                        vault, scan, moreWaiting, askNotices = !settings.noticesAsked && !Notices.allowed(context), model, ads,
                        LibraryActions(
                            open = { openShot(it) }, pick = pickPictures,
                            share = { shots -> Actions.open(context, Actions.share(context, shots, null)) },
                            readAll = model::readAllNow, allowNotices = { setNotices(true) }, noNotices = { model.updateSettings { it.copy(noticesAsked = true) } },
                        ),
                    )
                }
            }
            composable(MainTab.SEARCH.name) { SearchScreen(vault, model, ads) { openShot(it) } }
            composable(MainTab.FOLDERS.name) { FoldersScreen(vault, model) { nav.navigate("folder/$it") } }
            composable(MainTab.SETTINGS.name) {
                SettingsScreen(vault, model, parts, ads, onNotices = ::setNotices, onAccess = askAccess, onUpgrade = { openUpgrade(UpgradeReason.MENU) })
            }
            composable(
                "shot/{id}?act={act}",
                listOf(navArgument("id") { type = NavType.LongType }, navArgument("act") { type = NavType.BoolType; defaultValue = false }),
            ) { entry ->
                val shot = vault.shot(entry.arguments!!.getLong("id"))
                if (shot != null) {
                    DetailScreen(
                        shot, vault, model, parts.hasAi, ads, act = entry.arguments!!.getBoolean("act"),
                        onReminder = { nav.navigate("remind/${shot.id}") }, onUpgrade = ::openUpgrade, onBack = back,
                    )
                }
            }
            composable("remind/{id}", listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                vault.shot(entry.arguments!!.getLong("id"))?.let { ReminderScreen(it, vault, model, back) }
            }
            composable("folder/{id}", listOf(navArgument("id") { type = NavType.LongType })) { entry ->
                vault.folders.firstOrNull { it.id == entry.arguments!!.getLong("id") }?.let { folder ->
                    FolderScreen(folder, vault, model, { openShot(it) }, onLibrary = { nav.popBackStack(MainTab.LIBRARY.name, inclusive = false) }, back)
                }
            }
            composable("upgrade") { UpgradeScreen(reason, parts.store, back) }
        }
    }
}

private fun AnimatedContentTransitionScope<NavBackStackEntry>.toTab() = MainTab.entries.any { it.name == targetState.destination.route }

@Composable
private fun Tabs(route: String?, nav: NavHostController) = NavigationBar {
    MainTab.entries.forEach { tab ->
        val selected = (route ?: MainTab.LIBRARY.name) == tab.name
        val scale by animateFloatAsState(if (selected) 1.18f else 1f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "tab")
        NavigationBarItem(
            selected = selected,
            onClick = {
                nav.navigate(tab.name) {
                    popUpTo(MainTab.LIBRARY.name) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            },
            icon = { Icon(painterResource(tab.icon), contentDescription = null, Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) },
            label = { Text(tab.label, maxLines = 1) },
        )
    }
}
