package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.PointOfSale
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.data.local.PreferencesManager
import com.example.data.local.UserAppPreferences
import com.example.data.model.BarcodeFormatType
import com.example.data.model.MemberRole
import com.example.data.model.Store
import com.example.data.model.ThemePreference
import com.example.data.repository.AuthRepository
import com.example.ui.screens.AboutScreen
import com.example.ui.screens.AdminConsoleScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CheckoutScreen
import com.example.ui.screens.CustomersScreen
import com.example.ui.screens.EmptyStoreHubScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.InventoryScreen
import com.example.ui.screens.LayawaysScreen
import com.example.ui.screens.NotificationsScreen
import com.example.ui.screens.OnboardingWizardScreen
import com.example.ui.screens.PdfPreviewScreen
import com.example.ui.screens.ProductDetailScreen
import com.example.ui.screens.ProductFormScreen
import com.example.ui.screens.QuickSaleScreen
import com.example.ui.screens.ReceiptScreen
import com.example.ui.screens.ReportsScreen
import com.example.ui.screens.SaleDetailScreen
import com.example.ui.screens.SalesHistoryScreen
import com.example.ui.screens.ScannerPurpose
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TelegramBotScreen
import com.example.ui.theme.CobaltPrimary
import com.example.ui.theme.CyanAccent
import com.example.ui.theme.KobaltPOSTheme
import com.example.ui.theme.LocalKobaltColors
import com.example.ui.viewmodel.PosInventoryViewModel
import com.example.ui.viewmodel.StoreSessionViewModel
import com.example.util.KobaltImageLoader
import com.example.util.PdfReportGenerator
import com.example.util.StoreResetCategory
import com.example.util.WhatsAppReceiptHelper
import com.example.util.mergeProductCategories
import com.example.util.mergeVariantColors
import com.example.util.mergeVariantSizes
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object QuickSaleRoute
@Serializable object InventoryRoute
@Serializable object SettingsRoute
@Serializable data class ScannerRoute(val purpose: String = ScannerPurpose.GENERAL.name)
@Serializable data class ProductFormRoute(
    val productId: String? = null,
    val barcode: String? = null,
    val barcodeFormat: String? = null,
)
@Serializable data class ProductDetailRoute(val productId: String)
@Serializable object CheckoutRoute
@Serializable data class ReceiptRoute(val saleId: String)
@Serializable object SalesHistoryRoute
@Serializable data class SaleDetailRoute(val saleId: String)
@Serializable object LayawaysRoute
@Serializable object ReportsRoute
@Serializable object PdfPreviewRoute
@Serializable object NotificationsRoute
@Serializable object AdminConsoleRoute
@Serializable object CustomersRoute
@Serializable object TelegramBotRoute
@Serializable object AboutRoute

class MainActivity : ComponentActivity() {
    private var launchRouteState by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        KobaltImageLoader.install(applicationContext)
        launchRouteState = intent?.getStringExtra("launch_route")

