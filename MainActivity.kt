package com.shieldguard.dns

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView

/**
 * ShieldGuard — Zero-Data-Sharing Android Application
 * Pure Android SDK (zero third-party analytics, ads, or tracking dependencies).
 * Tabs: Shield | Apps | Focus (Shorts/Reels) | Safety
 */
class MainActivity : Activity() {

    private val prefs by lazy { getSharedPreferences(ShortsReelsBlockerService.PREFS_NAME, Context.MODE_PRIVATE) }
    private val selectedPackages = mutableSetOf<String>()

    private lateinit var contentFrame: LinearLayout
    private lateinit var navRow: LinearLayout
    private var currentTab = "shield"

    // Palette matching ShieldGuard dark obsidian theme
    private val bgDark = Color.parseColor("#0B101B")
    private val cardDark = Color.parseColor("#131C2E")
    private val borderDark = Color.parseColor("#25324D")
    private val emerald = Color.parseColor("#10B981")
    private val amber = Color.parseColor("#F59E0B")
    private val rose = Color.parseColor("#F43F5E")
    private val textPrimary = Color.parseColor("#F8FAFC")
    private val textMuted = Color.parseColor("#94A3B8")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selectedPackages.addAll(prefs.getStringSet("selected_apps", emptySet()) ?: emptySet())

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bgDark)
        }

        // Top App Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(48, 56, 48, 32)
            setBackgroundColor(Color.parseColor("#0E1524"))
        }
        val titleCol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f) }
        titleCol.addView(TextView(this).apply {
            text = "ShieldGuard"
            textSize = 20f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textPrimary)
        })
        titleCol.addView(TextView(this).apply {
            text = "Zero Data Sharing • Local Only"
            textSize = 11f
            setTextColor(emerald)
        })
        topBar.addView(titleCol)
        topBar.addView(badge("NO ROOT", Color.parseColor("#1E293B"), textMuted))
        root.addView(topBar)

        // Scrollable Content Area
        val scroll = ScrollView(this).apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f)
        }
        contentFrame = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 32, 40, 48)
        }
        scroll.addView(contentFrame)
        root.addView(scroll)

        // Bottom Navigation Bar
        navRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setBackgroundColor(Color.parseColor("#0E1524"))
            setPadding(16, 20, 16, 36)
        }
        root.addView(navRow)

        setContentView(root)
        renderTab(currentTab)
    }

    override fun onResume() {
        super.onResume()
        renderTab(currentTab)
    }

    private fun renderNav() {
        navRow.removeAllViews()
        val tabs = listOf(
            "shield" to "Shield",
            "apps" to "Apps",
            "focus" to "Reels",
            "safety" to "Privacy"
        )
        for ((id, label) in tabs) {
            val active = id == currentTab
            val btn = TextView(this).apply {
                text = label
                textSize = 12f
                gravity = Gravity.CENTER
                setTypeface(null, if (active) Typeface.BOLD else Typeface.NORMAL)
                setTextColor(if (active) emerald else textMuted)
                setPadding(0, 16, 0, 16)
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                setOnClickListener { renderTab(id) }
            }
            navRow.addView(btn)
        }
    }

    private fun renderTab(tab: String) {
        currentTab = tab
        renderNav()
        contentFrame.removeAllViews()
        when (tab) {
            "shield" -> renderShieldTab()
            "apps" -> renderAppsTab()
            "focus" -> renderFocusTab()
            "safety" -> renderSafetyTab()
        }
    }

    private fun renderShieldTab() {
        val active = ShieldVpnService.isRunning.get()
        val blocked = ShieldVpnService.blockedCount.get()
        val reelsBlocked = prefs.getInt(ShortsReelsBlockerService.KEY_BLOCKED_COUNT, 0)

        val hero = card().apply { gravity = Gravity.CENTER_HORIZONTAL }
        hero.addView(TextView(this).apply {
            text = if (active) "PROTECTION ACTIVE" else "PROTECTION PAUSED"
            textSize = 18f
            setTypeface(null, Typeface.BOLD)
            setTextColor(if (active) emerald else amber)
        })
        hero.addView(TextView(this).apply {
            text = "${selectedPackages.size} apps selected • Unselected bypass VPN completely"
            textSize = 12f
            setTextColor(textMuted)
            setPadding(0, 10, 0, 28)
        })
        hero.addView(primaryButton(if (active) "Stop Local VPN" else "Start Local VPN", if (active) rose else emerald) {
            if (active) stopShield() else requestAndStartShield()
        })
        contentFrame.addView(hero)

        // Stats Row
        val statsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 24, 0, 0)
        }
        statsRow.addView(statBox("ADS BLOCKED", blocked.toString(), rose))
        statsRow.addView(View(this).apply { layoutParams = LinearLayout.LayoutParams(20, 1) })
        statsRow.addView(statBox("REELS BLOCKED", reelsBlocked.toString(), amber))
        contentFrame.addView(statsRow)

        // Zero-Data Local Mode Switch
        val privacyCard = card().apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 24
            layoutParams = lp
        }
        privacyCard.addView(switchRow(
            "Zero-Data Local-Only Mode",
            "On-device blocklist only • Zero telemetry or cloud logs",
            prefs.getBoolean("zero_data_mode", true)
        ) { checked ->
            prefs.edit().putBoolean("zero_data_mode", checked).apply()
        })
        contentFrame.addView(privacyCard)
    }

    private fun renderAppsTab() {
        val header = card()
        header.addView(TextView(this).apply {
            text = "Select Apps to Filter (${selectedPackages.size} selected)"
            textSize = 15f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textPrimary)
        })
        header.addView(TextView(this).apply {
            text = "Leave banking, UPI/payment, and work apps unchecked so they bypass the VPN."
            textSize = 12f
            setTextColor(textMuted)
            setPadding(0, 8, 0, 0)
        })
        contentFrame.addView(header)

        val pm = packageManager
        val apps = pm.getInstalledApplications(PackageManager.GET_META_DATA)
            .filter { pm.getLaunchIntentForPackage(it.packageName) != null && it.packageName != packageName }
            .sortedBy { pm.getApplicationLabel(it).toString().lowercase() }

        for (app in apps) {
            val label = pm.getApplicationLabel(app).toString()
            val rowCard = card(compact = true)
            val cb = CheckBox(this).apply {
                text = "$label\n${app.packageName}"
                setTextColor(textPrimary)
                textSize = 13f
                isChecked = selectedPackages.contains(app.packageName)
                setOnCheckedChangeListener { _, checked ->
                    if (checked) selectedPackages.add(app.packageName) else selectedPackages.remove(app.packageName)
                    prefs.edit().putStringSet("selected_apps", selectedPackages.toSet()).apply()
                }
            }
            rowCard.addView(cb)
            contentFrame.addView(rowCard)
        }
    }

    private fun renderFocusTab() {
        val enabled = isAccessibilityServiceEnabled()
        val statusCard = card()
        statusCard.addView(TextView(this).apply {
            text = "Shorts & Reels Blocker"
            textSize = 16f
            setTypeface(null, Typeface.BOLD)
            setTextColor(textPrimary)
        })
        statusCard.addView(TextView(this).apply {
            text = if (enabled) "Accessibility Guard: ACTIVE (Strictly scoped to social apps)" else "Permission needed: Enable ShieldGuard in Accessibility Settings"
            textSize = 12f
            setTextColor(if (enabled) emerald else amber)
            setPadding(0, 8, 0, 20)
        })
        statusCard.addView(primaryButton(if (enabled) "Manage Accessibility" else "Enable Reels Blocker", if (enabled) emerald else amber) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        contentFrame.addView(statusCard)

        val togglesCard = card().apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 20
            layoutParams = lp
        }
        togglesCard.addView(switchRow("Master Reels Blocker", "Automatically exit short-form feeds", prefs.getBoolean(ShortsReelsBlockerService.KEY_MASTER, true)) {
            prefs.edit().putBoolean(ShortsReelsBlockerService.KEY_MASTER, it).apply()
        })
        togglesCard.addView(switchRow("YouTube Shorts", "Exit Shorts player, keep normal videos working", prefs.getBoolean(ShortsReelsBlockerService.KEY_YT_SHORTS, true)) {
            prefs.edit().putBoolean(ShortsReelsBlockerService.KEY_YT_SHORTS, it).apply()
        })
        togglesCard.addView(switchRow("Instagram Reels", "Exit Reels tab, keep DMs & posts working", prefs.getBoolean(ShortsReelsBlockerService.KEY_IG_REELS, true)) {
            prefs.edit().putBoolean(ShortsReelsBlockerService.KEY_IG_REELS, it).apply()
        })
        togglesCard.addView(switchRow("Facebook Reels", "Exit Facebook short video viewer", prefs.getBoolean(ShortsReelsBlockerService.KEY_FB_REELS, false)) {
            prefs.edit().putBoolean(ShortsReelsBlockerService.KEY_FB_REELS, it).apply()
        })
        togglesCard.addView(switchRow("Snapchat Spotlight", "Block Spotlight endless feed", prefs.getBoolean(ShortsReelsBlockerService.KEY_SNAP_SPOTLIGHT, false)) {
            prefs.edit().putBoolean(ShortsReelsBlockerService.KEY_SNAP_SPOTLIGHT, it).apply()
        })
        togglesCard.addView(switchRow("TikTok", "Immediately exit TikTok app", prefs.getBoolean(ShortsReelsBlockerService.KEY_TIKTOK, false)) {
            prefs.edit().putBoolean(ShortsReelsBlockerService.KEY_TIKTOK, it).apply()
        })
        contentFrame.addView(togglesCard)

        val actionCard = card().apply {
            val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            lp.topMargin = 20
            layoutParams = lp
        }
        val currentMode = prefs.getString(ShortsReelsBlockerService.KEY_ACTION_MODE, "back") ?: "back"
        actionCard.addView(switchRow(
            "Redirect to Home Screen",
            if (currentMode == "home") "Exits to phone Home screen" else "Presses Back (stays inside app)",
            currentMode == "home"
        ) { checked ->
            prefs.edit().putString(ShortsReelsBlockerService.KEY_ACTION_MODE, if (checked) "home" else "back").apply()
            renderTab("focus")
        })
        contentFrame.addView(actionCard)
    }

    private fun renderSafetyTab() {
        val items = listOf(
            "Zero Cloud Backup" to "allowBackup=false & dataExtractionRules block all uploads to Google Drive or external servers.",
            "No Root & No MITM SSL Cert" to "Never decrypts HTTPS passwords, chats, or banking traffic. Only DNS UDP/53 lookups are filtered.",
            "Scoped Accessibility Service" to "XML packageNames limits detection strictly to YouTube, Instagram, Facebook, Snapchat, and TikTok.",
            "Zero Third-Party SDKs" to "build.gradle.kts contains zero analytics, ad, or crash-reporting libraries.",
            "No Cleartext HTTP" to "network_security_config.xml blocks insecure unencrypted HTTP traffic."
        )
        for ((title, desc) in items) {
            val c = card(compact = true)
            c.addView(TextView(this).apply {
                text = "✓  $title"
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
                setTextColor(emerald)
            })
            c.addView(TextView(this).apply {
                text = desc
                textSize = 12f
                setTextColor(textMuted)
                setPadding(0, 6, 0, 0)
            })
            contentFrame.addView(c)
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val expected = "$packageName/${ShortsReelsBlockerService::class.java.canonicalName}"
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) return true
        }
        return false
    }

    private fun requestAndStartShield() {
        val vpnIntent = VpnService.prepare(this)
        if (vpnIntent != null) startActivityForResult(vpnIntent, 100) else startShieldService()
    }

    @Deprecated("Simple Activity API used for zero-dependency build")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 100 && resultCode == RESULT_OK) startShieldService()
    }

    private fun startShieldService() {
        val intent = Intent(this, ShieldVpnService::class.java).apply {
            action = ShieldVpnService.ACTION_START
            putStringArrayListExtra(ShieldVpnService.EXTRA_SELECTED_APPS, ArrayList(selectedPackages))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
        renderTab("shield")
    }

    private fun stopShield() {
        startService(Intent(this, ShieldVpnService::class.java).apply { action = ShieldVpnService.ACTION_STOP })
        renderTab("shield")
    }

    private fun card(compact: Boolean = false): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val pad = if (compact) 28 else 40
        setPadding(pad, pad, pad, pad)
        background = GradientDrawable().apply {
            setColor(cardDark)
            cornerRadius = 32f
            setStroke(2, borderDark)
        }
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = if (compact) 16 else 0
        }
    }

    private fun statBox(label: String, value: String, color: Int): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        setPadding(24, 30, 24, 30)
        background = GradientDrawable().apply {
            setColor(cardDark)
            cornerRadius = 28f
            setStroke(2, borderDark)
        }
        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        addView(TextView(context).apply { text = label; textSize = 10f; setTextColor(textMuted) })
        addView(TextView(context).apply { text = value; textSize = 22f; setTypeface(null, Typeface.BOLD); setTextColor(color) })
    }

    private fun switchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, 14, 0, 14)
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        col.addView(TextView(context).apply { text = title; textSize = 13f; setTypeface(null, Typeface.BOLD); setTextColor(textPrimary) })
        col.addView(TextView(context).apply { text = desc; textSize = 11f; setTextColor(textMuted) })
        addView(col)
        addView(Switch(context).apply {
            isChecked = checked
            setOnCheckedChangeListener { _, isChecked -> onChange(isChecked) }
        })
    }

    private fun primaryButton(label: String, color: Int, onClick: () -> Unit): Button = Button(this).apply {
        text = label
        textSize = 13f
        isAllCaps = false
        setTextColor(Color.WHITE)
        setPadding(48, 24, 48, 24)
        background = GradientDrawable().apply {
            setColor(color)
            cornerRadius = 28f
        }
        setOnClickListener { onClick() }
    }

    private fun badge(label: String, bg: Int, fg: Int): TextView = TextView(this).apply {
        text = label
        textSize = 10f
        setTypeface(null, Typeface.BOLD)
        setTextColor(fg)
        setPadding(22, 10, 22, 10)
        background = GradientDrawable().apply { setColor(bg); cornerRadius = 18f }
    }
}
