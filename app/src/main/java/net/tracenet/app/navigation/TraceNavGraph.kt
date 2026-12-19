package net.tracenet.app.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.R
import kotlinx.serialization.Serializable
import net.tracenet.app.registry.RegistryRowStatus
import net.tracenet.app.ui.components.TerminalBottomBar
import net.tracenet.app.ui.components.TerminalHeaderBar
import net.tracenet.app.ui.components.TerminalShellOverlay
import net.tracenet.app.ui.components.TerminalTab
import net.tracenet.app.ui.screens.BatchScanScreen
import net.tracenet.app.ui.screens.BootGateScreen
import net.tracenet.app.ui.screens.CallScreen
import net.tracenet.app.ui.screens.CliConsoleScreen
import net.tracenet.app.ui.screens.CnicScreen
import net.tracenet.app.ui.screens.ConsentScreen
import net.tracenet.app.ui.screens.FootprintScreen
import net.tracenet.app.ui.screens.HistoryScreen
import net.tracenet.app.ui.screens.IpIntelScreen
import net.tracenet.app.ui.screens.LogScreen
import net.tracenet.app.ui.screens.NetReconScreen
import net.tracenet.app.ui.screens.OsintHubScreen
import net.tracenet.app.ui.screens.PaywallScreen
import net.tracenet.app.ui.screens.PipelineScreen
import net.tracenet.app.ui.screens.RegistryScreen
import net.tracenet.app.ui.screens.ResultScreen
import net.tracenet.app.ui.screens.ScanScreen
import net.tracenet.app.ui.screens.SettingsScreen
import net.tracenet.app.ui.screens.TraceLiveScreen
import net.tracenet.app.ui.theme.LocalTraceColors
import net.tracenet.app.viewmodel.BatchScanViewModel
import net.tracenet.app.viewmodel.CallViewModel
import net.tracenet.app.viewmodel.CliConsoleViewModel
import net.tracenet.app.viewmodel.CnicViewModel
import net.tracenet.app.viewmodel.FootprintViewModel
import net.tracenet.app.viewmodel.HistoryViewModel
import net.tracenet.app.viewmodel.IpIntelViewModel
import net.tracenet.app.viewmodel.LogViewModel
import net.tracenet.app.viewmodel.NetReconViewModel
import net.tracenet.app.viewmodel.OsintHubViewModel
import net.tracenet.app.viewmodel.PipelineViewModel
import net.tracenet.app.viewmodel.RegistryViewModel
import net.tracenet.app.viewmodel.ResultViewModel
import net.tracenet.app.viewmodel.ScanViewModel
import net.tracenet.app.viewmodel.SettingsViewModel
import net.tracenet.app.viewmodel.TraceViewModel

@Serializable object BootGateRoute
@Serializable object ScanRoute
@Serializable data class PipelineRoute(val e164: String, val countryCode: String = "+92")
@Serializable data class ResultRoute(val e164: String = "")
@Serializable data class FootprintRoute(val e164: String = "")
@Serializable data class CnicRoute(val reversePhone: String = "")
@Serializable data class TraceLiveRoute(val targetE164: String = "")
@Serializable data class IpIntelRoute(val initialIp: String = "")
@Serializable data class CallRoute(val target: String = "")
@Serializable object HistoryRoute
@Serializable object LogRoute
@Serializable object RegistryRoute
@Serializable object SettingsRoute
@Serializable object ConsentRoute
@Serializable object PaywallRoute
@Serializable data class NetReconRoute(val initialDomain: String = "")
@Serializable object BatchScanRoute
@Serializable object CliConsoleRoute
@Serializable object OsintHubRoute

