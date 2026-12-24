package app.locker.vault.ui.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.locker.vault.data.VaultType
import app.locker.vault.ui.screens.archive.ArchiveScreen
import app.locker.vault.ui.screens.collections.CollectionDetailScreen
import app.locker.vault.ui.screens.collections.CollectionsScreen
import app.locker.vault.ui.screens.camera.SecureCameraScreen
import app.locker.vault.ui.screens.detail.ItemDetailScreen
import app.locker.vault.ui.screens.editor.ImportScreen
import app.locker.vault.ui.screens.scanner.DocumentScannerScreen
import app.locker.vault.ui.screens.recorder.VoiceRecorderScreen
import app.locker.vault.ui.screens.editor.ImageEditorScreen
import app.locker.vault.ui.screens.editor.RedactPhotoScreen
import app.locker.vault.ui.screens.editor.TextEditorScreen
import app.locker.vault.ui.screens.editor.TransferQrScreen
import app.locker.vault.ui.screens.gallery.GalleryScreen
import app.locker.vault.ui.screens.home.HomeScreen
import app.locker.vault.ui.screens.legacy.LegacyScreen
import app.locker.vault.ui.screens.settings.AboutScreen
import app.locker.vault.ui.screens.settings.AccountScreen
import app.locker.vault.ui.screens.settings.AppearanceSettingsScreen
import app.locker.vault.ui.screens.settings.BackupScreen
import app.locker.vault.ui.screens.settings.CommunitySupportScreen
import app.locker.vault.ui.screens.settings.DiagnosticsScreen
import app.locker.vault.ui.screens.settings.GeneralSettingsScreen
import app.locker.vault.ui.screens.settings.ImportHubScreen
import app.locker.vault.ui.screens.settings.ImportNotesScreen
import app.locker.vault.ui.screens.settings.ImportPasswordsScreen
import app.locker.vault.ui.screens.settings.PasswordHealthScreen
import app.locker.vault.ui.screens.settings.RecoverySharesScreen
import app.locker.vault.ui.screens.settings.SecurityHubScreen
import app.locker.vault.ui.screens.settings.SecuritySection
import app.locker.vault.ui.screens.settings.SecuritySettingsScreen
import app.locker.vault.ui.screens.settings.SharingSettingsScreen
import app.locker.vault.ui.screens.settings.SettingsHubScreen
import app.locker.vault.ui.screens.settings.TagManagerScreen
import app.locker.vault.ui.screens.settings.ThemeEditorScreen
import app.locker.vault.ui.screens.settings.UpdaterScreen
import app.locker.vault.ui.screens.trash.TrashScreen
import app.locker.vault.ui.screens.viewer.DocumentViewerScreen
import app.locker.vault.ui.screens.viewer.PhotoViewerScreen
import app.locker.vault.ui.screens.viewer.PdfViewerScreen
import app.locker.vault.ui.screens.viewer.SlideshowScreen
import app.locker.vault.ui.screens.viewer.VideoPlayerScreen

