package app.podium

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.UserManager
import app.podium.player.service.PlaybackDependencies

class PodiumApplication : Application(), PlaybackDependencies.Provider {

    val graph: AppGraph by lazy { AppGraph(this) }

    override fun onCreate() {
        super.onCreate()
        // Direct Boot (LOCKED_BOOT_COMPLETED): only AlarmReceiver/ClockRepository run, using
        // device-protected storage. Everything else waits for the user to unlock.
        val userManager = getSystemService(Context.USER_SERVICE) as? UserManager
        if (userManager?.isUserUnlocked == true) {
            app.podium.ecosystem.EcosystemClient.syncFromHub(this)
        } else {
            val unlockReceiver = object : BroadcastReceiver() {
                override fun onReceive(ctx: Context, intent: Intent?) {
                    if (intent?.action == Intent.ACTION_USER_UNLOCKED) {
                        runCatching { unregisterReceiver(this) }
                        app.podium.ecosystem.EcosystemClient.syncFromHub(this@PodiumApplication)
                    }
                }
            }
            runCatching { registerReceiver(unlockReceiver, IntentFilter(Intent.ACTION_USER_UNLOCKED)) }
        }
    }

    override val playbackDependencies: PlaybackDependencies
        get() {
            // Ensure headless background PlaybackService sessions also publish Now Playing to the launcher Live Tile.
            android.os.Handler(android.os.Looper.getMainLooper()).post {
                runCatching { graph.localPlayback.connect() }
            }
            return graph.playbackDependencies
        }
}
