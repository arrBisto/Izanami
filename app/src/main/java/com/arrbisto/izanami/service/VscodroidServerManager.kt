package com.arrbisto.izanami.service

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File

data class WorkspaceFileItem(
    val name: String,
    val relativePath: String,
    val isDirectory: Boolean,
    val sizeBytes: Long
)

object VscodroidServerManager {
    private val _serverRunning = MutableStateFlow(false)
    val serverRunning: StateFlow<Boolean> = _serverRunning.asStateFlow()

    private val _serverUrl = MutableStateFlow("http://127.0.0.1:8080")
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    fun toggleServer(start: Boolean) {
        _serverRunning.value = start
    }

    fun listWorkspaceFiles(workspacePath: String): List<WorkspaceFileItem> {
        val root = File(workspacePath)
        if (!root.exists()) return emptyList()
        return root.walkTopDown().maxDepth(3)
            .filter { it != root }
            .sortedWith(compareBy({ !it.isDirectory }, { it.relativeTo(root).path }))
            .take(60)
            .map {
                WorkspaceFileItem(
                    name = it.name,
                    relativePath = it.relativeTo(root).path,
                    isDirectory = it.isDirectory,
                    sizeBytes = if (it.isFile) it.length() else 0L
                )
            }.toList()
    }

    fun readFile(workspacePath: String, relPath: String): String {
        val f = File(workspacePath, relPath)
        return if (f.exists() && f.isFile && f.length() < 200_000) {
            runCatching { f.readText() }.getOrDefault("// Unable to read file")
        } else {
            "// File empty or not found: $relPath"
        }
    }

    fun writeFile(workspacePath: String, relPath: String, content: String): Boolean =
        runCatching {
            val f = File(workspacePath, relPath)
            f.parentFile?.mkdirs()
            f.writeText(content)
            true
        }.getOrDefault(false)
}
