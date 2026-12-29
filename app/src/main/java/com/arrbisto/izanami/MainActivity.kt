package com.arrbisto.izanami

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.arrbisto.izanami.jni.AvatarDisplayMode
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import com.arrbisto.izanami.service.IzanamiAudioDuplexService
import com.arrbisto.izanami.service.IzanamiOverlayService
import com.arrbisto.izanami.service.MemoryConsolidationWorker
import com.arrbisto.izanami.ui.launcher.FrostedLauncherScreen
import com.arrbisto.izanami.ui.splash.IzanamiSplashScreen
import com.arrbisto.izanami.ui.theme.AvatarBitmapCache
import kotlinx.coroutines.launch
import com.arrbisto.izanami.ui.tabs.AgentBrowserTab
import com.arrbisto.izanami.ui.tabs.ArchiveManagerTab
import com.arrbisto.izanami.ui.tabs.AssemblySandboxTab
import com.arrbisto.izanami.ui.tabs.AssetsHubScreen
import com.arrbisto.izanami.ui.tabs.BlackBoxTab
import com.arrbisto.izanami.ui.tabs.BlueprintTab
import com.arrbisto.izanami.ui.tabs.BotKernelTunerTab
import com.arrbisto.izanami.ui.tabs.BotLabAvatarStudioTab
import com.arrbisto.izanami.ui.tabs.BotStudioHubScreen
import com.arrbisto.izanami.ui.tabs.BotSwarmSpecLabTab
import com.arrbisto.izanami.ui.tabs.ChatTab
import com.arrbisto.izanami.ui.tabs.CppLibsManagerTab
import com.arrbisto.izanami.ui.tabs.GameCopilotTab
import com.arrbisto.izanami.ui.tabs.GameLabHubScreen
import com.arrbisto.izanami.ui.tabs.GodotBlenderStudioTab
import com.arrbisto.izanami.ui.tabs.GotchaRagTab
import com.arrbisto.izanami.ui.tabs.ImageGenStudioTab
import com.arrbisto.izanami.ui.tabs.MathsCalculusTab
import com.arrbisto.izanami.ui.tabs.MathsLabHubScreen
import com.arrbisto.izanami.ui.tabs.MathsPhysicsAstroTab
import com.arrbisto.izanami.ui.tabs.ModelsTab
import com.arrbisto.izanami.ui.tabs.OrbSkinTab
import com.arrbisto.izanami.ui.tabs.PhysicsShaderSandboxTab
import com.arrbisto.izanami.ui.tabs.PluginsManagerTab
import com.arrbisto.izanami.ui.tabs.PolygonEngineTab
import com.arrbisto.izanami.ui.tabs.ProjectsHubTab
import com.arrbisto.izanami.ui.tabs.ReLabHubScreen
import com.arrbisto.izanami.ui.tabs.ResearchScalerTab
import com.arrbisto.izanami.ui.tabs.ScratchPadTab
import com.arrbisto.izanami.ui.tabs.SkillsTab
import com.arrbisto.izanami.ui.tabs.SoulTunerTab
import com.arrbisto.izanami.ui.tabs.TerminalSandboxTab
import com.arrbisto.izanami.ui.tabs.UniversalGotchasTab
import com.arrbisto.izanami.ui.tabs.VaultTab
import com.arrbisto.izanami.ui.tabs.VoiceSettingsTab
import com.arrbisto.izanami.ui.tabs.VscodroidIdeTab
import com.arrbisto.izanami.ui.tabs.relab.ReApkBinaryScreen
import com.arrbisto.izanami.ui.tabs.relab.ReAssetRipperScreen
import com.arrbisto.izanami.ui.tabs.relab.ReBinaryDiffTraceScreen
import com.arrbisto.izanami.ui.tabs.relab.ReCliGeneratorScreen
import com.arrbisto.izanami.ui.tabs.relab.ReCodeAuditScreen
import com.arrbisto.izanami.ui.tabs.relab.ReCraftRebuildScreen
import com.arrbisto.izanami.ui.tabs.relab.ReDisasmSliceScreen
import com.arrbisto.izanami.ui.tabs.relab.ReEvidenceHexScreen
import com.arrbisto.izanami.ui.tabs.relab.ReGithubCiScreen
import com.arrbisto.izanami.ui.tabs.relab.ReLabTargetStore
import com.arrbisto.izanami.ui.theme.AmoledGlassTheme
import com.arrbisto.izanami.ui.wizard.SetupWizardScreen

class MainActivity : ComponentActivity() {
    private var pendingMinimizeAfterOverlayPermission = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        NativeIzanamiBridge.init(applicationContext)
        MemoryConsolidationWorker.schedule(applicationContext)
        lifecycleScope.launch {
            AvatarBitmapCache.getKeyedDrawable(applicationContext, AvatarDisplayMode.BUST)
            AvatarBitmapCache.getKeyedDrawable(applicationContext, AvatarDisplayMode.FULL_BODY)
        }
        enableEdgeToEdge()

