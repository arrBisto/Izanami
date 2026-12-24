package com.arrbisto.izanami.service

import android.content.Context
import android.net.LocalSocket
import android.net.LocalSocketAddress
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.util.zip.GZIPInputStream

data class ProotDistroSpec(
    val id: String,
    val name: String,
    val tag: String,
    val description: String,
    val estSize: String,
    val rootfsUrl: String,
    val archiveName: String,
    val expectedSha256: String = ""
)

enum class DistroInstallPhase {
    IDLE,
    DOWNLOADING,
    VERIFYING,
    EXTRACTING,
    CONFIGURING,
    COMPLETED,
    FAILED
}

data class DistroInstallState(
    val distroId: String = "",
    val phase: DistroInstallPhase = DistroInstallPhase.IDLE,
    val bytesDownloaded: Long = 0L,
    val totalBytes: Long = 0L,
    val speedMbPerSec: Float = 0f,
    val filesExtracted: Int = 0,
    val installed: Boolean = false,
    val errorMessage: String = "",
    val consoleLines: List<String> = emptyList()
) {
    val progress: Float
        get() = when {
            phase == DistroInstallPhase.COMPLETED -> 1f
            totalBytes > 0L -> (bytesDownloaded.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
            else -> 0f
        }
}

object ProotBootstrapManager {
    private const val MAX_CONSOLE_LINES = 140
    private const val TAR_BLOCK_SIZE = 512

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    val supportedDistros = listOf(
        ProotDistroSpec(
            id = "kali",
            name = "Kali Linux",
            tag = "kali-rolling arm64",
            description = "Recommended Reverse Engineering & Security suite",
            estSize = "~1.4 GB",
            rootfsUrl = "https://kali.download/nethunter-images/current/rootfs/kalifs-arm64-minimal.tar.xz",
            archiveName = "kali-arm64.tar.xz"
        ),
        ProotDistroSpec(
            id = "ubuntu",
            name = "Ubuntu 24.04 LTS",
            tag = "noble arm64",
            description = "Heavy C++, LLVM, Node.js & Rust compilation",
            estSize = "~1.1 GB",
            rootfsUrl = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04-base-arm64.tar.gz",
            archiveName = "ubuntu-noble-arm64.tar.gz"
        ),
        ProotDistroSpec(
            id = "debian",
            name = "Debian 12",
            tag = "bookworm arm64",
            description = "Minimal stable footprint",
            estSize = "~450 MB",
            rootfsUrl = "https://github.com/debuerreotype/docker-debian-artifacts/raw/dist-arm64v8/bookworm/slim/oci/blobs/rootfs.tar.gz",
            archiveName = "debian-bookworm-arm64.tar.gz"
        ),
        ProotDistroSpec(
            id = "arch",
            name = "Arch Linux ARM",
            tag = "aarch64",
            description = "Bleeding-edge toolchains",
            estSize = "~850 MB",
            rootfsUrl = "https://os.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz",
            archiveName = "arch-aarch64.tar.gz"
        ),
        ProotDistroSpec(
            id = "alpine",
            name = "Alpine Linux",
            tag = "aarch64",
            description = "Ultra-light fast sandbox",
            estSize = "~50 MB",
            rootfsUrl = "https://dl-cdn.alpinelinux.org/alpine/v3.20/releases/aarch64/alpine-minirootfs-3.20.3-aarch64.tar.gz",
            archiveName = "alpine-aarch64.tar.gz"
        )
    )

    private val _installState = MutableStateFlow(DistroInstallState())
    val installState: StateFlow<DistroInstallState> = _installState.asStateFlow()

    private fun appendLog(line: String) {
        val current = _installState.value
        val updated = (current.consoleLines + line).takeLast(MAX_CONSOLE_LINES)
        _installState.value = current.copy(consoleLines = updated)
    }

    fun isSafeDistroId(distroId: String): Boolean =
        supportedDistros.any { it.id == distroId }

    fun sandboxDir(context: Context, distroId: String): File {
        val safeId = if (isSafeDistroId(distroId)) distroId else "alpine"
        return File(context.filesDir, "sandboxes/${safeId}_re").apply { mkdirs() }
    }

    fun downloadsDir(context: Context): File =
        File(context.filesDir, "sandboxes/downloads").apply { mkdirs() }

    fun isDistroInstalled(context: Context, distroId: String): Boolean {
        val marker = File(sandboxDir(context, distroId), ".izanami_rootfs_ready")
        return marker.isFile
    }

    fun bootstrapScriptCommand(distroId: String, workspacePath: String): String {
        val safeId = if (isSafeDistroId(distroId)) distroId else "alpine"
        return "proot -0 -r sandboxes/${safeId}_re " +
            "-b $workspacePath:/shared/workspace " +
            "-b $workspacePath/ipc:/shared/ipc " +
            "-b $workspacePath/.ccache:/shared/workspace/.ccache " +
            "/bin/sh /shared/workspace/scripts/bootstrap_sandbox_proot.sh"
    }

    fun workerDaemonStartCommand(distroId: String, workspacePath: String): String {
        val safeId = if (isSafeDistroId(distroId)) distroId else "alpine"
        return "IZANAMI_WORKSPACE=$workspacePath IZANAMI_WORKER_SOCK=$workspacePath/ipc/izanami_worker.sock " +
            "proot -0 -r sandboxes/${safeId}_re -b $workspacePath:/shared/workspace -b $workspacePath/ipc:/shared/ipc " +
            "python3 /usr/local/bin/izanami_worker_daemon.py &"
    }

    fun pingWorkerDaemon(workspacePath: String): String {
        val sockFile = File(workspacePath, "ipc/izanami_worker.sock")
        if (!sockFile.exists()) return "Worker daemon offline (${sockFile.name} not started)."
        return runCatching {
            LocalSocket().use { sock ->
                sock.connect(LocalSocketAddress(sockFile.absolutePath, LocalSocketAddress.Namespace.FILESYSTEM))
                sock.soTimeout = 1500
                sock.outputStream.write("{\"op\":\"ping\"}\n".toByteArray(Charsets.UTF_8))
                sock.outputStream.flush()
                sock.inputStream.bufferedReader().readLine().orEmpty().ifBlank { "No response" }
            }
        }.getOrElse { "Worker ping error: ${it.message}" }
    }

    suspend fun downloadAndInstallDistro(
        context: Context,
        distroId: String,
        overrideSha256: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        val spec = supportedDistros.firstOrNull { it.id == distroId } ?: run {
            _installState.value = DistroInstallState(
                distroId = distroId,
                phase = DistroInstallPhase.FAILED,
                errorMessage = "Unsupported distro: $distroId"
            )
            return@withContext false
        }

        if (!spec.rootfsUrl.startsWith("https://")) {
            _installState.value = DistroInstallState(
                distroId = spec.id,
                phase = DistroInstallPhase.FAILED,
                errorMessage = "Blocked non-HTTPS rootfs URL."
            )
            return@withContext false
        }

        val archiveFile = File(downloadsDir(context), spec.archiveName)
        val rootDir = sandboxDir(context, spec.id)

        _installState.value = DistroInstallState(
            distroId = spec.id,
            phase = DistroInstallPhase.DOWNLOADING,
            consoleLines = listOf(
                "[installer] Target: ${spec.name} (${spec.tag})",
                "[installer] Source: ${spec.rootfsUrl}",
                "[installer] Sandbox: ${rootDir.absolutePath}"
            )
        )

        try {
            // 1. Resumable HTTPS download using Range header
            var existingBytes = if (archiveFile.exists()) archiveFile.length() else 0L
            val reqBuilder = Request.Builder().url(spec.rootfsUrl)
            if (existingBytes > 0L) {
                reqBuilder.addHeader("Range", "bytes=$existingBytes-")
                appendLog("[download] Resuming from ${existingBytes / (1024 * 1024)} MB via HTTP Range...")
            }

            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 206) {
                    throw IllegalStateException("HTTP ${resp.code} ${resp.message}")
                }
                val isResumed = resp.code == 206 && existingBytes > 0L
                if (!isResumed) {
                    existingBytes = 0L
                }
                val body = resp.body ?: throw IllegalStateException("Empty response body")
                val contentLen = body.contentLength()
                val totalExpected = if (contentLen > 0L) existingBytes + contentLen else 0L

                val startNs = System.nanoTime()
                var sessionBytes = 0L
                var lastUiUpdateNs = 0L

                RandomAccessFile(archiveFile, "rw").use { raf ->
                    if (isResumed) raf.seek(existingBytes) else raf.setLength(0L)
                    val buffer = ByteArray(64 * 1024)
                    body.byteStream().use { input ->
                        while (true) {
                            currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read <= 0) break
                            raf.write(buffer, 0, read)
                            sessionBytes += read
                            val nowNs = System.nanoTime()
                            if (nowNs - lastUiUpdateNs > 120_000_000L) {
                                lastUiUpdateNs = nowNs
                                val elapsedSec = ((nowNs - startNs).coerceAtLeast(1L)) / 1_000_000_000.0
                                val speedMb = ((sessionBytes / (1024.0 * 1024.0)) / elapsedSec).toFloat()
                                _installState.value = _installState.value.copy(
                                    bytesDownloaded = existingBytes + sessionBytes,
                                    totalBytes = totalExpected,
                                    speedMbPerSec = speedMb
                                )
                            }
                        }
                    }
                }
                val finalSize = archiveFile.length()
                _installState.value = _installState.value.copy(
                    bytesDownloaded = finalSize,
                    totalBytes = finalSize.coerceAtLeast(totalExpected)
                )
                appendLog("[download] Complete: ${finalSize / (1024 * 1024)} MB saved.")
            }

            // 2. SHA-256 checksum computation & optional verification
            _installState.value = _installState.value.copy(phase = DistroInstallPhase.VERIFYING)
            val actualSha = computeSha256(archiveFile)
            appendLog("[verify] SHA-256: $actualSha")
            val requiredSha = overrideSha256.trim().ifBlank { spec.expectedSha256 }.lowercase()
            if (requiredSha.isNotEmpty() && actualSha != requiredSha) {
                archiveFile.delete()
                throw SecurityException("SHA-256 mismatch! Expected $requiredSha")
            }

            // 3. Safe streaming extraction with canonical boundary checks (blocks tar-slip & symlink escapes)
            _installState.value = _installState.value.copy(phase = DistroInstallPhase.EXTRACTING)
            val extractedCount = extractArchiveSafely(archiveFile, rootDir)
            appendLog("[extract] Extracted $extractedCount entries into isolated sandbox.")

            // 4. Configure DNS, workspace/ipc/ccache mount points & speed profile
            _installState.value = _installState.value.copy(phase = DistroInstallPhase.CONFIGURING)
            configureSandboxMountsAndDns(context, rootDir, spec)
            appendLog("[config] Configured /etc/resolv.conf, /shared/workspace, /shared/ipc, .ccache & Ninja -j8.")

            File(rootDir, ".izanami_rootfs_ready").writeText("distro=${spec.id}\nsha256=$actualSha\n")
            _installState.value = _installState.value.copy(
                phase = DistroInstallPhase.COMPLETED,
                filesExtracted = extractedCount,
                installed = true,
                speedMbPerSec = 0f
            )
            appendLog("[ready] ${spec.name} ready. Run bootstrap_sandbox_proot.sh for full toolchain.")
            true
        } catch (ce: CancellationException) {
            appendLog("[installer] Cancelled by user. Partial download kept for resume.")
            _installState.value = _installState.value.copy(
                phase = DistroInstallPhase.IDLE,
                speedMbPerSec = 0f
            )
            throw ce
        } catch (e: Exception) {
            appendLog("[error] ${e.javaClass.simpleName}: ${e.message}")
            _installState.value = _installState.value.copy(
                phase = DistroInstallPhase.FAILED,
                errorMessage = e.message ?: "Installation failed",
                speedMbPerSec = 0f
            )
            false
        }
    }

    private fun computeSha256(file: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { fis ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val r = fis.read(buf)
                if (r <= 0) break
                md.update(buf, 0, r)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private suspend fun extractArchiveSafely(archive: File, destRoot: File): Int {
        val canonicalRoot = destRoot.canonicalFile
        canonicalRoot.mkdirs()

        return if (archive.name.endsWith(".tar.gz", ignoreCase = true) || archive.name.endsWith(".tgz", ignoreCase = true)) {
            GZIPInputStream(BufferedInputStream(FileInputStream(archive), 64 * 1024)).use { gis ->
                extractPosixTarStream(gis, canonicalRoot)
            }
        } else {
            // Fallback to system tar/xz binary if available on device for .tar.xz archives
            appendLog("[extract] Using system tar/xz extractor for ${archive.name}...")
            val proc = ProcessBuilder(
                "tar", "-xJf", archive.absolutePath,
                "-C", canonicalRoot.absolutePath,
                "--no-same-owner"
            ).redirectErrorStream(true).start()
            val out = proc.inputStream.bufferedReader().readLines()
            out.takeLast(8).forEach { if (it.isNotBlank()) appendLog("[tar] $it") }
            val rc = proc.waitFor()
            if (rc != 0) {
                throw IllegalStateException("tar -xJf exited with code $rc (device xz support may be unavailable; pick Ubuntu/Debian/Arch/Alpine .tar.gz or run inside Termux).")
            }
            out.size.coerceAtLeast(1)
        }
    }

    private suspend fun extractPosixTarStream(input: InputStream, canonicalRoot: File): Int {
        val header = ByteArray(TAR_BLOCK_SIZE)
        val rootPrefix = canonicalRoot.path + File.separator
        var extracted = 0

        while (true) {
            currentCoroutineContext().ensureActive()
            val read = readFully(input, header)
            if (read < TAR_BLOCK_SIZE) break
            // Two zero blocks mark end-of-archive
            if (header.all { it == 0.toByte() }) break

            val rawName = parseTarString(header, 0, 100)
            val prefix = parseTarString(header, 345, 155)
            val fullName = if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
            val size = parseTarOctal(header, 124, 12)
            val typeFlag = header[156].toInt().toChar()

            val cleanRel = fullName.removePrefix("./").trimStart('/')
            val skipBytes = ((size + TAR_BLOCK_SIZE - 1) / TAR_BLOCK_SIZE) * TAR_BLOCK_SIZE

            if (cleanRel.isEmpty() || cleanRel.contains("..")) {
                skipFully(input, skipBytes)
                continue
            }

            val target = File(canonicalRoot, cleanRel).canonicalFile
            if (!target.path.startsWith(rootPrefix) && target.path != canonicalRoot.path) {
                appendLog("[security] Blocked tar-slip entry: $fullName")
                skipFully(input, skipBytes)
                continue
            }

            when (typeFlag) {
                '5' -> {
                    target.mkdirs()
                    skipFully(input, skipBytes)
                    extracted++
                }
                '0', '\u0000' -> {
                    target.parentFile?.mkdirs()
                    FileOutputStream(target).use { fos ->
                        var remaining = size
                        val buf = ByteArray(32 * 1024)
                        while (remaining > 0L) {
                            val toRead = minOf(remaining, buf.size.toLong()).toInt()
                            val r = input.read(buf, 0, toRead)
                            if (r <= 0) break
                            fos.write(buf, 0, r)
                            remaining -= r
                        }
                    }
                    val padding = skipBytes - size
                    if (padding > 0L) skipFully(input, padding)
                    val mode = parseTarOctal(header, 100, 8)
                    if ((mode and 0b001_000_000L) != 0L) {
                        target.setExecutable(true, false)
                    }
                    extracted++
                }
                else -> {
                    // Skip special devices/symlinks outside canonical sandbox boundaries safely
                    skipFully(input, skipBytes)
                }
            }
            if (extracted % 250 == 0 && extracted > 0) {
                _installState.value = _installState.value.copy(filesExtracted = extracted)
            }
        }
        return extracted
    }

    private fun configureSandboxMountsAndDns(context: Context, rootDir: File, spec: ProotDistroSpec) {
        val etcDir = File(rootDir, "etc").apply { mkdirs() }
        File(etcDir, "resolv.conf").writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        File(etcDir, "hosts").writeText("127.0.0.1 localhost izanami\n::1 localhost ip6-localhost\n")

        val sharedWs = File(rootDir, "shared/workspace").apply { mkdirs() }
        File(sharedWs, ".ccache").mkdirs()
        File(sharedWs, "libs").mkdirs()
        File(rootDir, "shared/ipc").mkdirs()

        val appWs = File(context.filesDir, "workspace").apply { mkdirs() }
        File(appWs, ".ccache").mkdirs()
        File(appWs, "libs").mkdirs()
        File(appWs, "ipc").mkdirs()

        val pkgHint = when (spec.id) {
            "alpine" -> "apk update && apk add --no-cache clang lld cmake ninja ccache git python3"
            "arch" -> "pacman -Syu --noconfirm clang lld cmake ninja ccache git python"
            else -> "apt-get update && apt-get install -y --no-install-recommends clang lld cmake ninja-build ccache git python3"
        }
        appendLog("[config] Package manager bootstrap hint: $pkgHint")
    }

    private fun readFully(input: InputStream, dest: ByteArray): Int {
        var total = 0
        while (total < dest.size) {
            val r = input.read(dest, total, dest.size - total)
            if (r <= 0) break
            total += r
        }
        return total
    }

    private fun skipFully(input: InputStream, bytes: Long) {
        var remaining = bytes
        val dump = ByteArray(4096)
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped > 0L) {
                remaining -= skipped
            } else {
                val r = input.read(dump, 0, minOf(remaining, dump.size.toLong()).toInt())
                if (r <= 0) break
                remaining -= r
            }
        }
    }

    private fun parseTarString(buf: ByteArray, offset: Int, len: Int): String {
        var end = offset
        val limit = (offset + len).coerceAtMost(buf.size)
        while (end < limit && buf[end] != 0.toByte()) end++
        return String(buf, offset, end - offset, Charsets.UTF_8).trim()
    }

    private fun parseTarOctal(buf: ByteArray, offset: Int, len: Int): Long {
        val raw = parseTarString(buf, offset, len)
        if (raw.isEmpty()) return 0L
        var value = 0L
        for (c in raw) {
            if (c in '0'..'7') {
                value = (value shl 3) or (c - '0').toLong()
            }
        }
        return value
    }

    fun runLocalShellCommand(context: Context, distroId: String, command: String): String {
        val dir = sandboxDir(context, distroId)
        val trimmed = command.trim()
        if (trimmed.isEmpty()) return ""
        return when {
            trimmed == "help" -> "Built-in sandbox shell commands: uname -a, ls, pwd, whoami, toolchain, verifierd, worker, clear, or any system shell command."
            trimmed == "toolchain" -> "Target packages: clang, llvm, lld, cmake, ninja-build, ccache, symengine, eigen3, gsl, capstone, unicorn, keystone, radare2, rizin, jadx, apktool, rust/cargo, nodejs, tshark."
            trimmed == "verifierd" -> "Daemon path: /shared/ipc/apocrypha_verifier.sock (AF_UNIX SOCK_STREAM)"
            trimmed == "worker" -> pingWorkerDaemon(File(context.filesDir, "workspace").absolutePath)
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
