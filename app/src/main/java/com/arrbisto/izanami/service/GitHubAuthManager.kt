package com.arrbisto.izanami.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.arrbisto.izanami.jni.NativeIzanamiBridge

object GitHubAuthManager {
    private const val DEVICE_VERIFY_URL = "https://github.com/login/device"

    fun openDeviceAuthPage(context: Context) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(DEVICE_VERIFY_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun isTokenLinked(): Boolean {
        val keys = NativeIzanamiBridge.vaultListKeys()
        return "github_oauth" in keys || "github_pat" in keys
    }

    fun sealGitHubTokenInVault(token: String): Boolean {
        if (!NativeIzanamiBridge.isVaultUnlocked()) {
            NativeIzanamiBridge.vaultUnlockWithTee()
        }
        return NativeIzanamiBridge.vaultStore("github_oauth", token.trim())
    }
}
