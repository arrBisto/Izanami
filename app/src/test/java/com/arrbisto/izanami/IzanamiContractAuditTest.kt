package com.arrbisto.izanami

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.arrbisto.izanami.jni.NativeIzanamiBridge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class IzanamiContractAuditTest {

    private fun findRepoRoot(): File? {
        var dir: File? = File(System.getProperty("user.dir") ?: ".")
        repeat(4) {
            if (dir != null && File(dir, "CMakeLists.txt").isFile && File(dir, "native/include/izanami_c_abi.h").isFile) {
                return dir
            }
            dir = dir?.parentFile
        }
        return null
    }

    @Test
    fun bridgeInitializesAndReportsDiagnosticsWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        NativeIzanamiBridge.init(context)
        val diag = NativeIzanamiBridge.getNativeLinkDiagnostics()
        assertTrue("Diagnostics should mention libizanami_core.so", diag.contains("libizanami_core.so"))
        assertEquals(9, NativeIzanamiBridge.getAbiVersion())
    }

    @Test
    fun nativeAbiHeaderAndCmakeStaySynchronized() {
        val root = findRepoRoot() ?: return
        val header = File(root, "native/include/izanami_c_abi.h").readText()
        val abiMatch = Regex("""#define\s+IZANAMI_ABI_VERSION\s+(\d+)""").find(header)
        assertTrue("IZANAMI_ABI_VERSION missing", abiMatch != null)
        assertEquals(
            "Kotlin and C ABI versions must match",
            abiMatch!!.groupValues[1].toInt(),
            NativeIzanamiBridge.getAbiVersion()
        )

        val protoCount = Regex("""^IZANAMI_API\s+.+\s+izanami_[a-zA-Z0-9_]+\s*\(""", RegexOption.MULTILINE)
            .findAll(header).count()
        assertTrue("Expected >=100 IZANAMI_API exports, found $protoCount", protoCount >= 100)

        val cmake = File(root, "CMakeLists.txt").readText()
        val cppFiles = File(root, "native/src").listFiles { f -> f.isFile && f.extension == "cpp" }.orEmpty()
        assertTrue("Expected native/src/*.cpp files", cppFiles.isNotEmpty())
        cppFiles.forEach { file ->
            assertTrue("CMakeLists.txt missing native/src/${file.name}", cmake.contains("native/src/${file.name}"))
        }
    }

    @Test
    fun nativeBrainUsesCurrentLlamaLoadModeApi() {
        val root = findRepoRoot() ?: return
        val brainLocal = File(root, "native/src/brain_local.cpp").readText()
        assertTrue("brain_local.cpp should use LLAMA_LOAD_MODE_MMAP", brainLocal.contains("LLAMA_LOAD_MODE_MMAP"))
        assertTrue("brain_local.cpp must not use removed use_mmap", !brainLocal.contains("mparams.use_mmap"))
    }

    @Test
    fun scratchpadPostCallsPassCStrings() {
        val root = findRepoRoot() ?: return
        val cppFiles = File(root, "native/src").listFiles { f -> f.isFile && f.extension == "cpp" }.orEmpty()
        val callPattern = Regex("""scratchpad_\.post\(([^;]+)\);""")
        cppFiles.forEach { file ->
            val src = file.readText()
            callPattern.findAll(src).forEach { m ->
                val call = m.groupValues[1]
                if (call.contains("std::string") || call.contains("std::to_string") || call.contains(" + ")) {
                    assertTrue(
                        "${file.name}: scratchpad_.post() must pass .c_str() -> $call",
                        call.contains(".c_str()")
                    )
                }
            }
        }
    }

    @Test
    fun archiveZipDisablesMinizZlibMacroCollisionsAndVaultChecksSodiumInit() {
        val root = findRepoRoot() ?: return
        val zipSrc = File(root, "native/src/archive_zip_engine.cpp").readText()
        val guardIdx = zipSrc.indexOf("#define MINIZ_NO_ZLIB_COMPATIBLE_NAMES")
        val incIdx = zipSrc.indexOf("#include <miniz.h>")
        assertTrue("MINIZ_NO_ZLIB_COMPATIBLE_NAMES must be defined before #include <miniz.h>", guardIdx in 0 until incIdx)

        val vaultSrc = File(root, "native/src/security_vault.cpp").readText()
        assertTrue(
            "sodium_init() return value must be checked to prevent -Wunused-result and init failures",
            Regex("""if\s*\(\s*sodium_init\(\)\s*<\s*0\s*\)""").containsMatchIn(vaultSrc)
        )
    }

    @Test
    fun cmakeSuppliesVulkanHppHeadersForAndroidGgmlVulkan() {
        val root = findRepoRoot() ?: return
        val cmake = File(root, "CMakeLists.txt").readText()
        val vkIdx = cmake.indexOf("KhronosGroup/Vulkan-Headers.git")
        val llamaAvailIdx = cmake.indexOf("FetchContent_MakeAvailable(llama_cpp)")
        assertTrue("Vulkan-Headers must be fetched before FetchContent_MakeAvailable(llama_cpp)", vkIdx in 0 until llamaAvailIdx)
        assertTrue("Vulkan_INCLUDE_DIR must be overridden with vulkan_headers_SOURCE_DIR", cmake.contains("Vulkan_INCLUDE_DIR \"\${vulkan_headers_SOURCE_DIR}/include\""))
        assertTrue("ggml-vulkan must include Vulkan-Headers SYSTEM BEFORE PRIVATE", cmake.contains("target_include_directories(ggml-vulkan SYSTEM BEFORE PRIVATE \"\${vulkan_headers_SOURCE_DIR}/include\")"))
    }

    @Test
    fun virtualDisplayServiceIsWiredAndUsesSpecialUseForegroundType() {
        val root = findRepoRoot() ?: return
        val copilot = File(root, "app/src/main/java/com/arrbisto/izanami/ui/tabs/GameCopilotTab.kt").readText()
        assertTrue("GameCopilotTab must wire VirtualDisplayRunnerService", copilot.contains("VirtualDisplayRunnerService.ACTION_START"))
        assertTrue("GameCopilotTab must wire ringPushGesture", copilot.contains("ringPushGesture"))
        assertTrue("GameCopilotTab must wire vectorDispatchStrokes", copilot.contains("vectorDispatchStrokes"))

        val svc = File(root, "app/src/main/java/com/arrbisto/izanami/service/VirtualDisplayRunnerService.kt").readText()
        assertTrue("VirtualDisplayRunnerService must specify FOREGROUND_SERVICE_TYPE_SPECIAL_USE on API 34+", svc.contains("FOREGROUND_SERVICE_TYPE_SPECIAL_USE"))
    }

    @Test
    fun minSdkSupportsVulkan11GetPhysicalDeviceFeatures2() {
        val root = findRepoRoot() ?: return
        val gradle = File(root, "app/build.gradle.kts").readText()
        val match = Regex("""minSdk\s*=\s*(\d+)""").find(gradle)
        assertTrue("app/build.gradle.kts must define minSdk", match != null)
        val minSdk = match!!.groupValues[1].toInt()
        assertTrue(
            "minSdk ($minSdk) must be >= 28 so NDK links API 28+ libvulkan.so exporting vkGetPhysicalDeviceFeatures2",
            minSdk >= 28
        )
    }
}
