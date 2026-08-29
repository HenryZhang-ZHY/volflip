package zone.shuzhi.volflip.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import zone.shuzhi.volflip.R
import zone.shuzhi.volflip.core.ConnectionState
import zone.shuzhi.volflip.core.HostDevice
import zone.shuzhi.volflip.core.KeyMode
import zone.shuzhi.volflip.core.PageAction
import zone.shuzhi.volflip.core.UnavailableReason
import zone.shuzhi.volflip.data.UserSettings
import zone.shuzhi.volflip.data.UserSettingsRepository
import zone.shuzhi.volflip.ui.theme.Coral
import zone.shuzhi.volflip.ui.theme.ElectricIndigo
import zone.shuzhi.volflip.ui.theme.Mint

private enum class AppScreen { HOME, DEVICES, SETTINGS }

@Composable
fun VolflipApp(
    settingsRepository: UserSettingsRepository,
    sessionState: StateFlow<ConnectionState>,
    pageActions: SharedFlow<PageAction>,
    onRequestHosts: ((List<HostDevice>) -> Unit) -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onConnect: (HostDevice) -> Unit,
    onDisconnect: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onFocusModeChanged: (Boolean) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle(UserSettings())
    val connection by sessionState.collectAsStateWithLifecycle()
    var screen by rememberSaveable { mutableStateOf(AppScreen.HOME) }
    var focusMode by rememberSaveable { mutableStateOf(false) }
    var hosts by remember { mutableStateOf(emptyList<HostDevice>()) }

    if (!settings.onboardingComplete) {
        WelcomeScreen(
            onContinue = {
                scope.launch { settingsRepository.setOnboardingComplete(true) }
                onRequestHosts { result ->
                    hosts = result
                    screen = AppScreen.DEVICES
                }
            },
        )
        return
    }

    if (focusMode) {
        FocusScreen(
            connection = connection,
            pageActions = pageActions,
            onExit = { focusMode = false },
            onFocusModeChanged = onFocusModeChanged,
        )
        return
    }

    AnimatedContent(targetState = screen, label = "screen") { destination ->
        when (destination) {
            AppScreen.HOME -> HomeScreen(
                connection = connection,
                onChooseDevice = {
                    onRequestHosts { result ->
                        hosts = result
                        screen = AppScreen.DEVICES
                    }
                },
                onDisconnect = onDisconnect,
                onSettings = { screen = AppScreen.SETTINGS },
                onFocus = { focusMode = true },
            )

            AppScreen.DEVICES -> DeviceScreen(
                hosts = hosts,
                connection = connection,
                onBack = { screen = AppScreen.HOME },
                onRefresh = { onRequestHosts { hosts = it } },
                onOpenBluetoothSettings = onOpenBluetoothSettings,
                onConnect = { host ->
                    onConnect(host)
                    screen = AppScreen.HOME
                },
            )

            AppScreen.SETTINGS -> SettingsScreen(
                settings = settings,
                onBack = { screen = AppScreen.HOME },
                onMappingFlipped = { scope.launch { settingsRepository.setMappingFlipped(it) } },
                onKeyMode = { scope.launch { settingsRepository.setKeyMode(it) } },
                onHaptics = { scope.launch { settingsRepository.setHapticsEnabled(it) } },
                onAutoReconnect = { scope.launch { settingsRepository.setAutoReconnect(it) } },
                onForgetHost = { scope.launch { settingsRepository.forgetHost() } },
                onOpenAccessibilitySettings = onOpenAccessibilitySettings,
            )
        }
    }
}

