package com.example.bvonixvault.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import com.example.bvonixvault.ui.components.vaultBackdrop
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSerializable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.runtime.serialization.NavKeySerializer
import androidx.navigation3.ui.NavDisplay
import androidx.savedstate.compose.serialization.serializers.MutableStateSerializer
import com.example.bvonixvault.domain.model.DefaultCategoryIds
import com.example.bvonixvault.ui.backup.BackupScreen
import com.example.bvonixvault.ui.backup.ImportExportScreen
import com.example.bvonixvault.ui.backup.RestoreScreen
import com.example.bvonixvault.ui.components.VaultIcon
import com.example.bvonixvault.ui.components.VaultIcons
import com.example.bvonixvault.ui.gate.SecurityInfoKind
import com.example.bvonixvault.ui.gate.SecurityInfoScreen
import com.example.bvonixvault.ui.home.HomeActions
import com.example.bvonixvault.ui.home.HomeScreen
import com.example.bvonixvault.ui.settings.AppLockScreen
import com.example.bvonixvault.ui.settings.SecuritySettingsScreen
import com.example.bvonixvault.ui.settings.SettingsActions
import com.example.bvonixvault.ui.settings.SettingsScreen
import com.example.bvonixvault.ui.settings.StorageSettingsScreen
import com.example.bvonixvault.ui.theme.vault
import com.example.bvonixvault.ui.vault.CategoryEditScreen
import com.example.bvonixvault.ui.vault.CategoryScreen
import com.example.bvonixvault.ui.vault.DocumentDetailScreen
import com.example.bvonixvault.ui.vault.DocumentsScreen
import com.example.bvonixvault.ui.vault.MediaScreen
import com.example.bvonixvault.ui.vault.MediaViewerScreen
import com.example.bvonixvault.ui.vault.NoteEditorScreen
import com.example.bvonixvault.ui.vault.NotesScreen
import com.example.bvonixvault.ui.vault.RecordDetailScreen
import com.example.bvonixvault.ui.vault.RecordEditScreen
import com.example.bvonixvault.ui.vault.VaultActions
import com.example.bvonixvault.ui.vault.VaultScreen
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute : NavKey

@Serializable
data object VaultRoute : NavKey

@Serializable
data object BackupRoute : NavKey

@Serializable
data object SettingsRoute : NavKey

@Serializable
data class CategoryRoute(val categoryId: String) : NavKey

@Serializable
data object NotesRoute : NavKey

@Serializable
data class NoteEditorRoute(val noteId: String?) : NavKey

@Serializable
data object DocumentsRoute : NavKey

@Serializable
data object MediaRoute : NavKey

@Serializable
data class MediaViewerRoute(val documentId: String) : NavKey

@Serializable
data class DocumentDetailRoute(val documentId: String) : NavKey

@Serializable
data class RecordDetailRoute(val recordId: String) : NavKey

@Serializable
data class RecordEditRoute(
    val recordId: String?,
    val categoryId: String?,
    val describeDocumentId: String? = null,
) : NavKey

@Serializable
data class CategoryEditRoute(val categoryId: String?) : NavKey

@Serializable
data object ImportExportRoute : NavKey

@Serializable
data object RestoreRoute : NavKey

@Serializable
data object SecurityRoute : NavKey

@Serializable
data object StorageRoute : NavKey

@Serializable
data object AppLockRoute : NavKey

@Serializable
data class SecurityInfoRoute(val privacy: Boolean) : NavKey

private data class TopLevelDestination(
    val route: NavKey,
    val label: String,
    val icon: ImageVector,
)

private val topLevelDestinations = listOf(
    TopLevelDestination(HomeRoute, "Home", VaultIcons.Home),
    TopLevelDestination(VaultRoute, "My Vault", VaultIcons.Vault),
    TopLevelDestination(BackupRoute, "Backup", VaultIcons.CloudUpload),
    TopLevelDestination(SettingsRoute, "Settings", VaultIcons.Settings),
)

@Composable
private fun rememberNavigationState(
    startRoute: NavKey,
    topLevelRoutes: List<NavKey>,
): NavigationState {
    val topLevelRoute = rememberSerializable(
        serializer = MutableStateSerializer(NavKeySerializer()),
    ) {
        mutableStateOf(startRoute)
    }
    val backStacks = topLevelRoutes.associateWith { route -> rememberNavBackStack(route) }
    return NavigationState(
        startRoute = startRoute,
        topLevelRouteState = topLevelRoute,
        backStacks = backStacks,
    )
}

private class NavigationState(
    val startRoute: NavKey,
    private val topLevelRouteState: MutableState<NavKey>,
    val backStacks: Map<NavKey, NavBackStack<NavKey>>,
) {
    var topLevelRoute: NavKey
        get() = topLevelRouteState.value
        set(value) {
            topLevelRouteState.value = value
        }

    fun currentRoute(): NavKey? = backStacks[topLevelRoute]?.lastOrNull()

    val stacksInUse: List<NavKey>
        get() = if (topLevelRoute == startRoute) {
            listOf(startRoute)
        } else {
            listOf(startRoute, topLevelRoute)
        }
}

