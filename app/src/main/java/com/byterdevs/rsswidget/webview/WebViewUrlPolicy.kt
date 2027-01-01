package com.byterdevs.rsswidget.webview

private val MULTI_PART_PUBLIC_SUFFIXES = setOf(
    "co.uk", "org.uk", "ac.uk", "gov.uk",
    "com.au", "net.au", "org.au",
    "co.jp", "ne.jp", "or.jp",
    "com.br", "com.mx", "com.tr",
    "co.in", "co.nz", "co.za", "co.kr", "com.sg", "com.cn"
)

fun registrableDomain(host: String): String {
    val normalized = host.lowercase().trimEnd('.')
    if (normalized.isEmpty()) return normalized
    val parts = normalized.split('.')
    if (parts.size <= 2 || parts.all { it.all(Char::isDigit) }) return normalized
    val lastTwo = parts.takeLast(2).joinToString(".")
    return if (lastTwo in MULTI_PART_PUBLIC_SUFFIXES && parts.size >= 3) {
        parts.takeLast(3).joinToString(".")
    } else {
        lastTwo
    }
}

fun isSameSiteHost(currentHost: String?, targetHost: String?): Boolean {
    if (currentHost.isNullOrBlank() || targetHost.isNullOrBlank()) return false
    val current = currentHost.lowercase().trimEnd('.')
    val target = targetHost.lowercase().trimEnd('.')
    if (current == target) return true
    val currentDomain = registrableDomain(current)
    val targetDomain = registrableDomain(target)
    return currentDomain.isNotEmpty() && currentDomain == targetDomain
}

fun shouldKeepNavigationInWebView(
    allowSameSiteNavigation: Boolean,
    sourceHost: String?,
    targetHost: String?
): Boolean {
    return allowSameSiteNavigation && isSameSiteHost(sourceHost, targetHost)
}