        setContent {
            val prefsManager = remember { PreferencesManager(applicationContext) }
            val prefs by prefsManager.preferences.collectAsStateWithLifecycle(initialValue = UserAppPreferences())
            val authRepo = remember { AuthRepository(applicationContext) }
            val currentUser by authRepo.authStateFlow().collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

            KobaltPOSTheme(themePreference = prefs.theme) {
                if (currentUser == null) {
                    AuthFlowHost(authRepo = authRepo)
                } else {
                    val user = currentUser!!
                    key(user.uid) {
                        AuthenticatedKobaltApp(
                            uid = user.uid,
                            launchRoute = launchRouteState,
                            onConsumeLaunchRoute = { launchRouteState = null },
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        launchRouteState = intent.getStringExtra("launch_route")
    }
}

@Composable
private fun AuthFlowHost(authRepo: AuthRepository) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var isSigningIn by remember { mutableStateOf(false) }
    var authError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        authRepo.attemptAutoSignIn(
            context = context,
            credentialManager = credentialManager,
            scope = scope,
            onAuthSuccess = { isSigningIn = false },
            onUnauthenticated = { isSigningIn = false },
        )
    }

    AuthScreen(
        isSigningIn = isSigningIn,
        errorMessage = authError,
        onSignInWithGoogle = {
            authError = null
            isSigningIn = true
            authRepo.signInWithGoogleInteractive(
                context = context,
                credentialManager = credentialManager,
                scope = scope,
                onAuthSuccess = { isSigningIn = false },
                onAuthError = { msg ->
                    isSigningIn = false
                    authError = msg
                },
                onAuthCancelled = {
                    isSigningIn = false
                },
            )
        },
    )
}

@Composable
private fun AuthenticatedKobaltApp(
    uid: String,
    launchRoute: String?,
    onConsumeLaunchRoute: () -> Unit,
) {
    val context = LocalContext.current
    val application = context.applicationContext as android.app.Application

    val sessionVm: StoreSessionViewModel = viewModel(
        key = "session_$uid",
        factory = viewModelFactory {
            initializer { StoreSessionViewModel(application, uid) }
        },
    )
    val posVm: PosInventoryViewModel = viewModel(
        key = "pos_$uid",
        factory = viewModelFactory {
            initializer {
                PosInventoryViewModel(
                    application = application,
                    userId = uid,
                    activeStoreFlow = sessionVm.uiState.map { it.activeStore },
                    isOwnerOrAdminFlow = sessionVm.uiState.map { state ->
                        state.currentRole == MemberRole.OWNER ||
                            state.currentRole == MemberRole.ADMIN ||
                            state.activeStore?.ownerUid == uid
                    }.distinctUntilChanged(),
                )
            }
        },
    )

    val sessionState by sessionVm.uiState.collectAsStateWithLifecycle()
    val posState by posVm.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val availableCategories = remember(sessionState.preferences.customCategories, posState.products) {
        mergeProductCategories(
            customCategories = sessionState.preferences.customCategories,
            products = posState.products,
        )
    }
    val availableSizes = remember(sessionState.preferences.customSizes, posState.products) {
        mergeVariantSizes(
            customSizes = sessionState.preferences.customSizes,
            products = posState.products,
        )
    }
    val availableColors = remember(sessionState.preferences.customColors, posState.products) {
        mergeVariantColors(
            customColors = sessionState.preferences.customColors,
            products = posState.products,
        )
    }

    LaunchedEffect(
        sessionState.needsOnboarding,
        sessionState.feedbackMessage,
        sessionState.errorMessage,
        posState.feedbackMessage,
        posState.errorMessage,
    ) {
        if (sessionState.needsOnboarding) return@LaunchedEffect
        val msg = sessionState.errorMessage
            ?: posState.errorMessage
            ?: sessionState.feedbackMessage
            ?: posState.feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            sessionVm.clearMessages()
            posVm.clearMessages()
        }
    }

    var scanningJoinInEmptyState by remember { mutableStateOf(false) }
    var scannedJoinCodeEmpty by remember { mutableStateOf<String?>(null) }

    val activeStore = sessionState.activeStore
    if (activeStore == null) {
        if (sessionState.isLoadingStore) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(MaterialTheme.colorScheme.background)
                    .statusBarsPadding(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    CircularProgressIndicator(color = CyanAccent)
                    Text(
                        text = "Inicializando tu tienda kobaltPOS…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (!sessionState.errorMessage.isNullOrBlank()) {
                        Text(
                            text = sessionState.errorMessage!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                }
            }
        } else if (scanningJoinInEmptyState) {
            ScannerScreen(
                store = Store(),
                products = emptyList(),
                purpose = ScannerPurpose.STORE_JOIN,
                onClose = { scanningJoinInEmptyState = false },
                onRegisterNewProduct = { _, _ -> },
                onOpenExistingProduct = {},
                onAddProductToCart = {},
                onJoinStoreScanned = { code ->
                    scanningJoinInEmptyState = false
                    scannedJoinCodeEmpty = code
                    sessionVm.joinStoreByCode(code)
                },
                onBarcodeCapturedForForm = { _, _ -> },
            )
        } else {
            EmptyStoreHubScreen(
                userDisplayName = sessionState.user?.displayName ?: "Emprendedor",
                isBusy = sessionState.isBusy,
                errorMessage = sessionState.errorMessage,
                prefilledJoinCode = scannedJoinCodeEmpty,
                onCreateStore = { name, currency, rate, tax ->
                    sessionVm.createStore(
                        name = name,
                        primaryCurrency = currency,
                        exchangeRateBsPerUsd = rate,
                        taxRatePercent = tax,
                    )
                },
                onJoinStoreByCode = { code -> sessionVm.joinStoreByCode(code) },
                onOpenQrScannerForJoin = { scanningJoinInEmptyState = true },
                onSignOut = { sessionVm.signOut(context) },
                onClearError = { sessionVm.clearMessages() },
            )
        }
        return
    }

    // Onboarding wizard gate on first sign-in (with embedded QR scanner for joining existing store)
    var scanningJoinInOnboarding by remember { mutableStateOf(false) }
    var scannedJoinCode by remember { mutableStateOf<String?>(null) }

    if (sessionState.needsOnboarding) {
        if (scanningJoinInOnboarding) {
            ScannerScreen(
                store = activeStore,
                products = emptyList(),
                purpose = ScannerPurpose.STORE_JOIN,
                onClose = { scanningJoinInOnboarding = false },
                onRegisterNewProduct = { _, _ -> },
                onOpenExistingProduct = {},
                onAddProductToCart = {},
                onJoinStoreScanned = { code ->
                    scanningJoinInOnboarding = false
                    scannedJoinCode = code
                    sessionVm.joinStoreByCode(code)
                },
                onBarcodeCapturedForForm = { _, _ -> },
            )
        } else {
            OnboardingWizardScreen(
                store = activeStore,
                userDisplayName = sessionState.user?.displayName ?: "Emprendedor",
                isBusy = sessionState.isBusy,
                errorMessage = sessionState.errorMessage,
                prefilledJoinCode = scannedJoinCode,
                onSaveStoreConfig = { name, currency, rate, tax, onDone ->
                    sessionVm.updateStoreConfiguration(
                        name = name,
                        primaryCurrency = currency,
                        exchangeRateBsPerUsd = rate,
                        taxRatePercent = tax,
                        lowStockThreshold = activeStore.lowStockDefaultThreshold,
                        autoBackupEnabled = activeStore.autoBackupEnabled,
                        onComplete = onDone,
                    )
                },
                onJoinStoreByCode = { code -> sessionVm.joinStoreByCode(code) },
                onOpenQrScannerForJoin = { scanningJoinInOnboarding = true },
                onFinishOnboarding = { sessionVm.completeOnboarding() },
                onClearError = { sessionVm.clearMessages() },
            )
        }
        return
    }

    val isOwnerOrAdmin = sessionState.currentRole == MemberRole.OWNER ||
        sessionState.currentRole == MemberRole.ADMIN ||
        activeStore.ownerUid == uid
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination

    // Handle widget deep-links
    LaunchedEffect(launchRoute) {
        when (launchRoute) {
            "scanner" -> {
                navController.navigate(ScannerRoute(ScannerPurpose.GENERAL.name))
                onConsumeLaunchRoute()
            }
            "quick_sale" -> {
                navController.navigate(QuickSaleRoute) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
                onConsumeLaunchRoute()
            }
        }
    }

    val showTopLevelNav = currentDestination?.let { dest ->
        dest.hasRoute<HomeRoute>() ||
            dest.hasRoute<QuickSaleRoute>() ||
            dest.hasRoute<InventoryRoute>() ||
            dest.hasRoute<SettingsRoute>()
    } ?: true

    fun navigateTopTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (showTopLevelNav && !useRail) {
                    KobaltBottomNavBar(
                        isHome = currentDestination?.hasRoute<HomeRoute>() == true,
                        isSales = currentDestination?.hasRoute<QuickSaleRoute>() == true,
                        isInventory = currentDestination?.hasRoute<InventoryRoute>() == true,
                        isSettings = currentDestination?.hasRoute<SettingsRoute>() == true,
                        cartBadge = posState.cartCount,
                        onHome = { navigateTopTab(HomeRoute) },
                        onSales = { navigateTopTab(QuickSaleRoute) },
                        onScan = { navController.navigate(ScannerRoute(ScannerPurpose.GENERAL.name)) },
                        onInventory = { navigateTopTab(InventoryRoute) },
                        onSettings = { navigateTopTab(SettingsRoute) },
                    )
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (showTopLevelNav && useRail) {
                    KobaltSideNavigationRail(
                        isHome = currentDestination?.hasRoute<HomeRoute>() == true,
                        isSales = currentDestination?.hasRoute<QuickSaleRoute>() == true,
                        isInventory = currentDestination?.hasRoute<InventoryRoute>() == true,
                        isSettings = currentDestination?.hasRoute<SettingsRoute>() == true,
                        onHome = { navigateTopTab(HomeRoute) },
                        onSales = { navigateTopTab(QuickSaleRoute) },
                        onScan = { navController.navigate(ScannerRoute(ScannerPurpose.GENERAL.name)) },
                        onInventory = { navigateTopTab(InventoryRoute) },
                        onSettings = { navigateTopTab(SettingsRoute) },
                    )
                }

                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    NavHost(
                        navController = navController,
                        startDestination = HomeRoute,
                    ) {
                        composable<HomeRoute> {
                            HomeScreen(
                                store = activeStore,
                                permissions = sessionState.activePermissions,
                                isOwnerOrAdmin = isOwnerOrAdmin,
                                products = posState.products,
                                sales = posState.sales,
                                openLayawaysCount = posState.openLayawaysCount,
                                unreadNotifications = posState.unreadNotificationsCount,
                                syncState = posState.syncState,
                                enabledWidgetIds = sessionState.preferences.enabledWidgetsOrder,
                                onUpdateWidgets = { sessionVm.setWidgetsOrder(it) },
                                onNavigateQuickSale = { navigateTopTab(QuickSaleRoute) },
                                onNavigateScanner = { navController.navigate(ScannerRoute(ScannerPurpose.GENERAL.name)) },
                                onNavigateNewProduct = { navController.navigate(ProductFormRoute()) },
                                onNavigateReports = { navController.navigate(ReportsRoute) },
                                onNavigateLayaways = {
                                    if (isOwnerOrAdmin) navController.navigate(LayawaysRoute)
                                },
                                onNavigateNotifications = { navController.navigate(NotificationsRoute) },
                                onNavigateInventory = { navigateTopTab(InventoryRoute) },
                                onNavigateSaleDetail = { saleId -> navController.navigate(SaleDetailRoute(saleId)) },
                                onNavigateProductDetail = { prodId -> navController.navigate(ProductDetailRoute(prodId)) },
                                onNavigateAbout = { navController.navigate(AboutRoute) },
                            )
                        }

                        composable<QuickSaleRoute> {
                            val (_, _, cartTotalUsd) = posVm.computeCartTotals(activeStore)
                            QuickSaleScreen(
                                store = activeStore,
                                permissions = sessionState.activePermissions,
                                products = posState.products,
                                customers = posState.customers,
                                cartItems = posState.cartItems,
                                selectedCustomer = posState.selectedCustomer,
                                cartTotalUsd = cartTotalUsd,
                                isBusy = posState.isBusy,
                                availableCategories = availableCategories,
                                isPhotoSyncPending = { posState.isPhotoSyncPending(it) },
                                photoSyncError = { posState.photoSyncError(it) },
                                onAddToCart = { product, variant -> posVm.addToCart(product, variant) },
                                onUpdateCartQty = { key, delta -> posVm.updateCartItemQuantity(key, delta) },
                                onRemoveCartItem = { key -> posVm.removeCartItem(key) },
                                onClearCart = { posVm.clearCart() },
                                onSelectCustomer = { posVm.selectCustomer(it) },
                                onCreateCustomer = { name, phone, email, taxId, vip ->
                                    posVm.createCustomer(activeStore, name, phone, email, taxId, vip) {}
                                },
                                onOpenScanner = { navController.navigate(ScannerRoute(ScannerPurpose.GENERAL.name)) },
                                onOpenHistory = { navController.navigate(SalesHistoryRoute) },
                                onOpenReports = { navController.navigate(ReportsRoute) },
                                onProceedToCheckout = { navController.navigate(CheckoutRoute) },
                                onManageCustomers = { navController.navigate(CustomersRoute) },
                            )
                        }

                        composable<InventoryRoute> {
                            InventoryScreen(
                                store = activeStore,
                                permissions = sessionState.activePermissions,
                                products = posState.products,
                                unreadNotifications = posState.unreadNotificationsCount,
                                availableCategories = availableCategories,
                                isPhotoSyncPending = { posState.isPhotoSyncPending(it) },
                                photoSyncError = { posState.photoSyncError(it) },
                                onNavigateNotifications = { navController.navigate(NotificationsRoute) },
                                onNavigateNewProduct = { navController.navigate(ProductFormRoute()) },
                                onNavigateScanner = { navController.navigate(ScannerRoute(ScannerPurpose.GENERAL.name)) },
                                onSelectProduct = { prod -> navController.navigate(ProductDetailRoute(prod.id)) },
                            )
                        }

                        composable<SettingsRoute> {
                            SettingsScreen(
                                user = sessionState.user,
                                store = activeStore,
                                stores = sessionState.stores,
                                members = sessionState.members,
                                currentRole = sessionState.currentRole,
                                permissions = sessionState.activePermissions,
                                themePreference = sessionState.preferences.theme,
                                lowStockAlertsEnabled = sessionState.preferences.lowStockAlertsEnabled,
                                lastSyncAtMillis = sessionState.preferences.lastSyncAtMillis,
                                lastBackupAtMillis = sessionState.preferences.lastBackupAtMillis,
                                syncState = posState.syncState,
                                unreadNotifications = posState.unreadNotificationsCount,
                                isBusy = sessionState.isBusy || posState.isBusy,
                                onNavigateNotifications = { navController.navigate(NotificationsRoute) },
                                onOpenAdminConsole = { navController.navigate(AdminConsoleRoute) },
                                onOpenAbout = { navController.navigate(AboutRoute) },
                                customersCount = posState.customers.size,
                                onOpenCustomers = { navController.navigate(CustomersRoute) },
                                telegramPendingCount = posState.pendingTelegramOrdersCount,
                                telegramEnabled = posState.telegramConfig?.enabled == true,
                                onOpenTelegramBot = { navController.navigate(TelegramBotRoute) },
                                onThemeChange = { sessionVm.setThemePreference(it) },
                                onLowStockAlertsChange = { sessionVm.setLowStockAlertsEnabled(it) },
                                onUpdateStoreConfig = { name, cur, rate, tax, minStock, autoBackup ->
                                    sessionVm.updateStoreConfiguration(name, cur, rate, tax, minStock, autoBackup)
                                },
                                onJoinStoreByCode = { code -> sessionVm.joinStoreByCode(code) },
                                onCreateStore = { name, cur, rate, tax ->
                                    sessionVm.createStore(name, cur, rate, tax)
                                },
                                onDeleteStore = { target ->
                                    sessionVm.deleteStore(target)
                                },
                                onLeaveStore = { target ->
                                    sessionVm.leaveStore(target)
                                },
                                onOpenScannerForJoin = { navController.navigate(ScannerRoute(ScannerPurpose.STORE_JOIN.name)) },
                                onSwitchStore = { sessionVm.switchActiveStore(it) },
                                onForceSync = { sessionVm.forceSync() },
                                onExportEncryptedBackup = {
                                    posVm.createEncryptedBackup(activeStore) { file ->
                                        if (file != null) {
                                            PdfReportGenerator.shareFileIntent(
                                                context = context,
                                                file = file,
                                                mimeType = "application/octet-stream",
                                                chooserTitle = "Exportar respaldo cifrado AES-256",
                                            )
                                        }
                                    }
                                },
                                resetCounts = mapOf(
                                    StoreResetCategory.PRODUCTS to posState.products.size,
                                    StoreResetCategory.CUSTOMERS to posState.customers.size,
                                    StoreResetCategory.SALES to posState.sales.size,
                                    StoreResetCategory.LAYAWAYS to posState.layaways.size,
                                    StoreResetCategory.COUPONS to posState.coupons.size,
                                    StoreResetCategory.NOTIFICATIONS to posState.notifications.size,
                                ),
                                onResetStoreData = { categories, onProgress, onError, onSuccess ->
                                    posVm.resetStoreData(
                                        store = activeStore,
                                        categories = categories,
                                        onProgress = onProgress,
                                        onError = onError,
                                        onSuccess = { onSuccess() },
                                    )
                                },
                                onFeedback = { /* handled via snackbar */ },
                            )
                        }

                        composable<ScannerRoute> { entry ->
                            val args = entry.toRoute<ScannerRoute>()
                            val purpose = ScannerPurpose.entries.firstOrNull { it.name == args.purpose } ?: ScannerPurpose.GENERAL
                            ScannerScreen(
                                store = activeStore,
                                products = posState.products,
                                purpose = purpose,
                                onClose = { navController.popBackStack() },
                                onRegisterNewProduct = { barcode, fmt ->
                                    navController.popBackStack()
                                    navController.navigate(
                                        ProductFormRoute(
                                            productId = null,
                                            barcode = barcode,
                                            barcodeFormat = fmt.name,
                                        )
                                    )
                                },
                                onOpenExistingProduct = { prod ->
                                    navController.popBackStack()
                                    navController.navigate(ProductDetailRoute(prod.id))
                                },
                                onAddProductToCart = { prod ->
                                    posVm.addToCart(prod)
                                    navController.popBackStack()
                                    navigateTopTab(QuickSaleRoute)
                                },
                                onJoinStoreScanned = { code ->
                                    sessionVm.joinStoreByCode(code) {
                                        navController.popBackStack()
                                    }
                                },
                                onBarcodeCapturedForForm = { barcode, fmt ->
                                    navController.previousBackStackEntry?.savedStateHandle?.set("captured_barcode", barcode)
                                    navController.previousBackStackEntry?.savedStateHandle?.set("captured_format", fmt.name)
                                    navController.popBackStack()
                                },
                            )
                        }

                        composable<ProductFormRoute> { entry ->
                            val args = entry.toRoute<ProductFormRoute>()
                            val existing = args.productId?.let { id -> posState.products.firstOrNull { it.id == id } }
                            val capturedBarcode by entry.savedStateHandle
                                .getStateFlow<String?>("captured_barcode", null)
                                .collectAsStateWithLifecycle()
                            val capturedFormat by entry.savedStateHandle
                                .getStateFlow<String?>("captured_format", null)
                                .collectAsStateWithLifecycle()

                            val resolvedFormat = (capturedFormat ?: args.barcodeFormat)?.let { raw ->
                                BarcodeFormatType.entries.firstOrNull { it.name == raw }
                            }

                            var hasExitedForm by remember(entry.id) { mutableStateOf(false) }

                            ProductFormScreen(
                                store = activeStore,
                                existingProduct = existing,
                                prefilledBarcode = capturedBarcode ?: args.barcode,
                                prefilledFormat = resolvedFormat,
                                isBusy = posState.isBusy,
                                isOwnerOrAdmin = isOwnerOrAdmin,
                                availableCategories = availableCategories,
                                availableSizes = availableSizes,
                                availableColors = availableColors,
                                photoSyncPending = existing?.id?.let { posState.isPhotoSyncPending(it) } ?: false,
                                photoSyncError = existing?.id?.let { posState.photoSyncError(it) },
                                onRetryPhotoUpload = {
                                    existing?.id?.let { prodId -> posVm.retryPhotoUpload(activeStore.id, prodId) }
                                },
                                videoSyncPending = existing?.id?.let { posState.isVideoSyncPending(it) } ?: false,
                                videoSyncError = existing?.id?.let { posState.videoSyncError(it) },
                                onRetryVideoUpload = {
                                    existing?.id?.let { prodId -> posVm.retryVideoUpload(activeStore.id, prodId) }
                                },
                                onAddCustomCategory = { sessionVm.addCustomCategory(it) },
                                onAddCustomSize = { sessionVm.addCustomSize(it) },
                                onAddCustomColor = { sessionVm.addCustomColor(it) },
                                onBack = {
                                    if (!hasExitedForm && navController.currentBackStackEntry?.destination?.hasRoute<ProductFormRoute>() == true) {
                                        hasExitedForm = true
                                        navController.popBackStack()
                                    }
                                },
                                onOpenBarcodeScanner = {
                                    navController.navigate(ScannerRoute(ScannerPurpose.FILL_PRODUCT_BARCODE.name))
                                },
                                onSaveProduct = { prod ->
                                    if (!hasExitedForm) {
                                        val previousRemotePhoto = existing?.resolvedCoverPhotoUri()?.takeIf {
                                            com.example.util.ProductImageProcessor.isRemoteHttpUrl(it)
                                        }
                                        val hadPreviousRemote = existing?.resolvedPhotoUris()?.any {
                                            com.example.util.ProductImageProcessor.isRemoteHttpUrl(it)
                                        } == true
                                        val hadPreviousRemoteVideos = existing?.resolvedVideos()?.any {
                                            com.example.util.ProductVideoProcessor.isRemoteHttpUrl(it.url)
                                        } == true
                                        posVm.saveProduct(
                                            store = activeStore,
                                            existingProductId = args.productId,
                                            product = prod,
                                            previousRemotePhotoUrl = previousRemotePhoto,
                                            hadPreviousRemotePhotos = hadPreviousRemote,
                                            hadPreviousRemoteVideos = hadPreviousRemoteVideos,
                                            includeCostField = isOwnerOrAdmin,
                                            includeDiscountFields = isOwnerOrAdmin,
                                        ) {
                                            if (!hasExitedForm) {
                                                hasExitedForm = true
                                                if (navController.currentBackStackEntry?.destination?.hasRoute<ProductFormRoute>() == true) {
                                                    navController.popBackStack()
                                                }
                                            }
                                        }
                                    }
                                },
                            )
                        }

                        composable<ProductDetailRoute> { entry ->
                            val args = entry.toRoute<ProductDetailRoute>()
                            val product = posState.products.firstOrNull { it.id == args.productId }
                            if (product != null) {
                                ProductDetailScreen(
                                    store = activeStore,
                                    product = product,
                                    permissions = sessionState.activePermissions,
                                    isOwnerOrAdmin = isOwnerOrAdmin,
                                    isPhotoSyncPending = posState.isPhotoSyncPending(product.id),
                                    photoSyncError = posState.photoSyncError(product.id),
                                    onRetryPhotoUpload = { posVm.retryPhotoUpload(activeStore.id, product.id) },
                                    isVideoSyncPending = posState.isVideoSyncPending(product.id),
                                    videoSyncError = posState.videoSyncError(product.id),
                                    onRetryVideoUpload = { posVm.retryVideoUpload(activeStore.id, product.id) },
                                    onBack = { navController.popBackStack() },
                                    onEditProduct = { navController.navigate(ProductFormRoute(productId = product.id)) },
                                    onAdjustStock = { variantId, delta -> posVm.adjustStock(activeStore, product, variantId, delta) },
                                    onAddToCart = { variant ->
                                        posVm.addToCart(product, variant)
                                        navigateTopTab(QuickSaleRoute)
                                    },
                                    onDeleteProduct = {
                                        posVm.deleteProduct(activeStore.id, product.id) {
                                            navController.popBackStack()
                                        }
                                    },
                                )
                            } else {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            }
                        }

                        composable<CheckoutRoute> {
                            val pricing = posVm.computeCartPricing(activeStore)
                            val cashierName = sessionState.user?.displayName
                                ?: sessionState.user?.email?.substringBefore("@")
                                ?: "Cajero"

                            CheckoutScreen(
                                store = activeStore,
                                cartItems = posState.cartItems,
                                customers = posState.customers,
                                selectedCustomer = posState.selectedCustomer,
                                subtotalUsd = pricing.subtotalExclTaxUsd,
                                taxUsd = pricing.taxUsd,
                                productDiscountSavingsUsd = pricing.productDiscountSavingsUsd,
                                discountedItemsCount = pricing.discountedItemsCount,
                                eligibleItemsCount = pricing.eligibleItemsCount,
                                discountType = posState.discountType,
                                discountInputValue = posState.discountInputValue,
                                discountUsd = pricing.discountUsd,
                                totalUsd = pricing.totalUsd,
                                appliedCoupon = posState.appliedCoupon,
                                couponError = posState.couponError,
                                couponNotice = posState.couponNotice,
                                isOwnerOrAdmin = isOwnerOrAdmin,
                                isBusy = posState.isBusy,
                                onBack = { navController.popBackStack() },
                                onSelectCustomer = { posVm.selectCustomer(it) },
                                onCreateCustomer = { name, phone, email, taxId, vip ->
                                    posVm.createCustomer(activeStore, name, phone, email, taxId, vip) {}
                                },
                                onSetDiscount = { type, value ->
                                    if (isOwnerOrAdmin) {
                                        posVm.setDiscountConfig(type, value, activeStore)
                                    }
                                },
                                onApplyCoupon = { code ->
                                    posVm.applyCouponCode(code, activeStore)
                                },
                                onClearCoupon = {
                                    posVm.clearCoupon()
                                },
                                onConfirmPayment = { method, tendered, ref, splits ->
                                    posVm.completeSale(
                                        store = activeStore,
                                        cashierName = cashierName,
                                        paymentMethod = method,
                                        amountTenderedStoreCurrency = tendered,
                                        paymentReference = ref,
                                        paymentSplits = splits,
                                        lowStockAlertsEnabled = sessionState.preferences.lowStockAlertsEnabled,
                                    ) { completed ->
                                        navController.popBackStack()
                                        navController.navigate(ReceiptRoute(completed.id))
                                    }
                                },
                                onCreateLayaway = { method, initialAmount, ref, splits, dueMillis ->
                                    if (isOwnerOrAdmin) {
                                        posVm.createLayaway(
                                            store = activeStore,
                                            createdByName = cashierName,
                                            paymentMethod = method,
                                            initialAmountStoreCurrency = initialAmount,
                                            paymentReference = ref,
                                            paymentSplits = splits,
                                            dueDateMillis = dueMillis,
                                            lowStockAlertsEnabled = sessionState.preferences.lowStockAlertsEnabled,
                                        ) {
                                            navController.popBackStack()
                                            navController.navigate(LayawaysRoute)
                                        }
                                    }
                                },
                                onManageCustomers = { navController.navigate(CustomersRoute) },
                            )
                        }

                        composable<ReceiptRoute> { entry ->
                            val args = entry.toRoute<ReceiptRoute>()
                            val sale = posState.sales.firstOrNull { it.id == args.saleId } ?: posState.lastCompletedSale
                            if (sale != null) {
                                ReceiptScreen(
                                    store = activeStore,
                                    sale = sale,
                                    isBusy = posState.isBusy,
                                    onBackToQuickSale = { navController.popBackStack() },
                                    onSharePdfReceipt = { targetSale ->
                                        posVm.exportReceiptPdf(activeStore, targetSale) {
                                            navController.navigate(PdfPreviewRoute)
                                        }
                                    },
                                    onShareWhatsApp = { targetSale ->
                                        posVm.exportReceiptPdf(activeStore, targetSale) { pdfFile ->
                                            val phone = posState.customers.firstOrNull { it.id == targetSale.customerId }?.phone
                                            val ok = WhatsAppReceiptHelper.sharePdfToWhatsApp(
                                                context = context,
                                                pdfFile = pdfFile,
                                                greetingText = WhatsAppReceiptHelper.buildSaleGreetingText(activeStore, targetSale),
                                                chooserTitle = "Enviar recibo por WhatsApp",
                                                customerPhone = phone,
                                            )
                                            if (!ok) {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "No se encontró una app compatible para compartir",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    },
                                )
                            }
                        }

                        composable<SalesHistoryRoute> {
                            SalesHistoryScreen(
                                store = activeStore,
                                sales = posState.sales,
                                isOwnerOrAdmin = isOwnerOrAdmin,
                                openLayawaysCount = posState.openLayawaysCount,
                                onOpenLayaways = {
                                    if (isOwnerOrAdmin) navController.navigate(LayawaysRoute)
                                },
                                onBack = { navController.popBackStack() },
                                onSelectSale = { s -> navController.navigate(SaleDetailRoute(s.id)) },
                            )
                        }

                        composable<SaleDetailRoute> { entry ->
                            val args = entry.toRoute<SaleDetailRoute>()
                            val sale = posState.sales.firstOrNull { it.id == args.saleId }
                            if (sale != null) {
                                SaleDetailScreen(
                                    store = activeStore,
                                    sale = sale,
                                    isBusy = posState.isBusy,
                                    onBack = { navController.popBackStack() },
                                    onExportPdf = { s ->
                                        posVm.exportReceiptPdf(activeStore, s) {
                                            navController.navigate(PdfPreviewRoute)
                                        }
                                    },
                                    onShareWhatsApp = { s ->
                                        posVm.exportReceiptPdf(activeStore, s) { pdfFile ->
                                            val phone = posState.customers.firstOrNull { it.id == s.customerId }?.phone
                                            val ok = WhatsAppReceiptHelper.sharePdfToWhatsApp(
                                                context = context,
                                                pdfFile = pdfFile,
                                                greetingText = WhatsAppReceiptHelper.buildSaleGreetingText(activeStore, s),
                                                chooserTitle = "Enviar recibo por WhatsApp",
                                                customerPhone = phone,
                                            )
                                            if (!ok) {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "No se encontró una app compatible para compartir",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    },
                                    onVoidSale = { s ->
                                        posVm.voidSale(activeStore, s) {
                                            navController.popBackStack()
                                        }
                                    },
                                )
                            }
                        }

                        composable<LayawaysRoute> {
                            if (isOwnerOrAdmin) {
                                val operatorName = sessionState.user?.displayName
                                    ?: sessionState.user?.email?.substringBefore("@")
                                    ?: "Administrador"
                                LayawaysScreen(
                                    store = activeStore,
                                    layaways = posState.layaways,
                                    isBusy = posState.isBusy,
                                    onBack = { navController.popBackStack() },
                                    onAddPayment = { layaway, method, amountStore, ref, splits ->
                                        posVm.addLayawayPayment(
                                            store = activeStore,
                                            layaway = layaway,
                                            collectedByName = operatorName,
                                            paymentMethod = method,
                                            singleAmountStoreCurrency = amountStore,
                                            reference = ref,
                                            paymentSplits = splits,
                                        )
                                    },
                                    onCancelLayaway = { layaway ->
                                        posVm.cancelLayaway(activeStore, layaway)
                                    },
                                    onShareWhatsApp = { layaway ->
                                        posVm.exportLayawayPdf(activeStore, layaway) { pdfFile ->
                                            val phone = layaway.customerPhone
                                                ?: posState.customers.firstOrNull { it.id == layaway.customerId }?.phone
                                            val ok = WhatsAppReceiptHelper.sharePdfToWhatsApp(
                                                context = context,
                                                pdfFile = pdfFile,
                                                greetingText = WhatsAppReceiptHelper.buildLayawayGreetingText(activeStore, layaway),
                                                chooserTitle = "Enviar comprobante por WhatsApp",
                                                customerPhone = phone,
                                            )
                                            if (!ok) {
                                                android.widget.Toast.makeText(
                                                    context,
                                                    "No se encontró una app compatible para compartir",
                                                    android.widget.Toast.LENGTH_SHORT,
                                                ).show()
                                            }
                                        }
                                    },
                                    onOpenLinkedSale = { saleId ->
                                        navController.navigate(SaleDetailRoute(saleId))
                                    },
                                )
                            } else {
                                LaunchedEffect(Unit) { navController.popBackStack() }
                            }
                        }

                        composable<ReportsRoute> {
                            ReportsScreen(
                                store = activeStore,
                                permissions = sessionState.activePermissions,
                                isOwnerOrAdmin = isOwnerOrAdmin,
                                isBusy = posState.isBusy,
                                buildReport = { year, month -> posVm.buildMonthlyReport(year, month, activeStore) },
                                onBack = { navController.popBackStack() },
                                onExportMonthlyPdf = { year, month ->
                                    posVm.exportMonthlyPdf(
                                        store = activeStore,
                                        year = year,
                                        monthZeroBased = month,
                                        includeProfitability = isOwnerOrAdmin,
                                    ) {
                                        navController.navigate(PdfPreviewRoute)
                                    }
                                },
                            )
                        }

                        composable<PdfPreviewRoute> {
                            PdfPreviewScreen(
                                store = activeStore,
                                pdfFile = posState.generatedPdfFile,
                                title = posState.generatedPdfTitle ?: "Vista previa PDF",
                                onBack = { navController.popBackStack() },
                                onFeedback = { msg ->
                                    // Trigger transient feedback via Toast/Snackbar
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                },
                            )
                        }

                        composable<NotificationsRoute> {
                            NotificationsScreen(
                                store = activeStore,
                                notifications = posState.notifications,
                                products = posState.products,
                                syncState = posState.syncState,
                                onBack = { navController.popBackStack() },
                                onMarkAllRead = { posVm.markAllNotificationsRead(activeStore.id) },
                                onMarkOneRead = { notifId -> posVm.markNotificationRead(activeStore.id, notifId) },
                                onRestockProduct = { prod, variantId ->
                                    posVm.adjustStock(activeStore, prod, variantId, 5)
                                },
                                onOpenProductDetail = { prodId -> navController.navigate(ProductDetailRoute(prodId)) },
                            )
                        }

                        composable<AdminConsoleRoute> {
                            val canManage = sessionState.activePermissions.canManageUsers ||
                                sessionState.currentRole == MemberRole.OWNER
                            AdminConsoleScreen(
                                store = activeStore,
                                currentUserUid = uid,
                                members = sessionState.members,
                                coupons = posState.coupons,
                                canEditPermissions = canManage,
                                isBusy = sessionState.isBusy || posState.isBusy,
                                onBack = { navController.popBackStack() },
                                onUpdateMemberAccess = { memberUid, role, status, perms ->
                                    sessionVm.updateMemberAccess(memberUid, role, status, perms)
                                },
                                onRemoveMember = { member ->
                                    sessionVm.removeMember(activeStore, member)
                                },
                                onLeaveStore = {
                                    sessionVm.leaveStore(activeStore) {
                                        navController.popBackStack()
                                    }
                                },
                                onSaveCoupon = { existing, code, percent, active, maxUses, maxPerUser, expiresAt, onSaved ->
                                    posVm.saveCoupon(
                                        store = activeStore,
                                        existingCoupon = existing,
                                        code = code,
                                        discountPercent = percent,
                                        active = active,
                                        maxUses = maxUses,
                                        maxUsesPerUser = maxPerUser,
                                        expiresAtMillis = expiresAt,
                                        onSaved = onSaved,
                                    )
                                },
                                onToggleCouponActive = { coupon, active ->
                                    posVm.toggleCouponActive(activeStore, coupon, active)
                                },
                                onDeleteCoupon = { coupon ->
                                    posVm.deleteCoupon(activeStore, coupon)
                                },
                                resetCounts = mapOf(
                                    StoreResetCategory.PRODUCTS to posState.products.size,
                                    StoreResetCategory.CUSTOMERS to posState.customers.size,
                                    StoreResetCategory.SALES to posState.sales.size,
                                    StoreResetCategory.LAYAWAYS to posState.layaways.size,
                                    StoreResetCategory.COUPONS to posState.coupons.size,
                                    StoreResetCategory.NOTIFICATIONS to posState.notifications.size,
                                ),
                                telegramPendingCount = posState.pendingTelegramOrdersCount,
                                onOpenTelegramBot = { navController.navigate(TelegramBotRoute) },
                                onExportEncryptedBackup = {
                                    posVm.createEncryptedBackup(activeStore) { file ->
                                        if (file != null) {
                                            PdfReportGenerator.shareFileIntent(
                                                context = context,
                                                file = file,
                                                mimeType = "application/octet-stream",
                                                chooserTitle = "Exportar respaldo cifrado AES-256",
                                            )
                                        }
                                    }
                                },
                                onResetStoreData = { categories, onProgress, onError, onSuccess ->
                                    posVm.resetStoreData(
                                        store = activeStore,
                                        categories = categories,
                                        onProgress = onProgress,
                                        onError = onError,
                                        onSuccess = { onSuccess() },
                                    )
                                },
                            )
                        }

                        composable<TelegramBotRoute> {
                            val tgScope = rememberCoroutineScope()
                            val isStoreOwner = activeStore.ownerUid == sessionState.user?.uid
                            val reviewerDisplayName = sessionState.user?.displayName
                                ?: sessionState.user?.email?.substringBefore("@")
                                ?: sessionState.currentRole.label
                            TelegramBotScreen(
                                store = activeStore,
                                config = posState.telegramConfig,
                                botSecret = posState.telegramBotSecret,
                                orders = posState.telegramOrders,
                                isOwner = isStoreOwner,
                                canEditConfig = sessionState.currentRole == MemberRole.OWNER ||
                                    sessionState.currentRole == MemberRole.ADMIN,
                                isBusy = posState.isBusy,
                                onBack = { navController.popBackStack() },
                                onSaveConfig = { cfg ->
                                    posVm.saveTelegramConfig(activeStore, cfg)
                                },
                                onSaveBotToken = { token, onError, onSaved ->
                                    posVm.saveTelegramBotToken(
                                        store = activeStore,
                                        rawToken = token,
                                        onError = onError,
                                        onSaved = { onSaved() },
                                    )
                                },
                                onDeleteBotToken = {
                                    posVm.deleteTelegramBotToken(activeStore)
                                },
                                onApproveOrder = { order, onDone ->
                                    posVm.approveTelegramOrder(
                                        store = activeStore,
                                        order = order,
                                        reviewerName = reviewerDisplayName,
                                        onDone = onDone,
                                    )
                                },
                                onRejectOrder = { order, reason, onDone ->
                                    posVm.rejectTelegramOrder(
                                        store = activeStore,
                                        order = order,
                                        reviewerName = reviewerDisplayName,
                                        reason = reason,
                                        onDone = onDone,
                                    )
                                },
                                onFeedback = { msg ->
                                    tgScope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                            )
                        }

                        composable<CustomersRoute> {
                            CustomersScreen(
                                store = activeStore,
                                customers = posState.customers,
                                sales = posState.sales,
                                unreadNotifications = posState.unreadNotificationsCount,
                                isBusy = posState.isBusy,
                                onBack = { navController.popBackStack() },
                                onNavigateNotifications = { navController.navigate(NotificationsRoute) },
                                onCreateCustomer = { name, phone, email, taxId, address, notes, vip, onError, onSuccess ->
                                    posVm.createCustomer(
                                        store = activeStore,
                                        name = name,
                                        phone = phone,
                                        email = email,
                                        taxId = taxId,
                                        vip = vip,
                                        address = address,
                                        notes = notes,
                                        selectAfterCreate = false,
                                        onError = onError,
                                        onCreated = { onSuccess() },
                                    )
                                },
                                onUpdateCustomer = { customerId, name, phone, email, taxId, address, notes, vip, onError, onSuccess ->
                                    posVm.updateCustomer(
                                        store = activeStore,
                                        customerId = customerId,
                                        name = name,
                                        phone = phone,
                                        email = email,
                                        taxId = taxId,
                                        address = address,
                                        notes = notes,
                                        vip = vip,
                                        onError = onError,
                                        onSuccess = onSuccess,
                                    )
                                },
                                onDeleteCustomer = { customer, onSuccess ->
                                    posVm.deleteCustomer(
                                        store = activeStore,
                                        customerId = customer.id,
                                        customerName = customer.name,
                                        onSuccess = onSuccess,
                                    )
                                },
                                onOpenReceipt = { saleId ->
                                    navController.navigate(ReceiptRoute(saleId))
                                },
                            )
                        }

                        composable<AboutRoute> {
                            AboutScreen(
                                store = activeStore,
                                onBack = { navController.popBackStack() },
                                onSignOut = { sessionVm.signOut(context) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KobaltBottomNavBar(
    isHome: Boolean,
    isSales: Boolean,
    isInventory: Boolean,
    isSettings: Boolean,
    cartBadge: Int,
    onHome: () -> Unit,
    onSales: () -> Unit,
    onScan: () -> Unit,
    onInventory: () -> Unit,
    onSettings: () -> Unit,
) {
    val kobaltColors = LocalKobaltColors.current

    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 6.dp,
        border = BorderStroke(1.dp, kobaltColors.subtleBorder),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(70.dp)
                .padding(horizontal = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceAround,
        ) {
            BottomNavSlot(
                label = stringResource(R.string.nav_home),
                icon = if (isHome) Icons.Filled.Home else Icons.Outlined.Home,
                selected = isHome,
                onClick = onHome,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_home"),
            )
            BottomNavSlot(
                label = if (cartBadge > 0) "${stringResource(R.string.nav_sales)} ($cartBadge)" else stringResource(R.string.nav_sales),
                icon = if (isSales) Icons.Filled.PointOfSale else Icons.Outlined.PointOfSale,
                selected = isSales,
                onClick = onSales,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_sales"),
            )

            // Raised central Scanner FAB
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .offset(y = (-8).dp),
            ) {
                FloatingActionButton(
                    onClick = onScan,
                    shape = CircleShape,
                    containerColor = CobaltPrimary,
                    contentColor = CyanAccent,
                    elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 8.dp),
                    modifier = Modifier
                        .size(54.dp)
                        .testTag("nav_scan_fab"),
                ) {
                    Icon(
                        imageVector = Icons.Default.QrCodeScanner,
                        contentDescription = stringResource(R.string.nav_scan),
                        modifier = Modifier.size(26.dp),
                    )
                }
                Text(
                    text = stringResource(R.string.nav_scan),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                    color = kobaltColors.cyanHighlight,
                )
            }

            BottomNavSlot(
                label = stringResource(R.string.nav_inventory),
                icon = if (isInventory) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2,
                selected = isInventory,
                onClick = onInventory,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_inventory"),
            )
            BottomNavSlot(
                label = stringResource(R.string.nav_settings),
                icon = if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings,
                selected = isSettings,
                onClick = onSettings,
                modifier = Modifier
                    .weight(1f)
                    .testTag("nav_settings"),
            )
        }
    }
}

@Composable
private fun BottomNavSlot(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val kobaltColors = LocalKobaltColors.current
    val tint = if (selected) kobaltColors.cyanHighlight else MaterialTheme.colorScheme.onSurfaceVariant

    Column(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(999.dp),
            color = if (selected) CobaltPrimary else Color.Transparent,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (selected) Color.White else tint,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun KobaltSideNavigationRail(
    isHome: Boolean,
    isSales: Boolean,
    isInventory: Boolean,
    isSettings: Boolean,
    onHome: () -> Unit,
    onSales: () -> Unit,
    onScan: () -> Unit,
    onInventory: () -> Unit,
    onSettings: () -> Unit,
) {
    NavigationRail(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        NavigationRailItem(
            selected = isHome,
            onClick = onHome,
            icon = { Icon(if (isHome) Icons.Filled.Home else Icons.Outlined.Home, null) },
            label = { Text(stringResource(R.string.nav_home)) },
        )
        NavigationRailItem(
            selected = isSales,
            onClick = onSales,
            icon = { Icon(if (isSales) Icons.Filled.PointOfSale else Icons.Outlined.PointOfSale, null) },
            label = { Text(stringResource(R.string.nav_sales)) },
        )
        NavigationRailItem(
            selected = false,
            onClick = onScan,
            icon = { Icon(Icons.Default.QrCodeScanner, null, tint = LocalKobaltColors.current.cyanHighlight) },
            label = { Text(stringResource(R.string.nav_scan)) },
        )
        NavigationRailItem(
            selected = isInventory,
            onClick = onInventory,
            icon = { Icon(if (isInventory) Icons.Filled.Inventory2 else Icons.Outlined.Inventory2, null) },
            label = { Text(stringResource(R.string.nav_inventory)) },
        )
        NavigationRailItem(
            selected = isSettings,
            onClick = onSettings,
            icon = { Icon(if (isSettings) Icons.Filled.Settings else Icons.Outlined.Settings, null) },
            label = { Text(stringResource(R.string.nav_settings)) },
        )
    }
}