@Composable
fun TraceNavGraph() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val dest = backStackEntry?.destination
    val scanVm: ScanViewModel = hiltViewModel()
    val scanState by scanVm.uiState.collectAsStateWithLifecycle()
    val settingsVm: SettingsViewModel = hiltViewModel()
    val settingsState by settingsVm.uiState.collectAsStateWithLifecycle()

    net.tracenet.app.ui.theme.TraceNetTheme(themeMode = settingsState.themeMode) {
        val colors = LocalTraceColors.current
        val isBoot = dest == null || dest.hasRoute<BootGateRoute>()
    val isConsent = dest?.hasRoute<ConsentRoute>() == true
    val showBottomBar = !isBoot && !isConsent && (
        dest.hasRoute<ScanRoute>() ||
            dest.hasRoute<ResultRoute>() ||
            dest.hasRoute<TraceLiveRoute>() ||
            dest.hasRoute<CnicRoute>() ||
            dest.hasRoute<LogRoute>()
        )

    val activeTab = when {
        dest?.hasRoute<ResultRoute>() == true -> TerminalTab.INTEL
        dest?.hasRoute<TraceLiveRoute>() == true -> TerminalTab.TRACE
        dest?.hasRoute<CnicRoute>() == true -> TerminalTab.ID
        dest?.hasRoute<LogRoute>() == true -> TerminalTab.LOG
        else -> TerminalTab.SCAN
    }

    val screenTitle = when {
        dest?.hasRoute<ScanRoute>() == true -> stringResource(R.string.screen_scan)
        dest?.hasRoute<PipelineRoute>() == true -> stringResource(R.string.screen_pipeline)
        dest?.hasRoute<ResultRoute>() == true -> stringResource(R.string.screen_result)
        dest?.hasRoute<FootprintRoute>() == true -> stringResource(R.string.screen_footprint)
        dest?.hasRoute<CnicRoute>() == true -> stringResource(R.string.screen_cnic)
        dest?.hasRoute<TraceLiveRoute>() == true -> stringResource(R.string.screen_trace)
        dest?.hasRoute<IpIntelRoute>() == true -> stringResource(R.string.screen_ip_intel)
        dest?.hasRoute<CallRoute>() == true -> stringResource(R.string.screen_call)
        dest?.hasRoute<HistoryRoute>() == true -> stringResource(R.string.screen_history)
        dest?.hasRoute<LogRoute>() == true -> stringResource(R.string.screen_log)
        dest?.hasRoute<RegistryRoute>() == true -> stringResource(R.string.screen_registry)
        dest?.hasRoute<SettingsRoute>() == true -> stringResource(R.string.screen_settings)
        dest?.hasRoute<ConsentRoute>() == true -> stringResource(R.string.screen_consent)
        dest?.hasRoute<PaywallRoute>() == true -> stringResource(R.string.screen_paywall)
        dest?.hasRoute<NetReconRoute>() == true -> stringResource(R.string.screen_net_recon)
        dest?.hasRoute<BatchScanRoute>() == true -> stringResource(R.string.screen_batch_scan)
        dest?.hasRoute<CliConsoleRoute>() == true -> stringResource(R.string.screen_cli)
        dest?.hasRoute<OsintHubRoute>() == true -> stringResource(R.string.screen_osint_hub)
        else -> "boot"
    }

    val readyAdapters = settingsState.rows.count { it.status == RegistryRowStatus.READY }
    val totalAdapters = settingsState.rows.size
    val hudSummary = "REG:${readyAdapters}/${totalAdapters} READY // TIER:${settingsState.activePlan} // BUF:${scanState.recentLookups.size}"

    TerminalShellOverlay {
        Scaffold(
            containerColor = androidx.compose.ui.graphics.Color.Transparent,
            topBar = {
                if (!isBoot) {
                    TerminalHeaderBar(
                        screenName = screenTitle,
                        isOffline = scanState.isOffline,
                        showBack = !showBottomBar && !isConsent,
                        onBack = { navController.popBackStack() },
                        onCliClick = if (isConsent || dest.hasRoute<CliConsoleRoute>()) null else ({
                            navController.navigate(CliConsoleRoute)
                        }),
                        onHistoryClick = { navController.navigate(HistoryRoute) },
                        onSettingsClick = { navController.navigate(SettingsRoute) },
                        hudSummary = if (isConsent) null else hudSummary
                    )
                }
            },
            bottomBar = {
                if (showBottomBar) {
                    TerminalBottomBar(
                        activeTab = activeTab,
                        onTabSelected = { tab ->
                            val route: Any = when (tab) {
                                TerminalTab.SCAN -> ScanRoute
                                TerminalTab.INTEL -> ResultRoute()
                                TerminalTab.TRACE -> TraceLiveRoute()
                                TerminalTab.ID -> CnicRoute()
                                TerminalTab.LOG -> LogRoute
                            }
                            navController.navigate(route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                    )
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                NavHost(
                    navController = navController,
                    startDestination = BootGateRoute
                ) {
                    composable<BootGateRoute> {
                        BootGateScreen(
                            onEnterTerminal = {
                                val next: Any = if (settingsState.consentAccepted) ScanRoute else ConsentRoute
                                navController.navigate(next) {
                                    popUpTo<BootGateRoute> { inclusive = true }
                                }
                            }
                        )
                    }

                    composable<ConsentRoute> {
                        ConsentScreen(
                            onAccept = {
                                settingsVm.acceptConsent()
                                navController.navigate(ScanRoute) {
                                    popUpTo<ConsentRoute> { inclusive = true }
                                }
                            }
                        )
                    }

                    composable<ScanRoute> {
                        ScanScreen(
                            uiState = scanState,
                            onPhoneChanged = scanVm::onPhoneChanged,
                            onCountrySelected = scanVm::onCountrySelected,
                            onRunLookup = {
                                val normalized = scanVm.validateAndPrepare()
                                if (normalized != null) {
                                    navController.navigate(
                                        PipelineRoute(
                                            e164 = normalized.e164,
                                            countryCode = scanState.selectedCountry.dialCode
                                        )
                                    )
                                }
                            },
                            onOpenRecent = { item ->
                                navController.navigate(ResultRoute(e164 = item.e164))
                            },
                            onOpenHistory = { navController.navigate(HistoryRoute) },
                            onOpenRegistry = { navController.navigate(RegistryRoute) },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            onOpenIpIntel = { navController.navigate(IpIntelRoute()) },
                            onOpenCall = { navController.navigate(CallRoute()) },
                            onOpenPaywall = { navController.navigate(PaywallRoute) },
                            onOpenNetRecon = { navController.navigate(NetReconRoute()) },
                            onOpenBatchScan = { navController.navigate(BatchScanRoute) },
                            onOpenCliShell = { navController.navigate(CliConsoleRoute) },
                            onOpenOsintHub = { navController.navigate(OsintHubRoute) }
                        )
                    }

                    composable<PipelineRoute> { entry ->
                        val args = entry.toRoute<PipelineRoute>()
                        val pipelineVm: PipelineViewModel = hiltViewModel()
                        val pipelineState by pipelineVm.state.collectAsStateWithLifecycle()
                        LaunchedEffect(args.e164) {
                            pipelineVm.startPipeline(args.e164, args.countryCode)
                        }
                        PipelineScreen(
                            state = pipelineState,
                            onOpenResult = {
                                navController.navigate(ResultRoute(e164 = pipelineState.targetE164)) {
                                    popUpTo<PipelineRoute> { inclusive = true }
                                }
                            },
                            onAbort = {
                                pipelineVm.abort()
                                navController.popBackStack()
                            },
                            onOpenSettings = { navController.navigate(SettingsRoute) },
                            onOpenWaOsint = { navController.navigate(OsintHubRoute) }
                        )
                    }

                    composable<ResultRoute> { entry ->
                        val args = entry.toRoute<ResultRoute>()
                        val resultVm: ResultViewModel = hiltViewModel()
                        val resultState by resultVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(args.e164) {
                            if (args.e164.isNotBlank()) resultVm.selectNumber(args.e164)
                        }
                        ResultScreen(
                            uiState = resultState,
                            onTraceExact = { num -> navController.navigate(TraceLiveRoute(num)) },
                            onOpenFootprint = { num -> navController.navigate(FootprintRoute(num)) },
                            onOpenCall = { num -> navController.navigate(CallRoute(num)) },
                            onOpenCnicReverse = { num -> navController.navigate(CnicRoute(reversePhone = num)) }
                        )
                    }

                    composable<FootprintRoute> { entry ->
                        val args = entry.toRoute<FootprintRoute>()
                        val fpVm: FootprintViewModel = hiltViewModel()
                        val fpState by fpVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(args.e164) {
                            if (args.e164.isNotBlank()) fpVm.setTarget(args.e164)
                        }
                        FootprintScreen(
                            uiState = fpState,
                            onBatchRerun = fpVm::batchRerun,
                            onOpenAttribution = fpVm::selectAttribution
                        )
                    }

                    composable<CnicRoute> { entry ->
                        val args = entry.toRoute<CnicRoute>()
                        val cnicVm: CnicViewModel = hiltViewModel()
                        val cnicState by cnicVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(args.reversePhone) {
                            if (args.reversePhone.isNotBlank()) {
                                cnicVm.onPhoneReverseChanged(args.reversePhone)
                                cnicVm.runReverseLookup(args.reversePhone)
                            }
                        }
                        CnicScreen(
                            uiState = cnicState,
                            onCnicChanged = cnicVm::onCnicInputChanged,
                            onPhoneReverseChanged = cnicVm::onPhoneReverseChanged,
                            onValidateAndTower = cnicVm::validateCnicAndRunTower,
                            onDispatch668 = cnicVm::dispatch668Sms,
                            onRead668 = cnicVm::read668Reply,
                            onRunReverse = { cnicVm.runReverseLookup() }
                        )
                    }

                    composable<TraceLiveRoute> { entry ->
                        val args = entry.toRoute<TraceLiveRoute>()
                        val traceVm: TraceViewModel = hiltViewModel()
                        val traceState by traceVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(args.targetE164) {
                            if (args.targetE164.isNotBlank()) traceVm.setTargetNumber(args.targetE164)
                        }
                        TraceLiveScreen(
                            uiState = traceState,
                            onToggleLiveMode = traceVm::setLiveMode,
                            onGenerateLink = traceVm::generateTraceLink,
                            onRefresh = traceVm::refreshNow,
                            onStop = traceVm::stopTrace,
                            onGpsFix = traceVm::recordLocalDeviceFix,
                            onGpsDenied = traceVm::onGpsDeniedActivateIpFallback
                        )
                    }

                    composable<IpIntelRoute> { entry ->
                        val args = entry.toRoute<IpIntelRoute>()
                        val ipVm: IpIntelViewModel = hiltViewModel()
                        val ipState by ipVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(args.initialIp) {
                            if (args.initialIp.isNotBlank()) ipVm.enrichIp(args.initialIp)
                        }
                        IpIntelScreen(
                            uiState = ipState,
                            onIpChanged = ipVm::onIpInputChanged,
                            onEnrichIp = ipVm::enrichIp,
                            onFetchMyPublicIp = ipVm::fetchMyPublicIp
                        )
                    }

                    composable<CallRoute> { entry ->
                        val args = entry.toRoute<CallRoute>()
                        val callVm: CallViewModel = hiltViewModel()
                        val callState by callVm.callState.collectAsStateWithLifecycle()
                        CallScreen(
                            initialTarget = args.target,
                            callState = callState,
                            onStartWebRtc = callVm::startWebRtcCall,
                            onToggleMute = callVm::toggleMute,
                            onToggleSpeaker = callVm::toggleSpeaker,
                            onHangUp = callVm::hangUp,
                            onInspectPeerIp = { ip -> navController.navigate(IpIntelRoute(initialIp = ip)) }
                        )
                    }

                    composable<HistoryRoute> {
                        val histVm: HistoryViewModel = hiltViewModel()
                        val histState by histVm.uiState.collectAsStateWithLifecycle()
                        HistoryScreen(
                            uiState = histState,
                            onQueryChanged = histVm::onQueryChanged,
                            onFilterChanged = histVm::onFilterChanged,
                            onSelectLookup = { item -> navController.navigate(ResultRoute(e164 = item.e164)) },
                            onDeleteLookup = histVm::deleteItem
                        )
                    }

                    composable<LogRoute> {
                        val logVm: LogViewModel = hiltViewModel()
                        val logState by logVm.uiState.collectAsStateWithLifecycle()
                        LogScreen(
                            uiState = logState,
                            onQueryChanged = logVm::onQueryChanged,
                            onRequestExportText = logVm::exportLogsPlainText
                        )
                    }

                    composable<RegistryRoute> {
                        val regVm: RegistryViewModel = hiltViewModel()
                        val regState by regVm.uiState.collectAsStateWithLifecycle()
                        RegistryScreen(
                            uiState = regState,
                            onHotReload = regVm::hotReload,
                            onToggleEnabled = regVm::toggleEnabled,
                            onPasteRows = regVm::pasteRows,
                            onApplyEditorJson = regVm::applyEditorJson
                        )
                    }

                    composable<SettingsRoute> {
                        SettingsScreen(
                            uiState = settingsState,
                            onSaveConfig = settingsVm::saveConfig,
                            onToggleAdapter = settingsVm::toggleAdapter,
                            onSaveSecretKey = settingsVm::saveUserSecretKey,
                            onSelectThemeMode = settingsVm::setThemeMode,
                            onOpenRegistry = { navController.navigate(RegistryRoute) },
                            onOpenConsent = { navController.navigate(ConsentRoute) },
                            onOpenPaywall = { navController.navigate(PaywallRoute) }
                        )
                    }

                    composable<PaywallRoute> {
                        PaywallScreen(
                            activePlan = settingsState.activePlan,
                            quotaUsed = settingsState.quotaUsed,
                            onSelectPlan = settingsVm::selectPlan
                        )
                    }

                    composable<NetReconRoute> { entry ->
                        val args = entry.toRoute<NetReconRoute>()
                        val reconVm: NetReconViewModel = hiltViewModel()
                        val reconState by reconVm.uiState.collectAsStateWithLifecycle()
                        LaunchedEffect(args.initialDomain) {
                            if (args.initialDomain.isNotBlank()) reconVm.runProbe(args.initialDomain)
                        }
                        NetReconScreen(
                            uiState = reconState,
                            onDomainChanged = reconVm::onDomainChanged,
                            onRunProbe = reconVm::runProbe
                        )
                    }

                    composable<OsintHubRoute> {
                        val osintVm: OsintHubViewModel = hiltViewModel()
                        val osintState by osintVm.uiState.collectAsStateWithLifecycle()
                        OsintHubScreen(
                            uiState = osintState,
                            onSelectTab = osintVm::selectTab,
                            onEmailChanged = osintVm::onEmailChanged,
                            onRunEmail = osintVm::runEmailOsint,
                            onHandleChanged = osintVm::onHandleChanged,
                            onRunHandle = osintVm::runHandleOsint,
                            onDomainChanged = osintVm::onDomainChanged,
                            onRunDomain = osintVm::runSubdomainArchive,
                            onInspectSubdomain = { host -> navController.navigate(NetReconRoute(initialDomain = host)) },
                            onIocChanged = osintVm::onIocChanged,
                            onDefang = osintVm::defangIoc,
                            onRefang = osintVm::refangIoc,
                            onHash = osintVm::hashIoc,
                            onExtractIocs = osintVm::extractIocs,
                            onEncodeB64 = osintVm::encodeBase64,
                            onDecodeB64 = osintVm::decodeBase64,
                            onEncodeUrl = osintVm::encodeUrl,
                            onDecodeUrl = osintVm::decodeUrl,
                            onInspectImage = osintVm::inspectImage,
                            onLookalikeChanged = osintVm::onLookalikeChanged,
                            onGenerateLookalikes = osintVm::generateLookalikes,
                            onProbeLookalikeDns = osintVm::probeLookalikeDns,
                            onWaPhoneChanged = osintVm::onWaPhoneChanged,
                            onRunWaOsint = osintVm::runWaOsint,
                            onSaveWaRapidApiKey = osintVm::saveWaRapidApiKey
                        )
                    }

                    composable<BatchScanRoute> {
                        val batchVm: BatchScanViewModel = hiltViewModel()
                        val batchState by batchVm.uiState.collectAsStateWithLifecycle()
                        BatchScanScreen(
                            uiState = batchState,
                            onInputChanged = batchVm::onInputChanged,
                            onDefaultCountryChanged = batchVm::onDefaultCountryChanged,
                            onImportText = batchVm::appendImportedText,
                            onRunBatch = batchVm::runBatch,
                            onOpenResult = { e164 -> navController.navigate(ResultRoute(e164 = e164)) }
                        )
                    }

                    composable<CliConsoleRoute> {
                        val cliVm: CliConsoleViewModel = hiltViewModel()
                        val cliState by cliVm.uiState.collectAsStateWithLifecycle()
                        CliConsoleScreen(
                            uiState = cliState,
                            onInputChanged = cliVm::onInputChanged,
                            onApplyQuickCommand = cliVm::applyQuickCommand,
                            onExecute = { cliVm.executeCommand() }
                        )
                    }
                }
            }
        }
    }
    }
}