@Composable
private fun NavigationState.toEntries(
    entryProvider: (NavKey) -> NavEntry<NavKey>,
): SnapshotStateList<NavEntry<NavKey>> {
    val decoratedEntries = backStacks.mapValues { (_, stack) ->
        rememberDecoratedNavEntries(
            backStack = stack,
            entryDecorators = listOf(
                rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
                rememberViewModelStoreNavEntryDecorator<NavKey>(),
            ),
            entryProvider = entryProvider,
        )
    }
    return stacksInUse
        .flatMap { route -> decoratedEntries[route] ?: emptyList() }
        .toMutableStateList()
}

private class Navigator(private val state: NavigationState) {
    fun navigate(route: NavKey) {
        if (route in state.backStacks.keys) {
            state.topLevelRoute = route
        } else {
            state.backStacks[state.topLevelRoute]?.add(route)
        }
    }

    /** Leaves whatever is open in the current tab and shows [route], a tab. */
    fun switchTab(route: NavKey) {
        state.backStacks[state.topLevelRoute]?.let { stack ->
            while (stack.size > 1) stack.removeAt(stack.lastIndex)
        }
        state.topLevelRoute = route
    }

    fun goBack(): Boolean {
        val currentStack = state.backStacks[state.topLevelRoute] ?: return false
        if (currentStack.size > 1) {
            currentStack.removeAt(currentStack.lastIndex)
            return true
        }
        if (state.topLevelRoute != state.startRoute) {
            state.topLevelRoute = state.startRoute
            return true
        }
        return false
    }
}

/** Screens that take over the whole window, so the bottom bar is hidden. */
private fun hidesBottomBar(route: NavKey?): Boolean = when (route) {
    is NoteEditorRoute, is RecordEditRoute, is CategoryEditRoute, RestoreRoute -> true
    else -> false
}

