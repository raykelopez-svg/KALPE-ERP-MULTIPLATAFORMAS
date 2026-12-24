package com.kalpe.app

import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.ErpUserRole
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.PurchaseStatus
import com.kalpe.app.data.model.QuoteBatchMode
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.model.WorkspaceSettings
import com.kalpe.app.data.notifications.FcmTokenManager
import com.kalpe.app.data.notifications.KalpeNotificationChannels
import com.kalpe.app.data.util.DeviceLocationHelper
import com.kalpe.app.data.util.DeviceLocationResult
import com.kalpe.app.ui.screens.AuthScreen
import com.kalpe.app.ui.screens.LegalPrivacyScreen
import com.kalpe.app.ui.screens.ProjectSelectorScreen
import com.kalpe.app.ui.screens.PurchaseApprovalsScreen
import com.kalpe.app.ui.screens.TeamAuditScreen
import com.kalpe.app.ui.theme.KalpeTheme
import com.kalpe.app.viewmodel.ErpWorkspaceSnapshot
import com.kalpe.app.viewmodel.ProjectsLoadState
import com.kalpe.app.viewmodel.QuoteAiState
import com.kalpe.app.viewmodel.WorkspaceConnectivityMonitor
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * Local JVM Robolectric Critical User Journey (CUJ) verification tests for Kálpe.
 * Pinned to SDK 36 per Android Robolectric runtime guidelines.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KalpeRobolectricCujTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `branding resources match Kalpe identity without legacy names`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Kalpe", appName)
    }

    @Test
    fun `fcm notification channels are provisioned cleanly on Android O plus`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        KalpeNotificationChannels.ensureChannels(context)

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val marketChannel = nm.getNotificationChannel(KalpeNotificationChannels.CHANNEL_MARKET)
        val approvalsChannel = nm.getNotificationChannel(KalpeNotificationChannels.CHANNEL_APPROVALS)
        val generalChannel = nm.getNotificationChannel(KalpeNotificationChannels.CHANNEL_GENERAL)

        assertNotNull(marketChannel)
        assertNotNull(approvalsChannel)
        assertNotNull(generalChannel)
        assertEquals("Kálpe Market B2B", marketChannel.name.toString())
        assertEquals("Aprobaciones y Equipo ERP", approvalsChannel.name.toString())
    }

    @Test
    fun `connectivity monitor reads current network state safely without crashing`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val status = WorkspaceConnectivityMonitor.isCurrentlyOnline(context)
        assertNotNull(status)
    }

    @Test
    fun `mainActivity cold start completes without unhandled exceptions`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        if (FirebaseApp.getApps(context).isEmpty()) {
            FirebaseApp.initializeApp(context)
        }
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
        ShadowLooper.idleMainLooper(500, TimeUnit.MILLISECONDS)
        controller.pause().stop().destroy()
    }

    @Test
    fun `authScreen renders branding and sign in button enabled immediately`() {
        composeRule.setContent {
            KalpeTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }
        composeRule.onNodeWithText("Kálpe").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").assertIsEnabled()
    }

    @Test
    fun `projectSelectorScreen renders workspaces and legal screen safely`() {
        val workspace = SharedWorkspace(
            id = "ws_test_1",
            ownerUid = "uid_1",
            name = "Corporación Kálpe Demo",
            ownerName = "Gerencia",
            memberUids = listOf("uid_1")
        )
        composeRule.setContent {
            KalpeTheme {
                ProjectSelectorScreen(
                    userName = "Gerencia Demo",
                    userEmail = "admin@kalpe.app",
                    currentUserId = "uid_1",
                    projectsLoadState = ProjectsLoadState.Success(
                        projects = listOf(workspace),
                        verifiedFromServer = true
                    ),
                    syncStatusMessage = null,
                    snackbarMessage = null,
                    onClearSnackbar = {},
                    onRefreshProjects = {},
                    onOpenProject = {},
                    onVerifyAndOpenMemberProject = { _, _, _, _ -> },
                    onCreateBlankProject = { _, _, _, _, _, _ -> },
                    onCreateDemoProject = {},
                    onSetProjectPin = { _, _, _ -> },
                    onVerifyProjectPin = { _, _, _ -> },
                    onUpdateProjectMetadata = { _, _, _ -> },
                    onDeleteProject = {},
                    onJoinProjectByCode = {},
                    onSignOut = {}
                )
            }
        }
        composeRule.onNodeWithText("Kálpe").assertIsDisplayed()
        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(3)
        composeRule.onNodeWithText("Corporación Kálpe Demo").assertExists()
    }

    @Test
    fun `legalPrivacyScreen renders account and permission controls cleanly`() {
        composeRule.setContent {
            KalpeTheme {
                LegalPrivacyScreen(
                    userEmail = "admin@kalpe.app",
                    onNavigateBack = {},
                    onAccountDeleted = {}
                )
            }
        }
        composeRule.onNodeWithText("Privacidad, Legal y Cuenta").assertIsDisplayed()
        composeRule.onNodeWithTag("legal_enable_location_button").assertExists()
        composeRule.onAllNodes(hasScrollAction()).onFirst().performScrollToIndex(4)
        composeRule.onNodeWithTag("legal_request_delete_account_button").assertExists()
    }

    @Test
    fun `fcm token registration respects POST_NOTIFICATIONS runtime grant on SDK 36`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val shadowApp = Shadows.shadowOf(app)
        shadowApp.denyPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        assertFalse(FcmTokenManager.hasNotificationPermission(app))

        shadowApp.grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(FcmTokenManager.hasNotificationPermission(app))
    }

    @Test
    fun `deviceLocationHelper live stream emits PermissionDenied safely when ungranted`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val shadowApp = Shadows.shadowOf(app)
        shadowApp.denyPermissions(
            android.Manifest.permission.ACCESS_FINE_LOCATION,
            android.Manifest.permission.ACCESS_COARSE_LOCATION
        )
        assertFalse(DeviceLocationHelper.hasLocationPermission(app))
        val firstEvent = DeviceLocationHelper.observeLocationUpdates(app).first()
        assertEquals(DeviceLocationResult.PermissionDenied, firstEvent)

        shadowApp.grantPermissions(android.Manifest.permission.ACCESS_FINE_LOCATION)
        assertTrue(DeviceLocationHelper.hasLocationPermission(app))
    }

    @Test
    fun `fcm auto init stays disabled and iid is bypassed on emulator or quota backoff`() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val sdkPrefs = app.getSharedPreferences("com.google.firebase.messaging", Context.MODE_PRIVATE)
        sdkPrefs.edit().putBoolean("auto_init", true).commit()

        assertTrue(FcmTokenManager.isLikelyAndroidEmulator())
        assertTrue(FcmTokenManager.shouldBypassFirebaseInstanceId(app))

        FcmTokenManager.sanitizeMessagingAutoInit(app)
        assertFalse(sdkPrefs.getBoolean("auto_init", true))
    }

    private fun testSnapshot(
        company: Company = Company(id = "comp_1", name = "Kalpe Test C.A.", shortName = "Kalpe"),
        products: List<Product> = emptyList(),
        purchaseRequests: List<PurchaseRequest> = emptyList()
    ): ErpWorkspaceSnapshot = ErpWorkspaceSnapshot(
        settings = WorkspaceSettings(bcvRate = 50.0, activeCompanyId = company.id),
        companies = listOf(company),
        activeCompany = company,
        products = products,
        allProducts = products,
        suppliers = emptyList(),
        clients = emptyList(),
        allClients = emptyList(),
        kardex = emptyList(),
        deliveryNotes = emptyList(),
        purchaseRequests = purchaseRequests,
        supplierPrices = emptyList(),
        clientDotations = emptyList(),
        allClientDotations = emptyList(),
        workers = emptyList(),
        eppRecords = emptyList(),
        machineryAssets = emptyList(),
        machineryMovements = emptyList(),
        maintenanceTasks = emptyList(),
        vendorInvoices = emptyList(),
        auditLogs = emptyList()
    )

    @Test
    fun `purchaseApprovalsScreen renders uncataloged items once suppresses duplicate justification and expands over four items`() {
        val lowStockProduct = Product(
            id = "prod_low",
            companyId = "comp_1",
            sku = "SKU-LOW",
            description = "Papel Industrial",
            minStock = 10.0,
            currentStock = 2.0
        )
        val rawItems = listOf(
            mapOf("productId" to "", "sku" to "RFQ-01", "description" to "Taladro Percutor RFQ-01", "uom" to "UND", "quantity" to 2.0, "unitCostUsd" to 120.0),
            mapOf("productId" to "prod_low", "sku" to "SKU-LOW", "description" to "Papel Industrial", "uom" to "UND", "quantity" to 5.0, "unitCostUsd" to 10.0),
            mapOf("productId" to "", "sku" to "SKU-03", "description" to "Guantes Nitrilo", "uom" to "PAR", "quantity" to 10.0, "unitCostUsd" to 4.0),
            mapOf("productId" to "", "sku" to "SKU-04", "description" to "Casco Industrial", "uom" to "UND", "quantity" to 3.0, "unitCostUsd" to 15.0),
            mapOf("productId" to "", "sku" to "SKU-05", "description" to "Botas Seguridad 42", "uom" to "PAR", "quantity" to 1.0, "unitCostUsd" to 45.0)
        )
        val request = PurchaseRequest(
            id = "pr_dup_test",
            companyId = "comp_1",
            requestCode = "OC-0001",
            title = "Reposición automática stock crítico",
            justification = "Reposición automática stock crítico",
            status = PurchaseStatus.PENDIENTE.code,
            items = rawItems,
            subtotalUsd = 420.0,
            totalUsd = 420.0
        )
        val snapshot = testSnapshot(
            products = listOf(lowStockProduct),
            purchaseRequests = listOf(request)
        )

        composeRule.setContent {
            KalpeTheme {
                PurchaseApprovalsScreen(
                    snapshot = snapshot,
                    selectedSubTab = 0,
                    onSelectSubTab = {},
                    analyzingRequestId = null,
                    quoteDraftLines = emptyList(),
                    corridorPlans = emptyList(),
                    quoteAiState = QuoteAiState.Idle,
                    quoteBatchMode = QuoteBatchMode.PUNTUAL,
                    quoteBatchTitle = "",
                    quoteRespectMinOrder = false,
                    quoteProximityWeight = 0.0,
                    requesterName = "Propietario",
                    onSetQuoteBatchMode = {},
                    onSetQuoteBatchTitle = {},
                    onSetQuoteRespectMinOrder = {},
                    onSetQuoteProximityWeight = {},
                    onCreateRequest = { _, _, _, _, _, _ -> },
                    onAutoGenerateCritical = {},
                    onAnalyzeWithAi = {},
                    onDecideRequest = { _, _, _ -> },
                    onReceiveRequest = { _, _ -> },
                    onAddQuoteProductsBatch = { _, _ -> },
                    onImportQuoteBatchUri = { _, _ -> },
                    onLoadLowStock = {},
                    onUpdateQuoteQty = { _, _ -> },
                    onAssignQuoteSupplier = { _, _, _, _, _ -> },
                    onAutoAssignLowest = {},
                    onRemoveQuoteLine = {},
                    onClearQuoteDraft = {},
                    onOptimizeQuoteWithAi = {},
                    onGenerateQuoteOrders = { _, _, _ -> },
                    onNotify = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Pending critical request switches banner button label to "Ya solicitada"
        composeRule.onNodeWithText("Ya solicitada").assertIsDisplayed()

        // Duplicate title & justification is suppressed (appears once)
        assertEquals(
            1,
            composeRule.onAllNodesWithText("Reposición automática stock crítico").fetchSemanticsNodes().size
        )

        // SKU already contained in description is not appended twice; uncataloged block is removed
        assertEquals(
            1,
            composeRule.onAllNodesWithText("Taladro Percutor RFQ-01").fetchSemanticsNodes().size
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Ítems de Ventas/RFQ aún fuera de catálogo", substring = true).fetchSemanticsNodes().size
        )
        composeRule.onNodeWithTag("catalog_rfq_item_pr_dup_test_RFQ-01").assertExists()

        // More than 4 items starts collapsed and expands on tap
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Botas Seguridad 42", substring = true).fetchSemanticsNodes().size
        )
        composeRule.onNodeWithText("+ Ver 1 ítems adicionales", substring = true)
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Mostrar menos").assertExists()
        composeRule.onNodeWithText("Botas Seguridad 42 (SKU-05)").assertExists()
    }

    @Test
    fun `teamAuditScreen shows owner preview badge when previewing non gerencia role`() {
        val workspace = SharedWorkspace(
            id = "ws_owner_1",
            ownerUid = "owner_uid",
            name = "Proyecto Propietario",
            ownerName = "Propietario",
            memberUids = listOf("owner_uid")
        )
        composeRule.setContent {
            KalpeTheme {
                TeamAuditScreen(
                    snapshot = testSnapshot(),
                    currentUserId = "owner_uid",
                    activeRoleCode = ErpUserRole.ALMACEN.code,
                    activeRoleLabel = ErpUserRole.ALMACEN.label,
                    activeWorkspace = workspace,
                    activeWorkspaceInviteCodes = emptyList(),
                    onSelectRoleCode = {},
                    onCreateCustomInviteCode = { _, _, _, _, _, _, _, _ -> },
                    onUpdateInviteCode = { _, _, _, _, _, _ -> },
                    onToggleInviteCodeActive = { _, _ -> },
                    onDeleteInviteCode = {},
                    onUpdateMemberRole = { _, _, _ -> },
                    onRemoveMember = { _, _ -> },
                    onBlockMember = { _, _, _ -> },
                    onUnblockUser = { _, _, _ -> },
                    onUpdateRolePermissions = { _, _, _ -> },
                    onOpenQrScanner = {},
                    onNotify = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PROPIETARIO • Vista: ${ErpUserRole.ALMACEN.label}").assertIsDisplayed()
    }

    @Test
    fun `teamAuditScreen shows plain owner badge when active role is gerencia`() {
        val workspace = SharedWorkspace(
            id = "ws_owner_2",
            ownerUid = "owner_uid",
            name = "Proyecto Propietario",
            ownerName = "Propietario",
            memberUids = listOf("owner_uid")
        )
        composeRule.setContent {
            KalpeTheme {
                TeamAuditScreen(
                    snapshot = testSnapshot(),
                    currentUserId = "owner_uid",
                    activeRoleCode = ErpUserRole.GERENCIA.code,
                    activeRoleLabel = ErpUserRole.GERENCIA.label,
                    activeWorkspace = workspace,
                    activeWorkspaceInviteCodes = emptyList(),
                    onSelectRoleCode = {},
                    onCreateCustomInviteCode = { _, _, _, _, _, _, _, _ -> },
                    onUpdateInviteCode = { _, _, _, _, _, _ -> },
                    onToggleInviteCodeActive = { _, _ -> },
                    onDeleteInviteCode = {},
                    onUpdateMemberRole = { _, _, _ -> },
                    onRemoveMember = { _, _ -> },
                    onBlockMember = { _, _, _ -> },
                    onUnblockUser = { _, _, _ -> },
                    onUpdateRolePermissions = { _, _, _ -> },
                    onOpenQrScanner = {},
                    onNotify = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("PROPIETARIO").assertIsDisplayed()
    }

    @Test
    fun `allowedModuleCodesForRoleCode fails closed for unknown or deleted custom roles`() {
        val workspace = SharedWorkspace(
            id = "ws_sec_1",
            ownerUid = "owner_uid",
            name = "Proyecto Seguro",
            memberUids = listOf("owner_uid", "member_1"),
            memberRoles = mapOf("member_1" to "CUSTOM_ROL_ELIMINADO")
        )
        assertEquals(
            setOf(com.kalpe.app.data.model.ErpModuleKey.DASHBOARD.code),
            workspace.allowedModuleCodesForRoleCode("CUSTOM_ROL_ELIMINADO")
        )
        assertEquals(
            setOf(com.kalpe.app.data.model.ErpModuleKey.DASHBOARD.code),
            workspace.allowedModuleCodesForUser("member_1")
        )
    }

    @Test
    fun `teamAuditScreen hides disabled industry modules in roles tab and hides invite code from non owners`() {
        val company = Company(
            id = "comp_srv",
            name = "Servicios Demo C.A.",
            shortName = "Servicios",
            industryProfile = "SERVICIOS_MANTENIMIENTO",
            enabledModules = listOf("CORE_ERP", "SERVICIOS_EPP", "MAQUINARIA", "KALPE_MARKET")
        )
        val workspace = SharedWorkspace(
            id = "ws_non_owner",
            ownerUid = "owner_uid",
            name = "Proyecto Demo",
            ownerName = "Propietario",
            memberUids = listOf("owner_uid", "admin_uid"),
            memberRoles = mapOf("admin_uid" to ErpUserRole.ADMINISTRACION.code)
        )
        composeRule.setContent {
            KalpeTheme {
                TeamAuditScreen(
                    snapshot = testSnapshot(company = company),
                    currentUserId = "admin_uid",
                    activeRoleCode = ErpUserRole.ADMINISTRACION.code,
                    activeRoleLabel = ErpUserRole.ADMINISTRACION.label,
                    activeWorkspace = workspace,
                    activeWorkspaceInviteCodes = emptyList(),
                    onSelectRoleCode = {},
                    onCreateCustomInviteCode = { _, _, _, _, _, _, _, _ -> },
                    onUpdateInviteCode = { _, _, _, _, _, _ -> },
                    onToggleInviteCodeActive = { _, _ -> },
                    onDeleteInviteCode = {},
                    onUpdateMemberRole = { _, _, _ -> },
                    onRemoveMember = { _, _ -> },
                    onBlockMember = { _, _, _ -> },
                    onUnblockUser = { _, _, _ -> },
                    onUpdateRolePermissions = { _, _, _ -> },
                    onOpenQrScanner = {},
                    onNotify = {}
                )
            }
        }
        composeRule.waitForIdle()

        // Non-owner must not see the company access code card
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Código de Acceso — Servicios", substring = true).fetchSemanticsNodes().size
        )

        // Open Roles y Áreas tab: disabled industry modules must not appear in the matrix
        composeRule.onNodeWithTag("team_tab_roles").performClick()
        composeRule.waitForIdle()
        assertEquals(
            0,
            composeRule.onAllNodesWithText("POS Mostrador HoReCa / Bimoneda", substring = true).fetchSemanticsNodes().size
        )
        assertEquals(
            0,
            composeRule.onAllNodesWithText("Manufactura BOM y Calidad QA", substring = true).fetchSemanticsNodes().size
        )
    }

    @Test
    fun `teamAuditScreen roles tab shows owner current role pill and clarifies permission selector defaults to gerencia`() {
        val workspace = SharedWorkspace(
            id = "ws_owner_roles",
            ownerUid = "owner_uid",
            name = "Proyecto Demo",
            ownerName = "Propietario",
            memberUids = listOf("owner_uid"),
            memberRoles = mapOf("owner_uid" to ErpUserRole.GERENCIA.code)
        )
        composeRule.setContent {
            KalpeTheme {
                TeamAuditScreen(
                    snapshot = testSnapshot(),
                    currentUserId = "owner_uid",
                    activeRoleCode = ErpUserRole.GERENCIA.code,
                    activeRoleLabel = ErpUserRole.GERENCIA.label,
                    activeWorkspace = workspace,
                    activeWorkspaceInviteCodes = emptyList(),
                    onSelectRoleCode = {},
                    onCreateCustomInviteCode = { _, _, _, _, _, _, _, _ -> },
                    onUpdateInviteCode = { _, _, _, _, _, _ -> },
                    onToggleInviteCodeActive = { _, _ -> },
                    onDeleteInviteCode = {},
                    onUpdateMemberRole = { _, _, _ -> },
                    onRemoveMember = { _, _ -> },
                    onBlockMember = { _, _, _ -> },
                    onUnblockUser = { _, _, _ -> },
                    onUpdateRolePermissions = { _, _, _ -> },
                    onOpenQrScanner = {},
                    onNotify = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("team_tab_roles").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Tu rol actual: PROPIETARIO • Gerencia General").assertIsDisplayed()
        composeRule.onNodeWithText("Selecciona el rol cuyos permisos quieres consultar o configurar (no cambia tu rol actual):").assertIsDisplayed()
        composeRule.onNodeWithText("Gerencia General:", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("gerencia_control_total_card").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Control Total Activo").assertIsDisplayed()
        // Disabled grey switches and old flat 9-item list must be hidden for Gerencia
        composeRule.onNodeWithTag("perm_switch_sales").assertDoesNotExist()
        composeRule.onNodeWithText("Acciones permitidas (9 activas)").assertDoesNotExist()
        // Owner role preview starts collapsed until owner taps to test another role
        composeRule.onNodeWithTag("preview_role_almacen").assertDoesNotExist()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("toggle_owner_role_preview"))
        composeRule.onNodeWithTag("toggle_owner_role_preview").performClick()
        composeRule.waitForIdle()
        composeRule.onNode(hasScrollAction()).performScrollToNode(hasTestTag("preview_role_almacen"))
        composeRule.onNodeWithTag("preview_role_almacen").assertIsDisplayed()
    }

    @Test
    fun `modulePermissionCatalog covers all 21 ErpModuleKey entries and groups non-gerencia roles`() {
        val catalogModules = com.kalpe.app.data.model.ModulePermissionCatalog.allGroups.map { it.module }.toSet()
        assertEquals(com.kalpe.app.data.model.ErpModuleKey.entries.toSet(), catalogModules)
        assertTrue(com.kalpe.app.data.model.ModulePermissionCatalog.totalOperationsCount(com.kalpe.app.data.model.ErpModuleKey.entries) > 40)

        val workspace = SharedWorkspace(
            id = "ws_almacen_matrix",
            ownerUid = "owner_uid",
            name = "Proyecto Demo",
            ownerName = "Propietario",
            memberUids = listOf("owner_uid"),
            memberRoles = mapOf("owner_uid" to ErpUserRole.GERENCIA.code)
        )
        composeRule.setContent {
            KalpeTheme {
                TeamAuditScreen(
                    snapshot = testSnapshot(),
                    currentUserId = "owner_uid",
                    activeRoleCode = ErpUserRole.GERENCIA.code,
                    activeRoleLabel = ErpUserRole.GERENCIA.label,
                    activeWorkspace = workspace,
                    activeWorkspaceInviteCodes = emptyList(),
                    onSelectRoleCode = {},
                    onCreateCustomInviteCode = { _, _, _, _, _, _, _, _ -> },
                    onUpdateInviteCode = { _, _, _, _, _, _ -> },
                    onToggleInviteCodeActive = { _, _ -> },
                    onDeleteInviteCode = {},
                    onUpdateMemberRole = { _, _, _ -> },
                    onRemoveMember = { _, _ -> },
                    onBlockMember = { _, _, _ -> },
                    onUnblockUser = { _, _, _ -> },
                    onUpdateRolePermissions = { _, _, _ -> },
                    onOpenQrScanner = {},
                    onNotify = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("team_tab_roles").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("matrix_role_almacen").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Módulos del cargo y sus acciones", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("role_module_card_inventory").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Recibir mercancía de OC al Kardex", substring = true).performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("toggle_other_modules_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `unified role permission matrix enforces gerencia lock, payment roles, and receive roles`() {
        val customReceiver = com.kalpe.app.data.model.CustomRoleDefinition(
            code = "CUSTOM_RECEPTOR",
            label = "Receptor Turno Noche",
            description = "Solo recibe mercancía.",
            allowedModules = listOf("DASHBOARD", "INVENTORY", "PURCHASES"),
            canReceivePurchases = true,
            canPayInvoices = false,
            canApprovePurchases = false
        )
        val ws = SharedWorkspace(
            id = "ws_matrix",
            ownerUid = "owner_1",
            name = "Kálpe Test",
            memberUids = listOf("owner_1", "u_ger", "u_adm", "u_com", "u_alm", "u_ven", "u_rec"),
            memberRoles = mapOf(
                "owner_1" to ErpUserRole.ALMACEN.code,
                "u_ger" to ErpUserRole.GERENCIA.code,
                "u_adm" to ErpUserRole.ADMINISTRACION.code,
                "u_com" to ErpUserRole.COMPRAS.code,
                "u_alm" to ErpUserRole.ALMACEN.code,
                "u_ven" to ErpUserRole.VENTAS.code,
                "u_rec" to "CUSTOM_RECEPTOR"
            ),
            rolePermissions = mapOf(
                ErpUserRole.GERENCIA.code to listOf("DASHBOARD")
            ),
            customRoles = mapOf("CUSTOM_RECEPTOR" to customReceiver)
        )

        // Owner and GERENCIA always keep full fixed modules and actions even if restricted in rolePermissions
        assertEquals(com.kalpe.app.data.model.ErpModuleKey.entries.map { it.code }.toSet(), ws.allowedModuleCodesForUser("owner_1"))
        assertEquals(com.kalpe.app.data.model.ErpModuleKey.entries.map { it.code }.toSet(), ws.allowedModuleCodesForRoleCode("GERENCIA"))
        assertTrue(ws.hasActionPermission("ALMACEN", isOwnerUser = true, action = com.kalpe.app.data.model.ErpActionPermission.APPROVE_PURCHASES))
        assertTrue(ws.hasActionPermission("GERENCIA", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.RECEIVE_PURCHASES))
        assertTrue(ws.canPayPurchaseOrders("GERENCIA", isOwnerUser = false))

        // Payment/refund on Purchase Orders: Gerencia, Administración y Compras
        assertTrue(ws.canPayPurchaseOrders("ADMINISTRACION", isOwnerUser = false))
        assertTrue(ws.canPayPurchaseOrders("COMPRAS", isOwnerUser = false))
        assertFalse(ws.canPayPurchaseOrders("ALMACEN", isOwnerUser = false))
        assertFalse(ws.canPayPurchaseOrders("VENTAS", isOwnerUser = false))
        assertFalse(ws.canPayPurchaseOrders("CAJERO", isOwnerUser = false))
        assertFalse(ws.canPayPurchaseOrders("MESERO", isOwnerUser = false))

        // Receive merchandise into Kardex: Gerencia, Almacén y Administración (+ custom)
        assertTrue(ws.hasActionPermission("ALMACEN", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.RECEIVE_PURCHASES))
        assertTrue(ws.hasActionPermission("ADMINISTRACION", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.RECEIVE_PURCHASES))
        assertFalse(ws.hasActionPermission("COMPRAS", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.RECEIVE_PURCHASES))
        assertFalse(ws.hasActionPermission("VENTAS", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.RECEIVE_PURCHASES))
        assertFalse(ws.hasActionPermission("PRODUCCION", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.RECEIVE_PURCHASES))
        assertTrue(ws.hasActionPermission("CUSTOM_RECEPTOR", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.RECEIVE_PURCHASES))
        assertFalse(ws.hasActionPermission("CUSTOM_RECEPTOR", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.APPROVE_PURCHASES))
        assertFalse(ws.canPayPurchaseOrders("CUSTOM_RECEPTOR", isOwnerUser = false))

        // Approve purchases: Gerencia/Owner only (unless custom role)
        assertFalse(ws.hasActionPermission("ADMINISTRACION", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.APPROVE_PURCHASES))
        assertFalse(ws.hasActionPermission("COMPRAS", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.APPROVE_PURCHASES))
        assertFalse(ws.hasActionPermission("ALMACEN", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.APPROVE_PURCHASES))

        // CxP treasury invoices: Gerencia & Administración only (not Compras)
        assertTrue(ws.hasActionPermission("ADMINISTRACION", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.PAY_INVOICES))
        assertFalse(ws.hasActionPermission("COMPRAS", isOwnerUser = false, action = com.kalpe.app.data.model.ErpActionPermission.PAY_INVOICES))
    }

    @Test
    fun `purchaseApprovalsScreen gates receive and payment buttons according to capabilities`() {
        val approvedOc = PurchaseRequest(
            id = "oc_approved_1",
            companyId = "comp_1",
            requestCode = "OC-MS-2026-0099",
            title = "Compra Insumos",
            supplierName = "Proveedor Demo",
            status = PurchaseStatus.APROBADA.code,
            totalUsd = 120.0
        )
        val snap = testSnapshot(purchaseRequests = listOf(approvedOc))
        composeRule.setContent {
            KalpeTheme {
                PurchaseApprovalsScreen(
                    snapshot = snap,
                    selectedSubTab = 0,
                    onSelectSubTab = {},
                    analyzingRequestId = null,
                    quoteDraftLines = emptyList(),
                    corridorPlans = emptyList(),
                    quoteAiState = com.kalpe.app.viewmodel.QuoteAiState.Idle,
                    quoteBatchMode = com.kalpe.app.data.model.QuoteBatchMode.PUNTUAL,
                    quoteBatchTitle = "",
                    quoteRespectMinOrder = true,
                    quoteProximityWeight = 0.3,
                    requesterName = "Vendedor",
                    onSetQuoteBatchMode = {},
                    onSetQuoteBatchTitle = {},
                    onSetQuoteRespectMinOrder = {},
                    onSetQuoteProximityWeight = {},
                    onCreateRequest = { _, _, _, _, _, _ -> },
                    onAutoGenerateCritical = {},
                    onAnalyzeWithAi = {},
                    onDecideRequest = { _, _, _ -> },
                    onReceiveRequest = { _, _ -> },
                    onAddQuoteProductsBatch = { _, _ -> },
                    onImportQuoteBatchUri = { _, _ -> },
                    onLoadLowStock = {},
                    onUpdateQuoteQty = { _, _ -> },
                    onAssignQuoteSupplier = { _, _, _, _, _ -> },
                    onAutoAssignLowest = {},
                    onRemoveQuoteLine = {},
                    onClearQuoteDraft = {},
                    onOptimizeQuoteWithAi = {},
                    onGenerateQuoteOrders = { _, _, _ -> },
                    activeRole = ErpUserRole.VENTAS,
                    canApprovePurchases = false,
                    canReceivePurchases = false,
                    canPayPurchaseOrders = false,
                    onNotify = {}
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("purchase_payment_ref_oc_approved_1").assertDoesNotExist()
        composeRule.onNodeWithTag("receive_purchase_oc_approved_1").assertDoesNotExist()
        composeRule.onNodeWithText("Recepción al Kardex restringida a Gerencia, Almacén o Administración.").performScrollTo().assertIsDisplayed()
    }
}
