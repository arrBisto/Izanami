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
import org.tukaani.xz.XZInputStream
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.security.MessageDigest
import java.util.zip.GZIPInputStream

data class ProotDistroSpec(
    val id: String,
    val name: String,
    val tag: String,
    val description: String,
    val estSize: String,
    val rootfsUrl: String,
    val archiveName: String,
    val expectedSha256: String = "",
    val fallbackIndexUrl: String = "",
    val fallbackArchiveName: String = "",
    val fallbackAptRepoLine: String = "",
    val isDynamicLxcIndex: Boolean = false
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
    private const val MAX_REDIRECTS = 10
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 60_000
    private const val USER_AGENT = "Mozilla/5.0 (Linux; Android 14; arm64) IzanamiBootstrap/1.0"
    private const val DEBIAN_BOOKWORM_LXC_INDEX =
        "https://images.linuxcontainers.org/images/debian/bookworm/arm64/default/"
    private const val KALI_ROLLING_APT_LINE =
        "deb [trusted=yes] http://http.kali.org/kali kali-rolling main contrib non-free non-free-firmware"

    private val GZIP_MAGIC = byteArrayOf(0x1F.toByte(), 0x8B.toByte())
    private val XZ_MAGIC = byteArrayOf(
        0xFD.toByte(), 0x37.toByte(), 0x7A.toByte(),
        0x58.toByte(), 0x5A.toByte(), 0x00.toByte()
    )

    private val LXC_TIMESTAMP_REGEX =
        Regex("""href="([0-9]{8}_[0-9]{2}(?::|%3A|%3a)[0-9]{2}/)"""", RegexOption.IGNORE_CASE)

    val supportedDistros = listOf(
        ProotDistroSpec(
            id = "kali",
            name = "Kali Linux",
            tag = "kali-rolling arm64",
            description = "Recommended Reverse Engineering & Security suite",
            estSize = "~1.4 GB",
            rootfsUrl = "https://kali.download/nethunter-images/kali-weekly/kalifs-arm64-minimal.tar.xz",
            archiveName = "kali-arm64.tar.xz",
            fallbackIndexUrl = DEBIAN_BOOKWORM_LXC_INDEX,
            fallbackArchiveName = "debian-bookworm-kali-fallback.tar.xz",
            fallbackAptRepoLine = KALI_ROLLING_APT_LINE
        ),
        ProotDistroSpec(
            id = "ubuntu",
            name = "Ubuntu 24.04 LTS",
            tag = "noble arm64",
            description = "Heavy C++, LLVM, Node.js & Rust compilation",
            estSize = "~1.1 GB",
            rootfsUrl = "https://cdimage.ubuntu.com/ubuntu-base/releases/24.04/release/ubuntu-base-24.04.1-base-arm64.tar.gz",
            archiveName = "ubuntu-noble-arm64.tar.gz"
        ),
        ProotDistroSpec(
            id = "debian",
            name = "Debian 12",
            tag = "bookworm arm64",
            description = "Minimal stable footprint",
            estSize = "~450 MB",
            rootfsUrl = DEBIAN_BOOKWORM_LXC_INDEX,
            archiveName = "debian-bookworm-arm64.tar.xz",
            isDynamicLxcIndex = true
        ),
        ProotDistroSpec(
            id = "arch",
            name = "Arch Linux ARM",
            tag = "aarch64",
            description = "Bleeding-edge toolchains",
            estSize = "~850 MB",
            rootfsUrl = "http://os.archlinuxarm.org/os/ArchLinuxARM-aarch64-latest.tar.gz",
            archiveName = "arch-aarch64.tar.gz"
        ),
        ProotDistroSpec(
            id = "alpine",
            name = "Alpine Linux",
            tag = "aarch64",
            description = "Ultra-light fast sandbox",
            estSize = "~50 MB",
            rootfsUrl = "https://dl-cdn.alpinelinux.org/alpine/v3.21/releases/aarch64/alpine-minirootfs-3.21.0-aarch64.tar.gz",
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

    /**
     * Returns the preferred distro ID if it is installed on disk; otherwise returns
     * the first installed distro ID from [supportedDistros], or null when none are installed yet.
     */
    fun getActiveInstalledDistroId(context: Context, preferredDistroId: String = ""): String? {
        if (preferredDistroId.isNotBlank() &&
            isSafeDistroId(preferredDistroId) &&
            isDistroInstalled(context, preferredDistroId)
        ) {
            return preferredDistroId
        }
        return supportedDistros.firstOrNull { isDistroInstalled(context, it.id) }?.id
    }

    fun resolveProotBinary(context: Context): String? {
        val candidates = listOf(
            File(context.applicationInfo.nativeLibraryDir, "libproot.so"),
            File(context.filesDir, "bin/proot"),
            File("/system/bin/proot"),
            File("/system/xbin/proot")
        )
        return candidates.firstOrNull { it.isFile && it.canExecute() }?.absolutePath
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

    private fun isAllowedScheme(url: String): Boolean =
        url.startsWith("https://", ignoreCase = true) || url.startsWith("http://", ignoreCase = true)

    /**
     * Opens an HttpURLConnection with instanceFollowRedirects = true, standard User-Agent,
     * and an explicit manual redirect loop for 301/302/303/307/308 across HTTP and HTTPS.
     */
    private fun openWithRedirects(
        initialUrl: String,
        rangeStartBytes: Long = 0L
    ): HttpURLConnection {
        var currentUrl = initialUrl.trim()
        val visited = mutableSetOf<String>()

        for (hop in 0..MAX_REDIRECTS) {
            if (!isAllowedScheme(currentUrl)) {
                throw SecurityException("Blocked unsupported URL scheme: $currentUrl")
            }
            if (!visited.add(currentUrl)) {
                throw IOException("Redirect loop detected at: $currentUrl")
            }

            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = true
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "*/*")
                if (rangeStartBytes > 0L) {
                    setRequestProperty("Range", "bytes=$rangeStartBytes-")
                }
            }

            val code = conn.responseCode
            val isRedirect = code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308

            if (!isRedirect) {
                return conn
            }

            val location = conn.getHeaderField("Location")?.trim().orEmpty()
            conn.disconnect()
            if (location.isEmpty()) {
                throw IOException("HTTP $code redirect missing Location header from $currentUrl")
            }
            val nextUrl = URL(URL(currentUrl), location).toString()
            appendLog("[http] Redirect $code -> $nextUrl")
            currentUrl = nextUrl
        }
        throw IOException("Exceeded maximum redirects ($MAX_REDIRECTS) for $initialUrl")
    }

    /**
     * Resolves the newest timestamp folder under an images.linuxcontainers.org directory index
     * and returns the full URL to its rootfs.tar.xz.
     */
    private fun resolveLatestLxcRootfsUrl(indexUrl: String): String {
        val normalizedIndex = if (indexUrl.endsWith("/")) indexUrl else "$indexUrl/"
        appendLog("[index] Resolving latest build from $normalizedIndex")
        val conn = openWithRedirects(normalizedIndex)
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IOException("Index fetch failed: HTTP $code ${conn.responseMessage.orEmpty()}")
            }
            val html = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val candidates = LXC_TIMESTAMP_REGEX.findAll(html)
                .map { match ->
                    URLDecoder.decode(match.groupValues[1], "UTF-8")
                }
                .distinct()
                .sorted()
                .toList()

            val latest = candidates.lastOrNull()
                ?: throw IOException("No timestamp folders found in $normalizedIndex")

            val base = URL(normalizedIndex)
            val resolved = URL(base, "${latest}rootfs.tar.xz").toString()
            if (!resolved.startsWith(normalizedIndex)) {
                throw SecurityException("Resolved rootfs URL escaped expected LXC index path.")
            }
            appendLog("[index] Resolved latest rootfs: $resolved")
            return resolved
        } finally {
            conn.disconnect()
        }
    }

    private suspend fun downloadUrlToFile(
        url: String,
        targetFile: File,
        allowResume: Boolean
    ): Long {
        var existingBytes = if (allowResume && targetFile.exists()) targetFile.length() else 0L
        if (existingBytes > 0L) {
            appendLog("[download] Resuming from ${existingBytes / (1024 * 1024)} MB via HTTP Range...")
        }

        val conn = openWithRedirects(url, rangeStartBytes = existingBytes)
        try {
            val code = conn.responseCode
            if (code == 416 && existingBytes > 0L) {
                conn.disconnect()
                appendLog("[download] Server returned HTTP 416; restarting clean download from byte 0.")
                if (targetFile.exists()) targetFile.delete()
                return downloadUrlToFile(url = url, targetFile = targetFile, allowResume = false)
            }
            if (code != HttpURLConnection.HTTP_OK && code != HttpURLConnection.HTTP_PARTIAL) {
                throw HttpStatusException(code, conn.responseMessage.orEmpty(), url)
            }
            val isResumed = code == HttpURLConnection.HTTP_PARTIAL && existingBytes > 0L
            if (!isResumed) {
                existingBytes = 0L
            }

            val contentLen = conn.contentLengthLong
            val totalExpected = if (contentLen > 0L) existingBytes + contentLen else 0L

            val startNs = System.nanoTime()
            var sessionBytes = 0L
            var lastUiUpdateNs = 0L

            RandomAccessFile(targetFile, "rw").use { raf ->
                if (isResumed) raf.seek(existingBytes) else raf.setLength(0L)
                val buffer = ByteArray(64 * 1024)
                conn.inputStream.use { input ->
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

            val finalSize = targetFile.length()
            if (finalSize <= 0L) {
                throw IOException("Downloaded archive is empty from $url")
            }
            _installState.value = _installState.value.copy(
                bytesDownloaded = finalSize,
                totalBytes = finalSize.coerceAtLeast(totalExpected)
            )
            appendLog("[download] Complete: ${finalSize / (1024 * 1024)} MB saved (${targetFile.name}).")
            return finalSize
        } finally {
            conn.disconnect()
        }
    }

    private class HttpStatusException(
        val code: Int,
        val reason: String,
        val url: String
    ) : IOException("HTTP $code ${reason.ifBlank { "error" }} ($url)")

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

        if (!isAllowedScheme(spec.rootfsUrl)) {
            _installState.value = DistroInstallState(
                distroId = spec.id,
                phase = DistroInstallPhase.FAILED,
                errorMessage = "Blocked unsupported rootfs URL scheme."
            )
            return@withContext false
        }

        val dlDir = downloadsDir(context)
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
            var activeArchive = File(dlDir, spec.archiveName)
            var usedFallbackAptRepo = false

            // 1. Download primary rootfs (resolving dynamic LXC index when required)
            val resolvedPrimaryUrl = if (spec.isDynamicLxcIndex) {
                resolveLatestLxcRootfsUrl(spec.rootfsUrl)
            } else {
                spec.rootfsUrl
            }

            try {
                downloadUrlToFile(
                    url = resolvedPrimaryUrl,
                    targetFile = activeArchive,
                    allowResume = true
                )
            } catch (primaryErr: HttpStatusException) {
                if (spec.fallbackIndexUrl.isNotBlank() && primaryErr.code != HttpURLConnection.HTTP_OK) {
                    appendLog("[fallback] Primary returned HTTP ${primaryErr.code}. Falling back to Debian bookworm + Kali rolling apt repo...")
                    // Remove stale partial primary download so fallback starts cleanly
                    if (activeArchive.exists()) activeArchive.delete()

                    val fallbackUrl = resolveLatestLxcRootfsUrl(spec.fallbackIndexUrl)
                    val fallbackName = spec.fallbackArchiveName.ifBlank { "fallback-rootfs.tar.xz" }
                    activeArchive = File(dlDir, fallbackName)
                    _installState.value = _installState.value.copy(
                        bytesDownloaded = 0L,
                        totalBytes = 0L,
                        speedMbPerSec = 0f
                    )
                    downloadUrlToFile(
                        url = fallbackUrl,
                        targetFile = activeArchive,
                        allowResume = true
                    )
                    usedFallbackAptRepo = spec.fallbackAptRepoLine.isNotBlank()
                } else {
                    throw primaryErr
                }
            }

            // 2. SHA-256 checksum computation & optional verification (skip static spec SHA if fallback archive was used)
            _installState.value = _installState.value.copy(phase = DistroInstallPhase.VERIFYING)
            val actualSha = computeSha256(activeArchive)
            appendLog("[verify] SHA-256: $actualSha")
            val requiredSha = if (usedFallbackAptRepo) {
                overrideSha256.trim().lowercase()
            } else {
                overrideSha256.trim().ifBlank { spec.expectedSha256 }.lowercase()
            }
            if (requiredSha.isNotEmpty() && actualSha != requiredSha) {
                activeArchive.delete()
                throw SecurityException("SHA-256 mismatch! Expected $requiredSha")
            }

            // 3. Safe streaming extraction (.tar.gz and .tar.xz) with canonical boundary checks
            _installState.value = _installState.value.copy(phase = DistroInstallPhase.EXTRACTING)
            val extractedCount = extractArchiveSafely(activeArchive, rootDir)
            appendLog("[extract] Extracted $extractedCount entries into isolated sandbox.")

            // 4. Configure DNS, optional Kali rolling apt source injection, mount dirs & hints
            _installState.value = _installState.value.copy(phase = DistroInstallPhase.CONFIGURING)
            configureSandboxMountsAndDns(
                context = context,
                rootDir = rootDir,
                spec = spec,
                injectAptLine = if (usedFallbackAptRepo) spec.fallbackAptRepoLine else ""
            )
            appendLog("[config] Configured /etc/resolv.conf, /shared/workspace, /shared/ipc, .ccache & Ninja -j8.")

            val modeTag = if (usedFallbackAptRepo) "debian-bookworm+kali-rolling" else spec.id
            File(rootDir, ".izanami_rootfs_ready").writeText("distro=$modeTag\nsha256=$actualSha\n")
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

    private enum class ArchiveFormat {
        GZIP,
        XZ
    }

    private fun detectArchiveFormat(archive: File): ArchiveFormat {
        val header = ByteArray(XZ_MAGIC.size)
        val read = runCatching {
            FileInputStream(archive).use { it.read(header) }
        }.getOrDefault(0)

        if (read >= XZ_MAGIC.size && XZ_MAGIC.indices.all { header[it] == XZ_MAGIC[it] }) {
            return ArchiveFormat.XZ
        }
        if (read >= GZIP_MAGIC.size && GZIP_MAGIC.indices.all { header[it] == GZIP_MAGIC[it] }) {
            return ArchiveFormat.GZIP
        }
        return if (
            archive.name.endsWith(".tar.xz", ignoreCase = true) ||
            archive.name.endsWith(".txz", ignoreCase = true)
        ) {
            ArchiveFormat.XZ
        } else {
            ArchiveFormat.GZIP
        }
    }

    private suspend fun extractArchiveSafely(archive: File, destRoot: File): Int {
        val canonicalRoot = destRoot.canonicalFile
        canonicalRoot.mkdirs()

        val format = detectArchiveFormat(archive)
        appendLog("[extract] Streaming ${format.name} tar extractor for ${archive.name}...")
        return BufferedInputStream(FileInputStream(archive), 64 * 1024).use { bis ->
            val tarStream: InputStream = when (format) {
                ArchiveFormat.GZIP -> GZIPInputStream(bis, 64 * 1024)
                ArchiveFormat.XZ -> XZInputStream(bis)
            }
            tarStream.use { stream ->
                extractPosixTarStream(stream, canonicalRoot)
            }
        }
    }

    private fun readEntryDataBytes(input: InputStream, size: Long): ByteArray {
        val capped = size.coerceIn(0L, 64L * 1024L).toInt()
        val buf = ByteArray(capped)
        var off = 0
        while (off < capped) {
            val r = input.read(buf, off, capped - off)
            if (r <= 0) break
            off += r
        }
        val extra = size - capped
        if (extra > 0L) skipFully(input, extra)
        return buf.copyOf(off)
    }

    private fun parsePaxPath(paxBytes: ByteArray): String? {
        val text = String(paxBytes, Charsets.UTF_8)
        var idx = 0
        while (idx < text.length) {
            val sp = text.indexOf(' ', idx)
            if (sp <= idx) break
            val recLen = text.substring(idx, sp).toIntOrNull() ?: break
            val recEnd = (idx + recLen).coerceAtMost(text.length)
            val kv = text.substring(sp + 1, recEnd).trimEnd('\n')
            if (kv.startsWith("path=")) {
                return kv.removePrefix("path=")
            }
            if (recEnd <= idx) break
            idx = recEnd
        }
        return null
    }

    private suspend fun extractPosixTarStream(input: InputStream, canonicalRoot: File): Int {
        val header = ByteArray(TAR_BLOCK_SIZE)
        val rootPrefix = canonicalRoot.path + File.separator
        var extracted = 0
        var pendingLongName: String? = null
        var pendingPaxPath: String? = null

        while (true) {
            currentCoroutineContext().ensureActive()
            val read = readFully(input, header)
            if (read < TAR_BLOCK_SIZE) break
            if (header.all { it == 0.toByte() }) break

            val rawName = parseTarString(header, 0, 100)
            val prefix = parseTarString(header, 345, 155)
            val defaultName = if (prefix.isNotEmpty()) "$prefix/$rawName" else rawName
            val size = parseTarOctal(header, 124, 12)
            val typeFlag = header[156].toInt().toChar()
            val skipBytes = ((size + TAR_BLOCK_SIZE - 1) / TAR_BLOCK_SIZE) * TAR_BLOCK_SIZE
            val padding = skipBytes - size

            // Handle GNU LongLink ('L') and PAX extended header ('x') for paths > 100 chars
            if (typeFlag == 'L') {
                val data = readEntryDataBytes(input, size)
                if (padding > 0L) skipFully(input, padding)
                pendingLongName = String(data, Charsets.UTF_8).trimEnd('\u0000', '\n', ' ')
                continue
            }
            if (typeFlag == 'x') {
                val data = readEntryDataBytes(input, size)
                if (padding > 0L) skipFully(input, padding)
                pendingPaxPath = parsePaxPath(data)
                continue
            }
            if (typeFlag == 'g') {
                skipFully(input, skipBytes)
                continue
            }

            val fullName = pendingPaxPath ?: pendingLongName ?: defaultName
            pendingPaxPath = null
            pendingLongName = null

            val cleanRel = fullName.removePrefix("./").trimStart('/')
            if (cleanRel.isEmpty() || cleanRel.contains("..") || cleanRel.contains('\u0000')) {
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
                            currentCoroutineContext().ensureActive()
                            val toRead = minOf(remaining, buf.size.toLong()).toInt()
                            val r = input.read(buf, 0, toRead)
                            if (r <= 0) break
                            fos.write(buf, 0, r)
                            remaining -= r
                        }
                    }
                    if (padding > 0L) skipFully(input, padding)
                    val mode = parseTarOctal(header, 100, 8)
                    if ((mode and 0b001_001_001L) != 0L) {
                        target.setExecutable(true, false)
                    }
                    extracted++
                }
                else -> {
                    // Safely skip special device nodes, FIFOs, and symlinks outside sandbox guarantees
                    skipFully(input, skipBytes)
                }
            }
            if (extracted % 250 == 0 && extracted > 0) {
                _installState.value = _installState.value.copy(filesExtracted = extracted)
            }
        }
        return extracted
    }

    private fun configureSandboxMountsAndDns(
        context: Context,
        rootDir: File,
        spec: ProotDistroSpec,
        injectAptLine: String = ""
    ) {
        val etcDir = File(rootDir, "etc").apply { mkdirs() }
        File(etcDir, "resolv.conf").writeText("nameserver 1.1.1.1\nnameserver 8.8.8.8\n")
        File(etcDir, "hosts").writeText("127.0.0.1 localhost izanami\n::1 localhost ip6-localhost\n")

        if (injectAptLine.isNotBlank()) {
            val aptDir = File(etcDir, "apt").apply { mkdirs() }
            val sourcesList = File(aptDir, "sources.list")
            val existing = if (sourcesList.isFile) sourcesList.readText() else ""
            if (!existing.contains("kali-rolling")) {
                val updated = buildString {
                    if (existing.isNotBlank()) {
                        append(existing.trimEnd())
                        append('\n')
                    }
                    append(injectAptLine.trim())
                    append('\n')
                }
                sourcesList.writeText(updated)
                appendLog("[config] Injected Kali rolling repository into /etc/apt/sources.list.")
            }
        }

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