        setContent {
            AmoledGlassTheme {
                IzanamiRootApp(
                    onStartOverlay = { minimizeToFloatingAvatar() },
                    onToggleDuplex = { enabled -> toggleDuplexService(enabled) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (pendingMinimizeAfterOverlayPermission && Settings.canDrawOverlays(this)) {
            pendingMinimizeAfterOverlayPermission = false
            minimizeToFloatingAvatar()
            return
        }
        // When the user taps the floating avatar (or reopens the app), close the floating bubble so UI is cleanly full screen
        stopService(Intent(this, IzanamiOverlayService::class.java))
    }

    private fun minimizeToFloatingAvatar() {
        if (!Settings.canDrawOverlays(this)) {
            pendingMinimizeAfterOverlayPermission = true
            runCatching {
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        android.net.Uri.parse("package:$packageName")
                    )
                )
            }
            return
        }
        val intent = Intent(this, IzanamiOverlayService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        // Minimize the main UI straight into the floating avatar so the user sees the rest of their phone
        moveTaskToBack(true)
    }

    private fun toggleDuplexService(enabled: Boolean) {
        val intent = Intent(this, IzanamiAudioDuplexService::class.java)
        if (enabled) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                runCatching { startForegroundService(intent) }
            } else {
                runCatching { startService(intent) }
            }
        } else {
            stopService(intent)
        }
    }
}

