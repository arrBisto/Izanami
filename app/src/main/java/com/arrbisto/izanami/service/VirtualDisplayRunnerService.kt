package com.arrbisto.izanami.service

import android.app.ActivityOptions
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader
import android.os.Build
import android.os.IBinder
import android.view.Display
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class VirtualDisplayStatus(
    val active: Boolean = false,
    val displayId: Int = Display.INVALID_DISPLAY,
    val width: Int = 1080,
    val height: Int = 2400,
    val lastPackage: String = ""
)

class VirtualDisplayRunnerService : Service() {

    companion object {
        const val ACTION_START = "com.arrbisto.izanami.vdisplay.START"
        const val ACTION_LAUNCH_APP = "com.arrbisto.izanami.vdisplay.LAUNCH"
        const val ACTION_BRING_TO_MAIN = "com.arrbisto.izanami.vdisplay.BRING_MAIN"
        const val ACTION_STOP = "com.arrbisto.izanami.vdisplay.STOP"
        const val EXTRA_PACKAGE = "extra_package"

        private const val CHANNEL_ID = "izanami_virtual_display"
        private const val NOTIF_ID = 6042
        private const val WIDTH = 1080
        private const val HEIGHT = 2400
        private const val DPI = 420

        private val _status = MutableStateFlow(VirtualDisplayStatus())
        val status: StateFlow<VirtualDisplayStatus> = _status.asStateFlow()
    }

    private var imageReader: ImageReader? = null
    private var virtualDisplay: VirtualDisplay? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                teardownDisplay()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
            ACTION_LAUNCH_APP -> {
                ensureDisplay()
                val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
                if (pkg.isNotBlank()) launchOnVirtualDisplay(pkg)
            }
            ACTION_BRING_TO_MAIN -> {
                val pkg = intent.getStringExtra(EXTRA_PACKAGE).orEmpty().ifBlank { _status.value.lastPackage }
                if (pkg.isNotBlank()) bringPackageToMainDisplay(pkg)
            }
            else -> {
                startForeground(NOTIF_ID, buildNotification("IzanamiVirtualScreen standby (1080×2400)"))
                ensureDisplay()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        teardownDisplay()
        super.onDestroy()
    }

    private fun ensureDisplay() {
        if (virtualDisplay != null) return
        val dm = getSystemService(DisplayManager::class.java) ?: return
        val reader = ImageReader.newInstance(WIDTH, HEIGHT, PixelFormat.RGBA_8888, 2)
        val vd = dm.createVirtualDisplay(
            "IzanamiVirtualScreen",
            WIDTH,
            HEIGHT,
            DPI,
            reader.surface,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY
        )
        imageReader = reader
        virtualDisplay = vd
        val id = vd?.display?.displayId ?: Display.INVALID_DISPLAY
        _status.value = VirtualDisplayStatus(
            active = vd != null,
            displayId = id,
            width = WIDTH,
            height = HEIGHT,
            lastPackage = _status.value.lastPackage
        )
        startForeground(NOTIF_ID, buildNotification("Virtual display active (id=$id)"))
    }

    private fun launchOnVirtualDisplay(packageName: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_MULTIPLE_TASK)
        val displayId = virtualDisplay?.display?.displayId ?: return
        val options = ActivityOptions.makeBasic()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            options.launchDisplayId = displayId
        }
        runCatching { startActivity(launchIntent, options.toBundle()) }
        _status.value = _status.value.copy(lastPackage = packageName)
    }

    private fun bringPackageToMainDisplay(packageName: String) {
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName) ?: return
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        runCatching { startActivity(launchIntent) }
    }

    private fun teardownDisplay() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        _status.value = VirtualDisplayStatus()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Izanami Virtual Display",
                NotificationManager.IMPORTANCE_LOW
            )
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setContentTitle("Izanami Virtual Screen")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .setOngoing(true)
            .build()
    }
}
