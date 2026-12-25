package com.arrbisto.izanami.service

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.File
import java.io.OutputStream

/**
 * Interactive shell / proot PTY bridge with live stdout+stderr streaming
 * and raw ANSI escape / control-byte injection into process stdin.
 */
class ProotShellSession(
    private val scope: CoroutineScope,
    private val onClearRequested: () -> Unit,
    private val onOutputChunk: (String) -> Unit
) {
    private val writeLock = Any()
    private var process: Process? = null
    private var stdin: OutputStream? = null
    private var readerJob: Job? = null

    private val _isProotActive = MutableStateFlow(false)
    val isProotActive: StateFlow<Boolean> = _isProotActive.asStateFlow()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _sessionLabel = MutableStateFlow("SHELL")
    val sessionLabel: StateFlow<String> = _sessionLabel.asStateFlow()

    fun start(context: Context, distroId: String) {
        stop()

        val safeDistro = if (ProotBootstrapManager.isSafeDistroId(distroId)) distroId else "alpine"
        val sandboxRoot = ProotBootstrapManager.sandboxDir(context, safeDistro)
        val workspaceDir = File(context.filesDir, "workspace").apply { mkdirs() }
        val ipcDir = File(workspaceDir, "ipc").apply { mkdirs() }
        val ccacheDir = File(workspaceDir, ".ccache").apply { mkdirs() }
        val isInstalled = ProotBootstrapManager.isDistroInstalled(context, safeDistro)
        val prootBin = ProotBootstrapManager.resolveProotBinary(context)

        val useProot = isInstalled && prootBin != null
        _isProotActive.value = useProot
        _sessionLabel.value = when {
            useProot -> "PROOT"
            isInstalled -> "ROOTFS-SH"
            else -> "SH"
        }

        val commandArgs = if (useProot && prootBin != null) {
            listOf(
                prootBin,
                "-0",
                "-r", sandboxRoot.absolutePath,
                "-b", "/dev",
                "-b", "/proc",
                "-b", "/sys",
                "-b", "${workspaceDir.absolutePath}:/shared/workspace",
                "-b", "${ipcDir.absolutePath}:/shared/ipc",
                "-b", "${ccacheDir.absolutePath}:/shared/workspace/.ccache",
                "-w", "/shared/workspace",
                "/bin/sh", "-i"
            )
        } else {
            listOf("/system/bin/sh", "-i")
        }

        runCatching {
            val pb = ProcessBuilder(commandArgs)
                .directory(if (sandboxRoot.isDirectory) sandboxRoot else workspaceDir)
                .redirectErrorStream(true)
            pb.environment()["TERM"] = "xterm-256color"
            pb.environment()["HOME"] = if (useProot) "/root" else sandboxRoot.absolutePath
            pb.environment()["IZANAMI_WORKSPACE"] = workspaceDir.absolutePath
            pb.environment()["IZANAMI_DISTRO"] = safeDistro
            pb.environment()["CCACHE_DIR"] = ccacheDir.absolutePath

            val proc = pb.start()
            synchronized(writeLock) {
                process = proc
                stdin = proc.outputStream
            }
            _isRunning.value = true

            if (useProot) {
                onOutputChunk("[proot] Attached live interactive shell in ${safeDistro}_re (/shared/workspace)")
            } else if (isInstalled) {
                onOutputChunk("[sandbox] Rootfs ${safeDistro}_re ready; proot binary not bundled — running sandboxed /system/bin/sh.")
            } else {
                onOutputChunk("[sandbox] ${safeDistro}_re rootfs not installed yet — running local /system/bin/sh.")
            }

            readerJob = scope.launch(Dispatchers.IO) {
                val carry = StringBuilder()
                val buf = ByteArray(4096)
                try {
                    BufferedInputStream(proc.inputStream, 8192).use { stream ->
                        while (true) {
                            val read = stream.read(buf)
                            if (read <= 0) break
                            val rawChunk = String(buf, 0, read, Charsets.UTF_8)
                            if (rawChunk.contains('\u000c') || rawChunk.contains("\u001b[2J")) {
                                onClearRequested()
                            }
                            val clean = sanitizeTerminalOutput(rawChunk)
                            if (clean.isEmpty()) continue
                            carry.append(clean)
                            var nl = carry.indexOf("\n")
                            while (nl >= 0) {
                                val line = carry.substring(0, nl).trimEnd('\r')
                                carry.delete(0, nl + 1)
                                if (line.isNotEmpty()) {
                                    onOutputChunk(line)
                                }
                                nl = carry.indexOf("\n")
                            }
                            if (carry.length > 512) {
                                onOutputChunk(carry.toString())
                                carry.setLength(0)
                            }
                        }
                    }
                } catch (_: Exception) {
                    // Process stream closed during teardown or restart.
                } finally {
                    if (carry.isNotEmpty()) {
                        val rem = carry.toString().trimEnd('\r', '\n')
                        if (rem.isNotEmpty()) onOutputChunk(rem)
                    }
                    _isRunning.value = false
                }
            }
        }.onFailure { err ->
            _isRunning.value = false
            onOutputChunk("[error] Failed to launch shell: ${err.message}")
        }
    }

    /**
     * Writes exact raw UTF-8/ASCII bytes (including ANSI escape sequences like \u001b[A
     * and control bytes like \u0003, \u0004, \u001a, \u000c, \t) straight to PTY stdin.
     */
    fun sendRaw(sequence: String) {
        if (sequence.isEmpty()) return
        if (sequence == "\u000c") {
            onClearRequested()
        }
        scope.launch(Dispatchers.IO) {
            val wrote = synchronized(writeLock) {
                val out = stdin ?: return@synchronized false
                runCatching {
                    out.write(sequence.toByteArray(Charsets.UTF_8))
                    out.flush()
                    true
                }.getOrDefault(false)
            }
            if (!wrote && sequence == "\u0003") {
                onOutputChunk("^C")
            }
        }
    }

    fun sendLine(command: String) {
        val clean = command.trimEnd('\r', '\n')
        if (clean == "clear") {
            onClearRequested()
            sendRaw("\u000c")
            return
        }
        sendRaw("$clean\n")
    }

    fun stop() {
        readerJob?.cancel()
        readerJob = null
        synchronized(writeLock) {
            runCatching { stdin?.close() }
            stdin = null
            runCatching { process?.destroy() }
            process = null
        }
        _isRunning.value = false
    }

    private fun sanitizeTerminalOutput(raw: String): String {
        val stripped = ANSI_CSI_REGEX.replace(raw, "")
        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
            when (ch) {
                '\u000c', '\u0007' -> Unit
                '\t', '\n', '\r' -> sb.append(ch)
                else -> if (ch.code >= 0x20 || ch == '\u001b') {
                    if (ch != '\u001b') sb.append(ch)
                }
            }
        }
        return sb.toString()
    }

    companion object {
        private val ANSI_CSI_REGEX = Regex("""\u001b\[[0-9;?]*[ -/]*[@-~]""")
    }
}
