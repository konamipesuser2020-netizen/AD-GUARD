package com.shieldguard.dns

import android.content.Context
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Thread-safe, on-device domain blocklist matcher.
 * Supports exact matches and parent-domain suffix matches (e.g. "ads.example.com" matches "example.com").
 */
class BlocklistManager(context: Context) {

    private val blockedDomains = ConcurrentHashMap.newKeySet<String>()
    private val userAllowlist = ConcurrentHashMap.newKeySet<String>()
    private val userBlocklist = ConcurrentHashMap.newKeySet<String>()

    init {
        loadDefaultBlocklist(context)
    }

    private fun loadDefaultBlocklist(context: Context) {
        val rawId = context.resources.getIdentifier("default_blocklist", "raw", context.packageName)
        if (rawId == 0) return
        context.resources.openRawResource(rawId).use { input ->
            BufferedReader(InputStreamReader(input)).forEachLine { line ->
                val cleaned = line.trim().lowercase(Locale.ROOT)
                if (cleaned.isNotEmpty() && !cleaned.startsWith("#")) {
                    blockedDomains.add(cleaned)
                }
            }
        }
    }

    fun allowDomain(domain: String) {
        val d = domain.trim().lowercase(Locale.ROOT)
        if (d.isNotEmpty()) {
            userBlocklist.remove(d)
            userAllowlist.add(d)
        }
    }

    fun blockDomain(domain: String) {
        val d = domain.trim().lowercase(Locale.ROOT)
        if (d.isNotEmpty()) {
            userAllowlist.remove(d)
            userBlocklist.add(d)
        }
    }

    fun isBlocked(rawDomain: String): Boolean {
        val domain = rawDomain.trim().trimEnd('.').lowercase(Locale.ROOT)
        if (domain.isEmpty()) return false

        if (matchesSet(domain, userAllowlist)) return false
        if (matchesSet(domain, userBlocklist)) return true
        return matchesSet(domain, blockedDomains)
    }

    private fun matchesSet(domain: String, set: Set<String>): Boolean {
        var candidate = domain
        while (true) {
            if (set.contains(candidate)) return true
            val dot = candidate.indexOf('.')
            if (dot == -1 || dot == candidate.length - 1) return false
            candidate = candidate.substring(dot + 1)
        }
    }
}