@Composable
private fun IzanamiRootApp(
    onStartOverlay: () -> Unit,
    onToggleDuplex: (Boolean) -> Unit
) {
    val nextRoute = if (NativeIzanamiBridge.isSetupComplete()) "home" else "wizard"
    val backStack = remember { mutableStateListOf("splash") }
    val current = backStack.lastOrNull() ?: "splash"

    fun navigate(route: String) {
        if (backStack.lastOrNull() != route) backStack.add(route)
    }

    fun pop() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        else backStack[0] = "home"
    }

    fun goHome() {
        backStack.clear()
        backStack.add("home")
    }

    val pendingIdeFile = remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
    val pendingIdeLine = remember { androidx.compose.runtime.mutableIntStateOf(1) }

    LaunchedEffect(Unit) {
        NativeIzanamiBridge.navigateEvents.collect { (route, payload) ->
            if (route == "vscodroid" && payload.isNotBlank()) {
                runCatching {
                    val obj = org.json.JSONObject(payload)
                    val file = obj.optString("file", "")
                    if (file.isNotBlank()) {
                        pendingIdeFile.value = file
                        pendingIdeLine.intValue = obj.optInt("line", 1).coerceAtLeast(1)
                    }
                }
            }
            navigate(route)
        }
    }

    BackHandler(enabled = current != "home" && current != "wizard" && current != "splash") { pop() }

    Crossfade(targetState = current, modifier = Modifier.fillMaxSize(), label = "izanami_nav") { route ->
        when {
            route == "splash" -> IzanamiSplashScreen(
                onFinished = {
                    backStack.clear()
                    backStack.add(nextRoute)
                }
            )
            route == "wizard" -> SetupWizardScreen(onComplete = { goHome() })
            route == "home" -> FrostedLauncherScreen(onOpenRoute = { navigate(it) }, onStartOverlay = onStartOverlay)
            route == "chat" -> ChatTab(onToggleDuplexService = onToggleDuplex, onBack = { pop() }, onHome = { goHome() })
            route == "blueprint" -> BlueprintTab(onBack = { pop() }, onHome = { goHome() })
            route == "models" -> ModelsTab(onBack = { pop() }, onHome = { goHome() })
            route == "soul" -> SoulTunerTab(onBack = { pop() }, onHome = { goHome() })
            route == "terminal" -> TerminalSandboxTab(onBack = { pop() }, onHome = { goHome() })
            route == "scratchpad" -> ScratchPadTab(onBack = { pop() }, onHome = { goHome() })
            route == "skills" -> SkillsTab(onBack = { pop() }, onHome = { goHome() })
            route == "gotcha_rag" -> GotchaRagTab(onBack = { pop() }, onHome = { goHome() })
            route == "blackbox" -> BlackBoxTab(onBack = { pop() }, onHome = { goHome() })
            route == "bot_lab" -> BotStudioHubScreen(onOpenSubRoute = { navigate(it) }, onBack = { pop() }, onHome = { goHome() })
            route == "bot_avatar_studio" -> BotLabAvatarStudioTab(onBack = { pop() }, onHome = { goHome() })
            route == "bot_kernel_tuner" -> BotKernelTunerTab(onBack = { pop() }, onHome = { goHome() })
            route == "bot_spec_lab" -> BotSwarmSpecLabTab(onBack = { pop() }, onHome = { goHome() })
            route == "bot_image_gen" -> ImageGenStudioTab(onBack = { pop() }, onHome = { goHome() })
            route == "orb_skin" -> OrbSkinTab(onOpenAnchorStudio = { navigate("bot_avatar_studio") }, onBack = { pop() }, onHome = { goHome() })
            route == "vault" -> VaultTab(onBack = { pop() }, onHome = { goHome() })
            route == "maths_lab" -> MathsLabHubScreen(onOpenSubRoute = { navigate(it) }, onBack = { pop() }, onHome = { goHome() })
            route == "maths_calculus" -> MathsCalculusTab(onBack = { pop() }, onHome = { goHome() })
            route == "maths_physics" -> MathsPhysicsAstroTab(onBack = { pop() }, onHome = { goHome() })
            route == "maths_assembly" -> AssemblySandboxTab(onBack = { pop() }, onHome = { goHome() })
            route == "game_lab" -> GameLabHubScreen(onOpenSubRoute = { navigate(it) }, onBack = { pop() }, onHome = { goHome() })
            route == "game_copilot" -> GameCopilotTab(onBack = { pop() }, onHome = { goHome() })
            route == "godot_blender_studio" -> GodotBlenderStudioTab(onBack = { pop() }, onHome = { goHome() })
            route == "physics_shader_sandbox" -> PhysicsShaderSandboxTab(onBack = { pop() }, onHome = { goHome() })
            route == "vscodroid" -> VscodroidIdeTab(
                initialFile = pendingIdeFile.value,
                initialLine = pendingIdeLine.intValue,
                onBack = { pop() },
                onHome = { goHome() }
            )
            route == "plugins" -> PluginsManagerTab(onBack = { pop() }, onHome = { goHome() })
            route == "re_lab" -> ReLabHubScreen(
                onOpenSubRoute = { navigate(it) },
                onBack = { pop() },
                onHome = { goHome() }
            )
            route == ReLabTargetStore.ROUTE_APK -> ReApkBinaryScreen(onBack = { pop() }, onHome = { goHome() })
            route == ReLabTargetStore.ROUTE_EVIDENCE_HEX -> ReEvidenceHexScreen(onBack = { pop() }, onHome = { goHome() })
            route == ReLabTargetStore.ROUTE_DISASM -> ReDisasmSliceScreen(onBack = { pop() }, onHome = { goHome() })
            route == ReLabTargetStore.ROUTE_CRAFT -> ReCraftRebuildScreen(
                onOpenVscodroid = { navigate("vscodroid") },
                onBack = { pop() },
                onHome = { goHome() }
            )
            route == ReLabTargetStore.ROUTE_AUDIT -> ReCodeAuditScreen(
                onOpenChat = { navigate("chat") },
                onBack = { pop() },
                onHome = { goHome() }
            )
            route == ReLabTargetStore.ROUTE_RIPPER -> ReAssetRipperScreen(
                onOpenAssets = { navigate("assets") },
                onBack = { pop() },
                onHome = { goHome() }
            )
            route == ReLabTargetStore.ROUTE_CLI_GEN -> ReCliGeneratorScreen(onBack = { pop() }, onHome = { goHome() })
            route == ReLabTargetStore.ROUTE_GITHUB_CI -> ReGithubCiScreen(onBack = { pop() }, onHome = { goHome() })
            route == ReLabTargetStore.ROUTE_BINARY_DIFF_TRACE -> ReBinaryDiffTraceScreen(onBack = { pop() }, onHome = { goHome() })
            route == "projects" -> ProjectsHubTab(
                onOpenIde = { navigate("vscodroid") },
                onOpenReLab = { navigate("re_lab") },
                onBack = { pop() },
                onHome = { goHome() }
            )
            route == "voice" -> VoiceSettingsTab(
                onToggleDuplexService = onToggleDuplex,
                onBack = { pop() },
                onHome = { goHome() }
            )
            route == "gotchas" -> UniversalGotchasTab(onBack = { pop() }, onHome = { goHome() })
            route == "browser" -> AgentBrowserTab(onBack = { pop() }, onHome = { goHome() })
            route == "research" -> ResearchScalerTab(
                onOpenBrowser = { navigate("browser") },
                onBack = { pop() },
                onHome = { goHome() }
            )
            route == "assets" -> AssetsHubScreen(onBack = { pop() }, onHome = { goHome() })
            route == "cpp_libs" -> CppLibsManagerTab(onBack = { pop() }, onHome = { goHome() })
            route == "archive" -> ArchiveManagerTab(onBack = { pop() }, onHome = { goHome() })
            route == "polygon" -> PolygonEngineTab(
                onOpenVscodroid = { navigate("vscodroid") },
                onBack = { pop() },
                onHome = { goHome() }
            )
            route.startsWith("plugin/") -> PluginsManagerTab(onBack = { pop() }, onHome = { goHome() })
            else -> FrostedLauncherScreen(onOpenRoute = { navigate(it) }, onStartOverlay = onStartOverlay)
        }
    }
}
