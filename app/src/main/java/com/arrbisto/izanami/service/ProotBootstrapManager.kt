package com.arrbisto.izanami.service

import android.content.Context
import java.io.File

data class ProotDistroSpec(
    val id: String,
    val name: String,
    val tag: String,
    val description: String,
    val estSize: String
)

object ProotBootstrapManager {
    val supportedDistros = listOf(
        ProotDistroSpec("kali", "Kali Linux", "kali-rolling arm64", "Recommended Reverse Engineering & Security suite", "~1.4 GB"),
        ProotDistroSpec("ubuntu", "Ubuntu 24.04 LTS", "noble arm64", "Heavy C++, LLVM, Node.js & Rust compilation", "~1.1 GB"),
        ProotDistroSpec("debian", "Debian 12", "bookworm arm64", "Minimal stable footprint", "~450 MB"),
        ProotDistroSpec("arch", "Arch Linux ARM", "aarch64", "Bleeding-edge toolchains", "~850 MB"),
        ProotDistroSpec("alpine", "Alpine Linux", "aarch64", "Ultra-light fast sandbox", "~50 MB")
    )

    fun sandboxDir(context: Context, distroId: String): File =
        File(context.filesDir, "sandboxes/${distroId}_re").apply { mkdirs() }

    fun bootstrapScriptCommand(distroId: String, workspacePath: String): String =
        "proot -0 -r sandboxes/${distroId}_re -b $workspacePath:/shared/workspace -b $workspacePath/ipc:/shared/ipc /bin/sh /shared/workspace/scripts/bootstrap_sandbox_proot.sh"

    fun runLocalShellCommand(context: Context, distroId: String, command: String): String {
        val dir = sandboxDir(context, distroId)
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed == "help" -> "Built-in sandbox shell commands: uname -a, ls, pwd, whoami, toolchain, verifierd, clear, or any system shell command."
            trimmed == "toolchain" -> "Target packages: clang, llvm, cmake, ninja-build, symengine, eigen3, gsl, capstone, unicorn, keystone, radare2, rizin, jadx, apktool, rust/cargo, nodejs, tshark."
            trimmed == "verifierd" -> "Daemon path: /shared/ipc/apocrypha_verifier.sock (AF_UNIX SOCK_STREAM)"
            else -> runCatching {
                val proc = ProcessBuilder("/system/bin/sh", "-c", trimmed)
                    .directory(dir)
                    .redirectErrorStream(true)
                    .start()
                val out = proc.inputStream.bufferedReader().readText()
                proc.waitFor()
                out.ifBlank { "(exit ${proc.exitValue()})" }
            }.getOrElse { "Sandbox shell error: ${it.message}" }
        }
    }
}
