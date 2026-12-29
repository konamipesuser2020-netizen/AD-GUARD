package com.shieldguard.dns

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger

/**
 * Professional, strictly local Shorts & Reels Blocker.
 *
 * Privacy Guarantees:
 * - Scoped in XML strictly to YouTube, Instagram, Facebook, Snapchat, and TikTok.
 * - Checks only view-resource IDs and player flags inside RAM to detect short-form players.
 * - Never reads chat messages, usernames, video titles, or passwords.
 * - Never logs, saves, or transmits any screen content.
 */
class ShortsReelsBlockerService : AccessibilityService() {

    companion object {
        const val PREFS_NAME = "shieldguard_prefs"
        const val KEY_MASTER = "reels_master_on"
        const val KEY_YT_SHORTS = "block_yt_shorts"
        const val KEY_IG_REELS = "block_ig_reels"
        const val KEY_FB_REELS = "block_fb_reels"
        const val KEY_SNAP_SPOTLIGHT = "block_snap_spotlight"
        const val KEY_TIKTOK = "block_tiktok"
        const val KEY_ACTION_MODE = "reels_action_mode" // "back" or "home"
        const val KEY_SCHEDULE_MODE = "reels_schedule_mode" // "always", "work", "sleep"
        const val KEY_BLOCKED_COUNT = "reels_blocked_count"

        private const val PKG_YOUTUBE = "com.google.android.youtube"
        private const val PKG_INSTAGRAM = "com.instagram.android"
        private const val PKG_FACEBOOK = "com.facebook.katana"
        private const val PKG_SNAPCHAT = "com.snapchat.android"
        private const val PKG_TIKTOK = "com.zhiliaoapp.musically"

        private const val COOLDOWN_MS = 950L
        val sessionBlocked = AtomicInteger(0)
    }

    private var lastTriggerMs = 0L
    private val mainHandler = Handler(Looper.getMainLooper())

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        val pkg = event.packageName?.toString() ?: return

        val prefs = getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (!prefs.getBoolean(KEY_MASTER, true)) return
        if (!isWithinSchedule(prefs.getString(KEY_SCHEDULE_MODE, "always") ?: "always")) return

        val now = SystemClock.elapsedRealtime()
        if (now - lastTriggerMs < COOLDOWN_MS) return

        val root = rootInActiveWindow ?: return
        val hitLabel = when (pkg) {
            PKG_YOUTUBE -> if (prefs.getBoolean(KEY_YT_SHORTS, true) && isYouTubeShorts(root)) "YouTube Shorts" else null
            PKG_INSTAGRAM -> if (prefs.getBoolean(KEY_IG_REELS, true) && isInstagramReels(root)) "Instagram Reels" else null
            PKG_FACEBOOK -> if (prefs.getBoolean(KEY_FB_REELS, false) && isFacebookReels(root)) "Facebook Reels" else null
            PKG_SNAPCHAT -> if (prefs.getBoolean(KEY_SNAP_SPOTLIGHT, false) && isSnapchatSpotlight(root)) "Snapchat Spotlight" else null
            PKG_TIKTOK -> if (prefs.getBoolean(KEY_TIKTOK, false)) "TikTok" else null
            else -> null
        }

        if (hitLabel != null) {
            lastTriggerMs = now
            val total = prefs.getInt(KEY_BLOCKED_COUNT, 0) + 1
            prefs.edit().putInt(KEY_BLOCKED_COUNT, total).apply()
            sessionBlocked.incrementAndGet()

            val mode = prefs.getString(KEY_ACTION_MODE, "back") ?: "back"
            val action = if (mode == "home") GLOBAL_ACTION_HOME else GLOBAL_ACTION_BACK
            performGlobalAction(action)

            mainHandler.post {
                Toast.makeText(
                    applicationContext,
                    "ShieldGuard blocked $hitLabel",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    override fun onInterrupt() {
        // Nothing persisted or queued.
    }

    private fun isYouTubeShorts(root: AccessibilityNodeInfo): Boolean {
        return hasAnyViewId(
            root,
            listOf(
                "$PKG_YOUTUBE:id/reel_player_page_container",
                "$PKG_YOUTUBE:id/reel_recycler",
                "$PKG_YOUTUBE:id/reel_player_overlay_root",
                "$PKG_YOUTUBE:id/shorts_player_container"
            )
        )
    }

    private fun isInstagramReels(root: AccessibilityNodeInfo): Boolean {
        return hasAnyViewId(
            root,
            listOf(
                "$PKG_INSTAGRAM:id/clips_viewer_view_pager",
                "$PKG_INSTAGRAM:id/clips_video_container",
                "$PKG_INSTAGRAM:id/clips_swipe_refresh_layout",
                "$PKG_INSTAGRAM:id/clips_tab_reels_viewer"
            )
        )
    }

    private fun isFacebookReels(root: AccessibilityNodeInfo): Boolean {
        return hasAnyViewId(
            root,
            listOf(
                "$PKG_FACEBOOK:id/reels_viewer_container",
                "$PKG_FACEBOOK:id/fb_shorts_viewer_container"
            )
        )
    }

    private fun isSnapchatSpotlight(root: AccessibilityNodeInfo): Boolean {
        return hasAnyViewId(
            root,
            listOf(
                "$PKG_SNAPCHAT:id/spotlight_feed_container",
                "$PKG_SNAPCHAT:id/spotlight_card_container"
            )
        )
    }

    private fun hasAnyViewId(root: AccessibilityNodeInfo, ids: List<String>): Boolean {
        for (id in ids) {
            try {
                val matches = root.findAccessibilityNodeInfosByViewId(id)
                if (!matches.isNullOrEmpty()) return true
            } catch (_: Exception) {
                // Ignore transient window detachment errors safely
            }
        }
        return false
    }

    private fun isWithinSchedule(mode: String): Boolean {
        if (mode == "always") return true
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (mode) {
            "work" -> hour in 8..18 // 08:00 - 18:59
            "sleep" -> hour >= 22 || hour < 7 // 22:00 - 06:59
            else -> true
        }
    }
}
