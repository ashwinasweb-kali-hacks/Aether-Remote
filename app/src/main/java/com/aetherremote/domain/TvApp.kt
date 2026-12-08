package com.aetherremote.domain

/** An app that exists on the TV, as reported by the AETHER TV companion. */
data class TvApp(
    val packageName: String,
    val label: String,
    val launchable: Boolean = true
) {
    val initial: String get() = label.trim().take(1).uppercase().ifBlank { "?" }
}
