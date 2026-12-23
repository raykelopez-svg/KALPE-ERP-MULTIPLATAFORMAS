package com.kalpe.app

import android.app.NotificationManager
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.kalpe.app.data.model.SharedWorkspace
import com.kalpe.app.data.notifications.FcmTokenManager
import com.kalpe.app.data.notifications.KalpeNotificationChannels
import com.kalpe.app.data.util.DeviceLocationHelper
import com.kalpe.app.data.util.DeviceLocationResult
import com.kalpe.app.ui.screens.AuthScreen
import com.kalpe.app.ui.screens.LegalPrivacyScreen
import com.kalpe.app.ui.screens.ProjectSelectorScreen
import com.kalpe.app.ui.theme.KalpeTheme
import com.kalpe.app.viewmodel.ProjectsLoadState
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
}
