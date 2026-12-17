package io.github.computerhof.kipodcast.update

import android.content.pm.PackageInstaller
import io.github.computerhof.kipodcast.core.InstallOutcome
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Die Zuordnung in `core` kennt Android nicht und führt die Zahlen des Systems deshalb selbst. Hier
 * wird geprüft, dass sie mit denen von [PackageInstaller] übereinstimmen.
 */
class InstallStatusContractTest {
    @Test
    fun `die Zahlen in core sind die von PackageInstaller`() {
        val expected = mapOf(
            InstallOutcome.PENDING_USER_ACTION to PackageInstaller.STATUS_PENDING_USER_ACTION,
            InstallOutcome.SUCCESS to PackageInstaller.STATUS_SUCCESS,
            InstallOutcome.FAILURE to PackageInstaller.STATUS_FAILURE,
            InstallOutcome.BLOCKED to PackageInstaller.STATUS_FAILURE_BLOCKED,
            InstallOutcome.ABORTED to PackageInstaller.STATUS_FAILURE_ABORTED,
            InstallOutcome.INVALID to PackageInstaller.STATUS_FAILURE_INVALID,
            InstallOutcome.CONFLICT to PackageInstaller.STATUS_FAILURE_CONFLICT,
            InstallOutcome.STORAGE to PackageInstaller.STATUS_FAILURE_STORAGE,
            InstallOutcome.INCOMPATIBLE to PackageInstaller.STATUS_FAILURE_INCOMPATIBLE,
            InstallOutcome.TIMEOUT to PackageInstaller.STATUS_FAILURE_TIMEOUT,
        )
        for ((outcome, code) in expected) assertEquals(outcome.name, code, outcome.code)
        // Alles, was das System melden kann, ist erfasst; der Rest sind eigene Ausgänge der App.
        assertEquals(expected.keys, InstallOutcome.entries.filter { it.fromSystem }.toSet())
    }
}
