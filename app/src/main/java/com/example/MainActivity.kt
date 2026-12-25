package com.example

import android.content.Intent
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Sensors
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.configureAppCheck
import com.example.data.preferences.LocalPrefsRepository
import com.example.data.repository.GeminiAiRepository
import com.example.data.repository.NameDropRepository
import com.example.nfc.NameDropHceService
import com.example.nfc.NfcTapHelper
import com.example.service.NameDropRuntimeBus
import com.example.service.NameDropService
import com.example.ui.NameDropViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.ContactCardOverlay
import com.example.ui.components.LiquidGlassBackground
import com.example.ui.components.NameDropWaveOverlay
import com.example.ui.screens.HistoryScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MyCardScreen
import com.example.ui.screens.QuickShareScreen
import com.example.util.HapticsHelper
import com.example.ui.theme.DeepGlassNavy
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassSurfaceElevated
import com.example.ui.theme.NameDropTheme
import com.example.ui.theme.NeonCyan
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth

enum class NameDropTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    DROP(R.string.tab_drop, Icons.Rounded.Sensors, Icons.Outlined.Sensors, "nav_tab_drop"),
    QUICK_SHARE(R.string.tab_quick_share, Icons.Rounded.Share, Icons.Outlined.Share, "nav_tab_quick_share"),
    CARD(R.string.tab_card, Icons.Rounded.Badge, Icons.Outlined.Badge, "nav_tab_card"),
    HISTORY(R.string.tab_history, Icons.Rounded.History, Icons.Outlined.History, "nav_tab_history")
}

class MainActivity : ComponentActivity(), NfcAdapter.ReaderCallback {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        configureAppCheck(this, intent)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        setContent {
            NameDropTheme {
                AppContent()
            }
        }
    }

    override fun onResume() {
        super.onResume()
        NameDropRuntimeBus.setAppInForeground(true)
        NfcTapHelper.enableReaderMode(this, this)
    }

    override fun onPause() {
        super.onPause()
        NameDropRuntimeBus.setAppInForeground(false)
        NfcTapHelper.disableReaderMode(this)
    }

    override fun onTagDiscovered(tag: Tag?) {
        val result = NfcTapHelper.exchangeWithPeer(tag)
        result.onSuccess { parsed ->
            val now = System.currentTimeMillis()
            val payload = NameDropHceService.toIncomingDropPayload(parsed, nowMs = now)
            runOnUiThread {
                HapticsHelper.playNameDropPulse(this)
                NameDropRuntimeBus.triggerDropOverlay(payload)
                Toast.makeText(this, "NFC Received: ${parsed.name}", Toast.LENGTH_SHORT).show()
            }
        }.onFailure {
            runOnUiThread {
                Toast.makeText(this, getString(R.string.nfc_connection_dropped), Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingShareIntent(intent)
    }

    @Suppress("DEPRECATION")
    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val uris = LinkedHashSet<Uri>()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null) uris.add(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                if (list != null) uris.addAll(list)
            }
        }
        val clip = intent.clipData
        if (clip != null) {
            for (i in 0 until clip.itemCount) {
                clip.getItemAt(i)?.uri?.let { uris.add(it) }
            }
        }
        if (uris.isNotEmpty()) {
            val mime = intent.type ?: "image/*"
            NameDropRuntimeBus.setArmedPhotos(uris.toList(), mime)
        }
    }
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            NameDropAuthenticatedShell(currentUserId = user.uid)
        }
    }
}

