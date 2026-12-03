package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A refused in-app update must say what actually happened: Android's raw
 * PackageInstaller text ("INSTALL_FAILED_UPDATE_INCOMPATIBLE: ...") leaves a
 * viewer with nothing to do.
 */
class InstallFailureTest {

    @Test
    fun recognisesTheSignatureMismatchAndroidReports() {
        val message =
            "INSTALL_FAILED_UPDATE_INCOMPATIBLE: Package com.streamline.cinema " +
                "signatures do not match previously installed version; ignoring!"
        assertTrue(InstallFailure.isSignatureMismatch(message))
        assertEquals(InstallFailure.SIGNATURE_MISMATCH, InstallFailure.explain(message))
    }

    @Test
    fun recognisesOtherWaysOfSayingTheKeysDiffer() {
        assertTrue(InstallFailure.isSignatureMismatch("Signatures do not match."))
        assertTrue(InstallFailure.isSignatureMismatch("signature mismatch for package"))
        assertTrue(InstallFailure.isSignatureMismatch("APK is signed with a different signature"))
    }

    @Test
    fun leavesUnrelatedFailuresAlone() {
        val storage = "INSTALL_FAILED_INSUFFICIENT_STORAGE"
        assertFalse(InstallFailure.isSignatureMismatch(storage))
        val explained = InstallFailure.explain(storage)
        assertTrue(explained.startsWith("Update install failed:"))
        assertTrue(explained.contains(storage))
        assertTrue(explained.contains("Nothing was changed"))
    }

    @Test
    fun explainsAMissingMessageInsteadOfShowingNull() {
        assertFalse(InstallFailure.isSignatureMismatch(null))
        assertEquals(
            "Update install failed: the system gave no reason. Nothing was changed.",
            InstallFailure.explain(null)
        )
        assertEquals(
            "Update install failed: the system gave no reason. Nothing was changed.",
            InstallFailure.explain("  ")
        )
    }

    @Test
    fun theMismatchSentenceSaysWhatToDo() {
        assertTrue(InstallFailure.SIGNATURE_MISMATCH.contains("different key"))
        assertTrue(InstallFailure.SIGNATURE_MISMATCH.contains("Nothing was changed"))
        assertTrue(InstallFailure.SIGNATURE_MISMATCH.contains("Download the build signed"))
    }
}