@Composable
fun LockerNavHost() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Routes.HOME,
        enterTransition = {
            slideInHorizontally(tween(300)) { it / 7 } + fadeIn(tween(260))
        },
        exitTransition = {
            slideOutHorizontally(tween(260)) { -it / 12 } + fadeOut(tween(180))
        },
        popEnterTransition = {
            slideInHorizontally(tween(300)) { -it / 7 } + fadeIn(tween(240))
        },
        popExitTransition = {
            slideOutHorizontally(tween(260)) { it / 12 } + fadeOut(tween(180))
        }
    ) {
        composable(Routes.HOME) {
            HomeScreen(navController = navController)
        }
        composable(Routes.COLLECTIONS) {
            CollectionsScreen(
                onBack = { navController.popBackStack() },
                onOpenCollection = { id -> navController.navigate("collection/$id") }
            )
        }
        composable(
            route = "collection/{id}",
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            CollectionDetailScreen(
                collectionId = id,
                onBack = { navController.popBackStack() },
                onOpenItem = { itemId -> navController.navigate(Routes.item(itemId)) },
                onOpenCollection = { childId -> navController.navigate("collection/$childId") },
                onAdd = { kind ->
                    Routes.addDestination(kind, id)?.let { route -> navController.navigate(route) }
                },
                onOpenContacts = { navController.navigate(Routes.legacy(id)) }
            )
        }
        composable(Routes.TAGS) {
            TagManagerScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.TRASH) {
            TrashScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.ARCHIVE) {
            ArchiveScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.LEGACY_ROUTE,
            arguments = listOf(navArgument("collectionId") {
                type = NavType.StringType
                defaultValue = ""
            })
        ) { entry ->
            LegacyScreen(
                onBack = { navController.popBackStack() },
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(
            route = Routes.LEGACY_NEW_ROUTE,
            arguments = listOf(navArgument("collectionId") {
                type = NavType.StringType
                defaultValue = ""
            })
        ) { entry ->
            LegacyScreen(
                onBack = { navController.popBackStack() },
                openAddInitially = true,
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(
            route = Routes.LEGACY_IMPORT_ROUTE,
            arguments = listOf(navArgument("collectionId") {
                type = NavType.StringType
                defaultValue = ""
            })
        ) { entry ->
            LegacyScreen(
                onBack = { navController.popBackStack() },
                openImportInitially = true,
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(Routes.ACCOUNT) {
            AccountScreen(
                onBack = { navController.popBackStack() },
                onOpenSecurity = { navController.navigate(Routes.SECURITY) { launchSingleTop = true } },
                onOpenBackup = { navController.navigate(Routes.BACKUP) { launchSingleTop = true } }
            )
        }
        composable(Routes.SETTINGS) {
            SettingsHubScreen(
                onBack = { navController.popBackStack() },
                onOpenSecurity = { navController.navigate(Routes.SECURITY) { launchSingleTop = true } },
                onOpenAppearance = { navController.navigate(Routes.APPEARANCE) { launchSingleTop = true } },
                onOpenGeneral = { navController.navigate(Routes.GENERAL) { launchSingleTop = true } },
                onOpenBackup = { navController.navigate(Routes.BACKUP) { launchSingleTop = true } },
                onOpenAbout = { navController.navigate(Routes.ABOUT) { launchSingleTop = true } },
                onOpenPasswordHealth = { navController.navigate(Routes.PASSWORD_HEALTH) },
                onOpenImport = { navController.navigate(Routes.IMPORT) },
                onOpenImportPasswords = { navController.navigate(Routes.IMPORT_PASSWORDS) },
                onOpenImportNotes = { navController.navigate(Routes.IMPORT_NOTES) },
                onOpenRoute = { route -> navController.navigate(route) }
            )
        }
        composable(Routes.SECURITY) {
            SecurityHubScreen(
                onBack = { navController.popBackStack() },
                onOpenUnlock = { navController.navigate(Routes.SECURITY_UNLOCK) },
                onOpenPrivacy = { navController.navigate(Routes.SECURITY_PRIVACY) },
                onOpenDecoy = { navController.navigate(Routes.SECURITY_DECOY) },
                onOpenRecovery = { navController.navigate(Routes.SECURITY_RECOVERY) },
                onOpenAdvanced = { navController.navigate(Routes.SECURITY_ADVANCED) }
            )
        }
        composable(Routes.SECURITY_UNLOCK) {
            SecuritySettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenRecoveryShares = { navController.navigate(Routes.RECOVERY_SHARES) },
                section = SecuritySection.UNLOCK
            )
        }
        composable(Routes.SECURITY_PRIVACY) {
            SecuritySettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenRecoveryShares = { navController.navigate(Routes.RECOVERY_SHARES) },
                onOpenSharing = { navController.navigate(Routes.SECURITY_SHARING) },
                section = SecuritySection.PRIVACY
            )
        }
        composable(Routes.SECURITY_DECOY) {
            SecuritySettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenRecoveryShares = { navController.navigate(Routes.RECOVERY_SHARES) },
                section = SecuritySection.DECOY
            )
        }
        composable(Routes.SECURITY_RECOVERY) {
            SecuritySettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenRecoveryShares = { navController.navigate(Routes.RECOVERY_SHARES) },
                section = SecuritySection.RECOVERY
            )
        }
        composable(Routes.SECURITY_ADVANCED) {
            SecuritySettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenRecoveryShares = { navController.navigate(Routes.RECOVERY_SHARES) },
                section = SecuritySection.ADVANCED
            )
        }
        composable(Routes.RECOVERY_SHARES) {
            RecoverySharesScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.SECURITY_SHARING) {
            SharingSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.BACKUP) {
            BackupScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.PASSWORD_HEALTH) {
            PasswordHealthScreen(
                onBack = { navController.popBackStack() },
                onOpenItem = { navController.navigate(Routes.item(it.id)) }
            )
        }
        composable(
            route = Routes.IMPORT_ROUTE,
            arguments = listOf(navArgument("collectionId") {
                type = NavType.StringType
                defaultValue = ""
            })
        ) { entry ->
            ImportHubScreen(
                onBack = { navController.popBackStack() },
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(Routes.IMPORT_PASSWORDS) {
            ImportPasswordsScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.IMPORT_NOTES) {
            ImportNotesScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.APPEARANCE) {
            AppearanceSettingsScreen(
                onBack = { navController.popBackStack() },
                onOpenThemeEditor = { id -> navController.navigate(Routes.themeEditor(id)) }
            )
        }
        composable(
            route = Routes.THEME_EDITOR,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            ThemeEditorScreen(
                themeId = entry.arguments?.getString("id")?.takeIf { it != "new" },
                onBack = { navController.popBackStack() }
            )
        }
        composable(Routes.GENERAL) {
            GeneralSettingsScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.ABOUT) {
            AboutScreen(
                onBack = { navController.popBackStack() },
                onDiagnostics = { navController.navigate(Routes.DIAGNOSTICS) },
                onCommunitySupport = { navController.navigate(Routes.COMMUNITY_SUPPORT) },
                onUpdates = { navController.navigate(Routes.UPDATER) }
            )
        }
        composable(Routes.COMMUNITY_SUPPORT) {
            CommunitySupportScreen(onBack = { navController.popBackStack() })
        }
        composable(Routes.UPDATER) {
            UpdaterScreen(
                onBack = { navController.popBackStack() },
                onOpenBackup = {
                    navController.navigate(Routes.BACKUP) {
                        launchSingleTop = true
                    }
                }
            )
        }
        composable(Routes.DIAGNOSTICS) {
            DiagnosticsScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.IMPORT_PHOTO_ROUTE,
            arguments = listOf(navArgument("collectionId") {
                type = NavType.StringType
                defaultValue = ""
            })
        ) { entry ->
            ImportScreen(
                type = VaultType.PHOTO,
                onBack = { navController.popBackStack() },
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(
            route = Routes.IMPORT_FILE_ROUTE,
            arguments = listOf(navArgument("collectionId") {
                type = NavType.StringType
                defaultValue = ""
            })
        ) { entry ->
            ImportScreen(
                type = VaultType.FILE,
                onBack = { navController.popBackStack() },
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(Routes.CAMERA) {
            SecureCameraScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.RECORDER_ROUTE,
            arguments = listOf(navArgument("collectionId") {
                type = NavType.StringType
                defaultValue = ""
            })
        ) { entry ->
            VoiceRecorderScreen(
                onBack = { navController.popBackStack() },
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(
            route = Routes.SCANNER_ROUTE,
            arguments = listOf(navArgument("collectionId") {
                type = NavType.StringType
                defaultValue = ""
            })
        ) { entry ->
            DocumentScannerScreen(
                onBack = { navController.popBackStack() },
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(Routes.GALLERY) {
            GalleryScreen(
                onBack = { navController.popBackStack() },
                onImport = {
                    navController.navigate(Routes.IMPORT_PHOTO) { launchSingleTop = true }
                },
                onCamera = {
                    navController.navigate(Routes.CAMERA) { launchSingleTop = true }
                },
                onOpenVideo = { id ->
                    navController.navigate(Routes.video(id)) { launchSingleTop = true }
                },
                onOpenSlideshow = {
                    navController.navigate(Routes.SLIDESHOW) { launchSingleTop = true }
                }
            )
        }
        composable(Routes.SLIDESHOW) {
            SlideshowScreen(onBack = { navController.popBackStack() })
        }
        composable(
            route = Routes.NEW_ROUTE,
            arguments = listOf(
                navArgument("type") { type = NavType.StringType },
                navArgument("collectionId") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { entry ->
            val type = runCatching {
                VaultType.valueOf(entry.arguments?.getString("type").orEmpty())
            }.getOrDefault(VaultType.NOTE)
            TextEditorScreen(
                type = type,
                itemId = null,
                onBack = { navController.popBackStack() },
                initialCollectionId = entry.arguments?.getString("collectionId")
                    ?.takeIf { it.isNotBlank() }
            )
        }
        composable(
            route = Routes.EDIT,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            TextEditorScreen(
                type = VaultType.SECRET,
                itemId = entry.arguments?.getString("id"),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.ITEM,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            val id = entry.arguments?.getString("id").orEmpty()
            ItemDetailScreen(
                itemId = id,
                onBack = { navController.popBackStack() },
                onEdit = { navController.navigate(Routes.edit(it.id)) },
                onViewPhoto = { navController.navigate(Routes.viewer(it.id)) },
                onViewVideo = { navController.navigate(Routes.video(it.id)) },
                onViewPdf = { navController.navigate(Routes.pdf(it.id)) },
                onViewDocument = { navController.navigate(Routes.document(it.id)) },
                onEditImage = { navController.navigate(Routes.editImage(it.id)) },
                onRedactPhoto = { navController.navigate(Routes.redact(it.id)) },
                onTransferQr = { navController.navigate(Routes.transferQr(it.id)) },
                onOpenAttachment = { navController.navigate(Routes.item(it.id)) },
                onNavigateItem = { target ->
                    navController.navigate(Routes.item(target.id)) {
                        popUpTo(Routes.ITEM) { inclusive = true }
                    }
                }
            )
        }
        composable(
            route = Routes.DOCUMENT,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            DocumentViewerScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.VIDEO,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            VideoPlayerScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.PDF,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            PdfViewerScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.EDIT_IMAGE,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            ImageEditorScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.REDACT,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            RedactPhotoScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.TRANSFER_QR,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            TransferQrScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
        composable(
            route = Routes.VIEWER,
            arguments = listOf(navArgument("id") { type = NavType.StringType })
        ) { entry ->
            PhotoViewerScreen(
                itemId = entry.arguments?.getString("id").orEmpty(),
                onBack = { navController.popBackStack() }
            )
        }
    }
}