@Composable
private fun NameDropAuthenticatedShell(currentUserId: String) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: NameDropViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                NameDropViewModel(
                    repository = NameDropRepository(app),
                    geminiRepo = GeminiAiRepository(),
                    prefsRepo = LocalPrefsRepository(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val myCardState by viewModel.myCardState.collectAsStateWithLifecycle()
    val dropsState by viewModel.dropsState.collectAsStateWithLifecycle()
    val telemetry by viewModel.telemetry.collectAsStateWithLifecycle()
    val isServiceRunning by viewModel.isServiceRunning.collectAsStateWithLifecycle()
    val activeOverlayDrop by viewModel.activeOverlayDrop.collectAsStateWithLifecycle()
    val armedPhotos by viewModel.armedPhotos.collectAsStateWithLifecycle()
    val armedMimeType by viewModel.armedMimeType.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val aiLoading by viewModel.aiLoading.collectAsStateWithLifecycle()
    val aiError by viewModel.aiError.collectAsStateWithLifecycle()
    val activeOutcome by viewModel.activeDropOutcome.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(NameDropTab.DROP) }
    var waveTimestamp by remember { mutableLongStateOf(0L) }
    val snackbarHostState = remember { SnackbarHostState() }

    // Ensure foreground service restarts if user had NameDrop toggled ON previously
    LaunchedEffect(settings.serviceEnabled) {
        if (settings.serviceEnabled && !isServiceRunning) {
            NameDropService.start(context)
        }
    }

    LaunchedEffect(Unit) {
        NameDropRuntimeBus.waveTriggerEvents.collect { seq ->
            waveTimestamp = seq
        }
    }

    LaunchedEffect(statusMessage) {
        val msg = statusMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (activeOverlayDrop != null) {
        BackHandler { viewModel.dismissOverlay() }
    } else if (currentTab != NameDropTab.DROP) {
        BackHandler { currentTab = NameDropTab.DROP }
    }

    LiquidGlassBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = Color.Transparent,
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                snackbarHost = {
                    SnackbarHost(hostState = snackbarHostState) { data ->
                        Snackbar(
                            snackbarData = data,
                            containerColor = GlassSurfaceElevated,
                            contentColor = TextPrimary,
                            shape = RoundedCornerShape(16.dp)
                        )
                    }
                },
                bottomBar = {
                    if (!useRail && activeOverlayDrop == null) {
                        NavigationBar(
                            containerColor = DeepGlassNavy.copy(alpha = 0.92f),
                            contentColor = TextPrimary,
                            modifier = Modifier.navigationBarsPadding()
                        ) {
                            NameDropTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = {
                                        Text(
                                            text = stringResource(tab.labelRes),
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = NeonCyan,
                                        selectedTextColor = NeonCyan,
                                        indicatorColor = NeonCyan.copy(alpha = 0.16f),
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useRail && activeOverlayDrop == null) {
                        NavigationRail(
                            containerColor = DeepGlassNavy.copy(alpha = 0.88f),
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                                .navigationBarsPadding()
                        ) {
                            Spacer(modifier = Modifier.weight(0.2f))
                            NameDropTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = NeonCyan,
                                        selectedTextColor = NeonCyan,
                                        indicatorColor = NeonCyan.copy(alpha = 0.18f),
                                        unselectedIconColor = TextSecondary,
                                        unselectedTextColor = TextSecondary
                                    ),
                                    modifier = Modifier.testTag(tab.tag)
                                )
                            }
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .statusBarsPadding()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = NeonCyan.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, NeonCyan.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = if (isServiceRunning) "LIVE BLE ACTIVE" else "DEMO / STANDBY",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isServiceRunning) NeonCyan else TextSecondary,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "NameDrop",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = Color.White.copy(alpha = 0.06f),
                                border = BorderStroke(1.dp, GlassBorder)
                            ) {
                                IconButton(
                                    onClick = {
                                        if (isServiceRunning) {
                                            viewModel.toggleNameDropService(context, false)
                                        }
                                        signOutUser(credentialManager, scope)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("sign_out_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Logout,
                                        contentDescription = "Sign out",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Box(modifier = Modifier.weight(1f)) {
                            when (currentTab) {
                                NameDropTab.DROP -> HomeScreen(
                                    isServiceRunning = isServiceRunning,
                                    settings = settings,
                                    telemetry = telemetry,
                                    armedPhotos = armedPhotos,
                                    onToggleService = { enabled ->
                                        viewModel.toggleNameDropService(context, enabled)
                                    },
                                    onUpdateRssiThreshold = viewModel::updateRssiThreshold,
                                    onUpdateStrictSensor = viewModel::updateStrictSensorMode,
                                    onArmMedia = viewModel::armMediaForDrop,
                                    onClearArmedPhotos = viewModel::clearArmedPhotos,
                                    onLaunchQuickShare = {
                                        viewModel.launchQuickShareArmedMedia(
                                            context = context,
                                            uris = armedPhotos,
                                            mimeType = armedMimeType
                                        )
                                    },
                                    onSimulateUnlocked = { viewModel.simulateDemoTap(context, lockedMode = false) },
                                    onSimulateLocked = { viewModel.simulateDemoTap(context, lockedMode = true) },
                                    onSimulatePhotoDrop = { viewModel.simulateDemoPhotoDrop(context) }
                                )

                                NameDropTab.QUICK_SHARE -> QuickShareScreen(
                                    isServiceRunning = isServiceRunning,
                                    telemetry = telemetry,
                                    armedPhotos = armedPhotos,
                                    onArmMedia = viewModel::armMediaForDrop,
                                    onRemoveArmedPhoto = viewModel::removeArmedPhoto,
                                    onClearArmedPhotos = viewModel::clearArmedPhotos,
                                    onToggleBroadcast = { enabled ->
                                        viewModel.toggleNameDropService(context, enabled)
                                    },
                                    onLaunchQuickShare = {
                                        viewModel.launchQuickShareArmedMedia(
                                            context = context,
                                            uris = armedPhotos,
                                            mimeType = armedMimeType
                                        )
                                    }
                                )

                                NameDropTab.CARD -> MyCardScreen(
                                    cardState = myCardState,
                                    aiLoading = aiLoading,
                                    aiError = aiError,
                                    onSaveCard = { profile ->
                                        viewModel.saveContactCard(profile)
                                    },
                                    onPolishTagline = viewModel::polishTaglineWithAi,
                                    onExtractContact = viewModel::extractContactWithAi,
                                    onClearAiError = viewModel::clearAiError
                                )

                                NameDropTab.HISTORY -> HistoryScreen(
                                    dropsState = dropsState,
                                    aiLoading = aiLoading,
                                    onUnreceive = viewModel::unreceiveHistoryDrop,
                                    onSaveToContacts = { drop ->
                                        viewModel.saveHistoryDropToContacts(context, drop)
                                    },
                                    onGenerateIcebreaker = viewModel::generateIcebreaker,
                                    onDelete = viewModel::deleteHistoryDrop
                                )
                            }
                        }
                    }
                }
            }

            // Ambient top-edge aura while Live Mode is active
            if (isServiceRunning && activeOverlayDrop == null) {
                NameDropWaveOverlay(
                    triggerTimestamp = waveTimestamp,
                    ambientMode = true
                )
            }

            // Full-screen frosted-glass Contact Card / Photo Drop overlay (with burst top-edge wave on top)
            val overlayDrop = activeOverlayDrop
            if (overlayDrop != null) {
                ContactCardOverlay(
                    payload = overlayDrop,
                    outcome = activeOutcome,
                    onReceiveContact = { contactDrop, isSwap ->
                        viewModel.acceptContactDrop(context, contactDrop, isSwap)
                    },
                    onUnreceiveOrDeclineContact = { contactDrop ->
                        viewModel.unreceiveOrDeclineDrop(context, contactDrop)
                    },
                    onAcceptPhotos = { photoDrop ->
                        viewModel.acceptPhotoDrop(context, photoDrop)
                    },
                    onDismiss = viewModel::dismissOverlay
                )
            }
        }
    }
}