@Composable
private fun WelcomeScreen(onContinue: () -> Unit) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(WindowInsets.statusBars)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .padding(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.brand_wordmark),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Column {
                WelcomeIllustration()
                Spacer(Modifier.height(36.dp))
                Text(
                    text = stringResource(R.string.welcome_title),
                    style = MaterialTheme.typography.displaySmall,
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = stringResource(R.string.welcome_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(28.dp))
                BenefitRow(Icons.Rounded.SwapVert, R.string.welcome_benefit_buttons)
                BenefitRow(Icons.Rounded.Keyboard, R.string.welcome_benefit_keyboard)
                BenefitRow(Icons.Rounded.Shield, R.string.welcome_benefit_private)
            }
            Column {
                Button(
                    onClick = onContinue,
                    modifier = Modifier.fillMaxWidth().height(56.dp),
                    shape = RoundedCornerShape(18.dp),
                ) {
                    Text(stringResource(R.string.get_started))
                    Spacer(Modifier.size(8.dp))
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stringResource(R.string.permission_promise),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun WelcomeIllustration() {
    Box(modifier = Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(SoftColor, radius = size.minDimension * 0.45f, center = center)
            drawCircle(Coral.copy(alpha = 0.22f), radius = 42.dp.toPx(), center = center + Offset(78.dp.toPx(), -40.dp.toPx()))
            drawCircle(Mint.copy(alpha = 0.25f), radius = 31.dp.toPx(), center = center + Offset(-82.dp.toPx(), 48.dp.toPx()))
        }
        Surface(
            modifier = Modifier.size(width = 92.dp, height = 158.dp),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.onBackground,
            shadowElevation = 10.dp,
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Icon(Icons.Rounded.ArrowUpward, null, tint = MaterialTheme.colorScheme.background)
                Spacer(Modifier.height(30.dp))
                Icon(Icons.Rounded.ArrowDownward, null, tint = MaterialTheme.colorScheme.background)
            }
        }
    }
}

private val SoftColor = Color(0xFFDCD9FF)

@Composable
private fun BenefitRow(icon: ImageVector, text: Int) {
    Row(
        modifier = Modifier.padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.padding(9.dp).size(20.dp),
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
        Spacer(Modifier.size(14.dp))
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun HomeScreen(
    connection: ConnectionState,
    onChooseDevice: () -> Unit,
    onDisconnect: () -> Unit,
    onSettings: () -> Unit,
    onFocus: () -> Unit,
) {
    val connected = connection is ConnectionState.Connected
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.statusBars)
                    .padding(start = 24.dp, end = 12.dp, top = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.brand_wordmark),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                IconButton(onClick = onSettings) {
                    Icon(Icons.Rounded.Settings, stringResource(R.string.settings_title))
                }
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = 28.dp,
                bottom = 36.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                Text(stringResource(R.string.home_eyebrow), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(stringResource(R.string.home_title), style = MaterialTheme.typography.displaySmall)
            }
            item { ConnectionCard(connection) }
            item {
                if (connected) {
                    Button(
                        onClick = onFocus,
                        modifier = Modifier.fillMaxWidth().height(58.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(Icons.Rounded.Lock, null)
                        Spacer(Modifier.size(10.dp))
                        Text(stringResource(R.string.enter_focus_mode))
                    }
                    TextButton(onClick = onDisconnect, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.disconnect))
                    }
                } else {
                    Button(
                        onClick = onChooseDevice,
                        modifier = Modifier.fillMaxWidth().height(58.dp),
                        shape = RoundedCornerShape(18.dp),
                    ) {
                        Icon(Icons.Rounded.Bluetooth, null)
                        Spacer(Modifier.size(10.dp))
                        Text(stringResource(R.string.choose_device))
                    }
                }
            }
            item { VolumeGuide(enabled = connected) }
            item {
                Text(
                    stringResource(R.string.home_tip),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ConnectionCard(connection: ConnectionState) {
    val presentation = connectionPresentation(connection)
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        shape = RoundedCornerShape(28.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(22.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StatusOrb(active = connection is ConnectionState.Connected || connection is ConnectionState.Connecting)
            Spacer(Modifier.size(18.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(presentation.title),
                    style = MaterialTheme.typography.titleLarge,
                )
                Text(
                    presentation.detail,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (connection is ConnectionState.Connected) {
                Icon(Icons.Rounded.Check, null, tint = Mint)
            }
        }
    }
}

private data class ConnectionPresentation(val title: Int, val detail: String)

@Composable
private fun connectionPresentation(state: ConnectionState): ConnectionPresentation = when (state) {
    is ConnectionState.Connected -> ConnectionPresentation(R.string.connected, state.host.name)
    is ConnectionState.Connecting -> ConnectionPresentation(R.string.connecting, state.host.name)
    ConnectionState.Ready -> ConnectionPresentation(
        R.string.ready,
        stringResource(R.string.ready_detail),
    )
    is ConnectionState.Failed -> ConnectionPresentation(
        R.string.connection_failed,
        stringResource(R.string.connection_failed_detail),
    )
    is ConnectionState.Unavailable -> when (state.reason) {
        UnavailableReason.PERMISSION_REQUIRED -> ConnectionPresentation(
            R.string.permission_needed,
            stringResource(R.string.permission_needed_detail),
        )
        UnavailableReason.BLUETOOTH_OFF -> ConnectionPresentation(
            R.string.bluetooth_off,
            stringResource(R.string.bluetooth_off_detail),
        )
        else -> ConnectionPresentation(
            R.string.not_connected,
            stringResource(R.string.not_connected_detail),
        )
    }
}

@Composable
private fun StatusOrb(active: Boolean) {
    val transition = rememberInfiniteTransition(label = "status")
    val pulse by transition.animateFloat(
        initialValue = 0.75f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulse",
    )
    Box(modifier = Modifier.size(64.dp), contentAlignment = Alignment.Center) {
        if (active) {
            Canvas(Modifier.fillMaxSize()) {
                drawCircle(Mint.copy(alpha = 0.16f * pulse), radius = size.minDimension * pulse / 2)
            }
        }
        Surface(
            modifier = Modifier.size(46.dp),
            shape = CircleShape,
            color = if (active) Mint else MaterialTheme.colorScheme.surfaceVariant,
        ) {
            Icon(
                if (active) Icons.Rounded.BluetoothConnected else Icons.Rounded.Bluetooth,
                contentDescription = null,
                modifier = Modifier.padding(11.dp),
                tint = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun VolumeGuide(enabled: Boolean) {
    Card(shape = RoundedCornerShape(24.dp)) {
        Column(modifier = Modifier.padding(20.dp)) {
            Text(stringResource(R.string.volume_guide_title), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                VolumeKey(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.ArrowUpward,
                    label = stringResource(R.string.next_page),
                    enabled = enabled,
                )
                VolumeKey(
                    modifier = Modifier.weight(1f),
                    icon = Icons.Rounded.ArrowDownward,
                    label = stringResource(R.string.previous_page),
                    enabled = enabled,
                )
            }
        }
    }
}

@Composable
private fun VolumeKey(modifier: Modifier, icon: ImageVector, label: String, enabled: Boolean) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = if (enabled) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceVariant,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 18.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, null)
            Spacer(Modifier.height(7.dp))
            Text(label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DeviceScreen(
    hosts: List<HostDevice>,
    connection: ConnectionState,
    onBack: () -> Unit,
    onRefresh: () -> Unit,
    onOpenBluetoothSettings: () -> Unit,
    onConnect: (HostDevice) -> Unit,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.devices_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text(stringResource(R.string.devices_explainer), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
            }
            if (hosts.isEmpty()) {
                item { EmptyDevices(onOpenBluetoothSettings) }
            } else {
                items(hosts, key = { it.address }) { host ->
                    HostCard(
                        host = host,
                        connected = connection is ConnectionState.Connected && connection.host.address == host.address,
                        onClick = { onConnect(host) },
                    )
                }
            }
            item {
                OutlinedButton(
                    onClick = onOpenBluetoothSettings,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Icon(Icons.Rounded.Add, null)
                    Spacer(Modifier.size(8.dp))
                    Text(stringResource(R.string.pair_new_device))
                }
                TextButton(onClick = onRefresh, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.refresh_list))
                }
            }
        }
    }
}

@Composable
private fun HostCard(host: HostDevice, connected: Boolean, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (connected) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surface,
        ),
    ) {
        ListItem(
            headlineContent = { Text(host.name, fontWeight = FontWeight.SemiBold) },
            supportingContent = { Text(if (connected) stringResource(R.string.connected) else stringResource(R.string.paired)) },
            leadingContent = {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceVariant) {
                    Icon(Icons.Rounded.Devices, null, modifier = Modifier.padding(10.dp))
                }
            },
            trailingContent = {
                Icon(if (connected) Icons.Rounded.Check else Icons.Rounded.ChevronRight, null)
            },
            colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}

@Composable
private fun EmptyDevices(onOpenBluetoothSettings: () -> Unit) {
    Card(shape = RoundedCornerShape(24.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(Icons.Rounded.PhoneAndroid, null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.no_paired_devices), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.no_paired_devices_detail),
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Button(onClick = onOpenBluetoothSettings) { Text(stringResource(R.string.open_bluetooth_settings)) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    settings: UserSettings,
    onBack: () -> Unit,
    onMappingFlipped: (Boolean) -> Unit,
    onKeyMode: (KeyMode) -> Unit,
    onHaptics: (Boolean) -> Unit,
    onAutoReconnect: (Boolean) -> Unit,
    onForgetHost: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(20.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            item {
                SettingsGroup(title = stringResource(R.string.settings_turning)) {
                    Text(stringResource(R.string.output_key), fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = settings.keyMode == KeyMode.PAGE_KEYS,
                            onClick = { onKeyMode(KeyMode.PAGE_KEYS) },
                            label = { Text(stringResource(R.string.page_keys)) },
                        )
                        FilterChip(
                            selected = settings.keyMode == KeyMode.ARROW_KEYS,
                            onClick = { onKeyMode(KeyMode.ARROW_KEYS) },
                            label = { Text(stringResource(R.string.arrow_keys)) },
                        )
                    }
                    HorizontalDivider(Modifier.padding(vertical = 10.dp))
                    SettingsSwitch(
                        icon = Icons.Rounded.SwapVert,
                        title = stringResource(R.string.flip_buttons),
                        detail = stringResource(R.string.flip_buttons_detail),
                        checked = settings.mappingFlipped,
                        onCheckedChange = onMappingFlipped,
                    )
                    SettingsSwitch(
                        icon = Icons.Rounded.NotificationsNone,
                        title = stringResource(R.string.haptics),
                        detail = stringResource(R.string.haptics_detail),
                        checked = settings.hapticsEnabled,
                        onCheckedChange = onHaptics,
                    )
                }
            }
            item {
                SettingsGroup(title = stringResource(R.string.settings_session)) {
                    SettingsSwitch(
                        icon = Icons.Rounded.BluetoothConnected,
                        title = stringResource(R.string.auto_reconnect),
                        detail = stringResource(R.string.auto_reconnect_detail),
                        checked = settings.autoReconnect,
                        onCheckedChange = onAutoReconnect,
                    )
                    AnimatedVisibility(visible = settings.lastHostName != null) {
                        Column {
                            HorizontalDivider(Modifier.padding(vertical = 10.dp))
                            Text(
                                stringResource(R.string.remembered_device, settings.lastHostName.orEmpty()),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(onClick = onForgetHost) { Text(stringResource(R.string.forget_device)) }
                        }
                    }
                }
            }
            item {
                SettingsGroup(title = stringResource(R.string.settings_accessibility)) {
                    SettingsLink(
                        icon = Icons.Rounded.AccessibilityNew,
                        title = stringResource(R.string.global_buttons),
                        detail = stringResource(R.string.global_buttons_detail),
                        onClick = onOpenAccessibilitySettings,
                    )
                }
            }
            item {
                SettingsGroup(title = stringResource(R.string.settings_privacy)) {
                    SettingsLink(
                        icon = Icons.Rounded.Shield,
                        title = stringResource(R.string.offline_private),
                        detail = stringResource(R.string.offline_private_detail),
                        onClick = {},
                        showChevron = false,
                    )
                }
            }
            item {
                Text(
                    stringResource(R.string.version_label),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column {
        Text(
            title.uppercase(),
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
        Card(shape = RoundedCornerShape(24.dp)) {
            Column(modifier = Modifier.padding(18.dp), content = content)
        }
    }
}

@Composable
private fun SettingsSwitch(
    icon: ImageVector,
    title: String,
    detail: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SettingsLink(
    icon: ImageVector,
    title: String,
    detail: String,
    onClick: () -> Unit,
    showChevron: Boolean = true,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = {})
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 14.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (showChevron) Icon(Icons.Rounded.ChevronRight, null)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FocusScreen(
    connection: ConnectionState,
    pageActions: SharedFlow<PageAction>,
    onExit: () -> Unit,
    onFocusModeChanged: (Boolean) -> Unit,
) {
    var lastAction by remember { mutableStateOf<PageAction?>(null) }
    DisposableEffect(Unit) {
        onFocusModeChanged(true)
        onDispose { onFocusModeChanged(false) }
    }
    LaunchedEffect(pageActions) {
        pageActions.collect { action ->
            lastAction = action
            delay(500)
            if (lastAction == action) lastAction = null
        }
    }
    BackHandler(enabled = true) {}
    Box(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(28.dp),
    ) {
        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Surface(shape = CircleShape, color = Color(0xFF17251F)) {
                Icon(
                    Icons.Rounded.BluetoothConnected,
                    null,
                    modifier = Modifier.padding(14.dp),
                    tint = Mint,
                )
            }
            Spacer(Modifier.height(18.dp))
            Text(
                if (connection is ConnectionState.Connected) connection.host.name
                else stringResource(R.string.not_connected),
                color = Color(0xFFD8D8DC),
                style = MaterialTheme.typography.titleLarge,
            )
            Text(
                stringResource(R.string.focus_hint),
                color = Color(0xFF77777F),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(34.dp))
            AnimatedVisibility(visible = lastAction != null) {
                Text(
                    if (lastAction == PageAction.NEXT) stringResource(R.string.next_page)
                    else stringResource(R.string.previous_page),
                    color = Color.White,
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
        Surface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .combinedClickable(onClick = {}, onLongClick = onExit),
            shape = RoundedCornerShape(20.dp),
            color = Color(0xFF17171C),
        ) {
            Text(
                stringResource(R.string.hold_to_exit),
                modifier = Modifier.padding(18.dp),
                color = Color(0xFF9B9BA2),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelLarge,
            )
        }
    }
}
