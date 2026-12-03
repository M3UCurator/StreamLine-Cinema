package com.streamline.cinema.data

/**
 * Turns a refused in-app update into a sentence a viewer can act on.
 *
 * PackageInstaller reports Android's raw failure, e.g.
 * "INSTALL_FAILED_UPDATE_INCOMPATIBLE: ... signatures do not match ...", and the
 * commonest cause of an in-app update failing is a build signed with a key other
 * than the installed app's: Android refuses it and nothing the viewer taps in the
 * prompt can make it install over the current app.
 */
object InstallFailure {

    /** Shown both when the updater rejects a mismatched APK and when Android does. */
    const val SIGNATURE_MISMATCH =
        "Android refused this update because it is signed with a different key " +
            "than the installed StreamLine Cinema, so it cannot install over it. " +
            "Nothing was changed. Download the build signed with the original " +
            "key, or uninstall StreamLine Cinema and install this file from " +
            "scratch (that erases the app's saved settings)."

    /** Failures that mean "this APK is signed by another key", not a generic error. */
    private val MISMATCH_HINTS = listOf(
        "signatures do not match",
        "signature mismatch",
        "signatures do not match previously installed version",
        "incompatible signatures",
        "certificates do not match",
        "certificate does not match"
    )

    fun isSignatureMismatch(message: String?): Boolean {
        val text = message?.lowercase() ?: return false
        if (MISMATCH_HINTS.any { it in text }) return true
        return "signature" in text && ("match" in text || "different" in text)
    }

    /** The sentence to show for [statusMessage]; the raw code only goes to the log. */
    fun explain(statusMessage: String?): String =
        if (isSignatureMismatch(statusMessage)) {
            SIGNATURE_MISMATCH
        } else {
            val reason = statusMessage?.takeIf { it.isNotBlank() } ?: "the system gave no reason"
            "Update install failed: $reason. Nothing was changed."
        }
}