@Composable
fun MainShell(
    onLock: () -> Unit,
    openRestore: Boolean = false,
    onRestoreOpened: () -> Unit = {},
) {
    val topLevelRoutes = topLevelDestinations.map { it.route }
    val navigationState = rememberNavigationState(HomeRoute, topLevelRoutes)
    val navigator = Navigator(navigationState)
    // Chosen at setup ("I already have a backup"): go straight to Restore once the new vault is open.
    LaunchedEffect(openRestore) {
        if (openRestore) {
            navigator.navigate(RestoreRoute)
            onRestoreOpened()
        }
    }
    val back: () -> Unit = { navigator.goBack() }

    val provider = entryProvider {
        entry<HomeRoute> {
            HomeScreen(
                actions = HomeActions(
                    onAddPassword = { navigator.navigate(RecordEditRoute(null, com.example.bvonixvault.domain.model.DefaultCategoryIds.PASSWORDS)) },
                    onOpenMedia = { navigator.navigate(MediaRoute) },
                    onOpenNote = { navigator.navigate(NoteEditorRoute(it)) },
                    onOpenRecord = { navigator.navigate(RecordDetailRoute(it)) },
                    onLock = onLock,
                    onOpenVault = { navigator.navigate(VaultRoute) },
                    onOpenDocuments = { navigator.navigate(DocumentsRoute) },
                    onOpenBackup = { navigator.navigate(BackupRoute) },
                    onOpenImportExport = { navigator.navigate(ImportExportRoute) },
                    onOpenSecurity = { navigator.navigate(SecurityRoute) },
                    onOpenStorage = { navigator.navigate(StorageRoute) },
                ),
            )
        }
        entry<VaultRoute> {
            VaultScreen(
                actions = VaultActions(
                    onOpenCategory = { navigator.navigate(CategoryRoute(it)) },
                    onOpenDocuments = { navigator.navigate(DocumentsRoute) },
                    onOpenMedia = { navigator.navigate(MediaRoute) },
                    onOpenNotes = { navigator.navigate(NotesRoute) },
                    onOpenNote = { navigator.navigate(NoteEditorRoute(it)) },
                    onOpenRecord = { navigator.navigate(RecordDetailRoute(it)) },
                    onOpenDocument = { navigator.navigate(DocumentDetailRoute(it)) },
                    onNewCategory = { navigator.navigate(CategoryEditRoute(null)) },
                    onNewRecord = { navigator.navigate(RecordEditRoute(null, it)) },
                ),
            )
        }
        entry<BackupRoute> {
            BackupScreen(
                onOpenRestore = { navigator.navigate(RestoreRoute) },
                onOpenImportExport = { navigator.navigate(ImportExportRoute) },
            )
        }
        entry<SettingsRoute> {
            SettingsScreen(
                actions = SettingsActions(
                    onOpenSecurity = { navigator.navigate(SecurityRoute) },
                    onOpenStorage = { navigator.navigate(StorageRoute) },
                    onOpenBackup = { navigator.navigate(BackupRoute) },
                    onOpenImportExport = { navigator.navigate(ImportExportRoute) },
                    onOpenSecurityInfo = { navigator.navigate(SecurityInfoRoute(privacy = false)) },
                    onOpenPrivacyInfo = { navigator.navigate(SecurityInfoRoute(privacy = true)) },
                ),
            )
        }
        entry<CategoryRoute> { key ->
            CategoryScreen(
                categoryId = key.categoryId,
                onBack = back,
                onOpenRecord = { navigator.navigate(RecordDetailRoute(it)) },
                onNewRecord = { navigator.navigate(RecordEditRoute(null, it)) },
                onEditCategory = { navigator.navigate(CategoryEditRoute(it)) },
            )
        }
        entry<NotesRoute> {
            NotesScreen(
                onBack = back,
                onOpenNote = { navigator.navigate(NoteEditorRoute(it)) },
            )
        }
        entry<NoteEditorRoute> { key ->
            NoteEditorScreen(noteId = key.noteId, onClose = back)
        }
        entry<DocumentsRoute> {
            DocumentsScreen(
                onBack = back,
                onOpenDocument = { navigator.navigate(DocumentDetailRoute(it)) },
            )
        }
        entry<MediaRoute> {
            MediaScreen(
                onBack = back,
                onOpenMedia = { navigator.navigate(MediaViewerRoute(it)) },
            )
        }
        entry<MediaViewerRoute> { key ->
            MediaViewerScreen(
                documentId = key.documentId,
                onBack = back,
                onEditDetails = { recordId, documentId ->
                    navigator.navigate(
                        if (recordId != null) {
                            RecordEditRoute(recordId, null)
                        } else {
                            RecordEditRoute(null, DefaultCategoryIds.MEDIA, documentId)
                        },
                    )
                },
            )
        }
        entry<DocumentDetailRoute> { key ->
            DocumentDetailScreen(documentId = key.documentId, onBack = back)
        }
        entry<RecordDetailRoute> { key ->
            RecordDetailScreen(
                recordId = key.recordId,
                onBack = back,
                onEdit = { navigator.navigate(RecordEditRoute(it, null)) },
                onOpenDocument = { navigator.navigate(DocumentDetailRoute(it)) },
            )
        }
        entry<RecordEditRoute> { key ->
            RecordEditScreen(
                recordId = key.recordId,
                categoryId = key.categoryId,
                describeDocumentId = key.describeDocumentId,
                onClose = back,
            )
        }
        entry<CategoryEditRoute> { key ->
            CategoryEditScreen(categoryId = key.categoryId, onClose = back)
        }
        entry<ImportExportRoute> {
            ImportExportScreen(
                onBack = back,
                onOpenRestore = { navigator.navigate(RestoreRoute) },
            )
        }
        entry<RestoreRoute> {
            RestoreScreen(
                onBack = back,
                onOpenVault = { navigator.switchTab(VaultRoute) },
                onOpenDrive = { navigator.switchTab(BackupRoute) },
            )
        }
        entry<SecurityRoute> {
            SecuritySettingsScreen(
                onBack = back,
                onOpenSecurityInfo = { navigator.navigate(SecurityInfoRoute(privacy = false)) },
                onOpenAppLock = { navigator.navigate(AppLockRoute) },
            )
        }
        entry<AppLockRoute> {
            AppLockScreen(onBack = back)
        }
        entry<StorageRoute> {
            StorageSettingsScreen(
                onBack = back,
                onOpenSecurity = { navigator.navigate(SecurityRoute) },
            )
        }
        entry<SecurityInfoRoute> { key ->
            SecurityInfoScreen(
                kind = if (key.privacy) SecurityInfoKind.Privacy else SecurityInfoKind.Security,
                onBack = back,
                standalone = false,
            )
        }
    }

    Scaffold(
        modifier = Modifier.vaultBackdrop(),
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        bottomBar = {
            if (!hidesBottomBar(navigationState.currentRoute())) {
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    topLevelDestinations.forEach { destination ->
                        NavigationBarItem(
                            selected = navigationState.topLevelRoute == destination.route,
                            onClick = {
                                if (navigationState.topLevelRoute == destination.route) {
                                    navigator.switchTab(destination.route)
                                } else {
                                    navigator.navigate(destination.route)
                                }
                            },
                            icon = { VaultIcon(destination.icon) },
                            label = { Text(destination.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.vault.iconTile,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        NavDisplay(
            entries = navigationState.toEntries(provider),
            onBack = { navigator.goBack() },
            modifier = Modifier.padding(padding),
        )
    }
}
