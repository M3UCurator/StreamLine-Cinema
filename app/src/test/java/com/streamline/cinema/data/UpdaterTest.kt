package com.streamline.cinema.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The updater compares release tags numerically and installs the APK flavor
 * that matches the running build (32-bit ARM vs all-ABI).
 */
class UpdaterTest {

    private fun asset(name: String, size: Long = 1_000) =
        UpdateAsset(name = name, url = "https://example.test/$name", size = size)

    @Test
    fun parsesTagWithPrefixAndSuffix() {
        assertEquals(listOf(12, 77), parseVersion("v12.77"))
        assertEquals(listOf(12, 100), parseVersion("V12.100-beta"))
        assertEquals(listOf(12, 77), parseVersion(" 12.77 "))
        assertTrue(parseVersion("nightly").isEmpty())
    }

    @Test
    fun comparesVersionsNumerically() {
        assertTrue(isNewerVersion("v12.77", "12.76"))
        assertFalse(isNewerVersion("v12.76", "12.76"))
        assertFalse(isNewerVersion("v12.75", "12.76"))
        assertTrue(isNewerVersion("v12.100", "12.99"))
        assertFalse(isNewerVersion("v12.7", "12.70"))
        assertTrue(isNewerVersion("v13.0", "12.99"))
        assertFalse(isNewerVersion("nightly", "12.76"))
    }

    @Test
    fun picksTheAssetMatchingTheInstalledFlavor() {
        val assets = listOf(
            asset("Cinema111126v12.77-arm64-v8a.apk"),
            asset("Cinema111126v12.77-allabis.apk"),
            asset("Cinema111126v12.77.apk"),
            asset("checksums.txt")
        )

        assertEquals(
            "Cinema111126v12.77.apk",
            pickUpdateAsset(assets, allAbis = false)?.name
        )
        assertEquals(
            "Cinema111126v12.77-arm64-v8a.apk",
            pickUpdateAsset(assets, allAbis = false, arm64 = true)?.name
        )
        assertEquals(
            "Cinema111126v12.77-allabis.apk",
            pickUpdateAsset(assets, allAbis = true)?.name
        )
    }

    @Test
    fun armeabiInstallNeverPicksArm64() {
        val assets = listOf(
            asset("Cinema111126v12.77-arm64-v8a.apk"),
            asset("Cinema111126v12.77.apk")
        )

        assertEquals(
            "Cinema111126v12.77.apk",
            pickUpdateAsset(assets, allAbis = false, arm64 = false)?.name
        )
    }

    /** Asset order GitHub returns: sorted by name, so the plain name is second. */
    private fun sortedReleaseAssets(version: String) = listOf(
        asset("Cinema251226v$version-allabis.apk"),
        asset("Cinema251226v$version.apk"),
        asset("Cinema251226v$version.arm64-v8a.apk")
    )

    @Test
    fun newArm64SuffixIsSelectedForArm64Installs() {
        val assets = sortedReleaseAssets("12.153")
        assertEquals(
            "Cinema251226v12.153.arm64-v8a.apk",
            pickUpdateAsset(assets, allAbis = false, arm64 = true)?.name
        )
        assertEquals(
            "Cinema251226v12.153.apk",
            pickUpdateAsset(assets, allAbis = false, arm64 = false)?.name
        )
        assertEquals(
            "Cinema251226v12.153-allabis.apk",
            pickUpdateAsset(assets, allAbis = true)?.name
        )
    }

    @Test
    fun legacyPickerOnArmeabiPicksThePlainApkFromSortedReleaseAssets() {
        // Shipped 12.148 logic: first APK whose "-allabis" flag matches.
        val legacyPick = { list: List<UpdateAsset>, allAbis: Boolean ->
            list.firstOrNull {
                it.name.contains("-allabis", ignoreCase = true) == allAbis
            }?.name
        }
        val assets = sortedReleaseAssets("12.153")
        assertEquals("Cinema251226v12.153.apk", legacyPick(assets, false))
        assertEquals("Cinema251226v12.153-allabis.apk", legacyPick(assets, true))
    }

    @Test
    fun fallsBackWhenThePreferredFlavorIsMissing() {
        val onlyAllAbis = listOf(asset("Cinema111126v12.77-allabis.apk"))
        val onlyArm = listOf(asset("Cinema111126v12.77.apk"))

        assertEquals(
            "Cinema111126v12.77-allabis.apk",
            pickUpdateAsset(onlyAllAbis, allAbis = false)?.name
        )
        assertEquals(
            "Cinema111126v12.77.apk",
            pickUpdateAsset(onlyArm, allAbis = true)?.name
        )
        assertNull(pickUpdateAsset(listOf(asset("notes.txt")), allAbis = false))
    }
}
