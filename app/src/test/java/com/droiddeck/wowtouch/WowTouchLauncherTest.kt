package com.droiddeck.wowtouch

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.droiddeck.launcher.runtime.BattleNet
import com.droiddeck.launcher.runtime.LinuxRuntime
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Battle.net is a session of its own and starts the game itself, so the launch arguments name no product. The clients under
 * its prefix are the ones that can appear; the addon's beacon then decides when one has.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WowTouchLauncherTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private val stores = File(LinuxRuntime.rootDir(context), "root/Games/Stores")
    private val shared = android.os.Environment.getExternalStorageDirectory()

    @org.junit.Before fun clean() {
        File(BattleNet.prefix(context), "pfx").deleteRecursively()
        stores.deleteRecursively()
        File(shared, "WoW Forever").deleteRecursively()
    }

    private fun client(flavor: String): File =
        File(BattleNet.prefix(context), "pfx/drive_c/Program Files (x86)/World of Warcraft/$flavor/Interface/AddOns")

    /** The stores' own tree: `Z:\root\Games\Stores\Battle.net\World of Warcraft\_forever_`. */
    private fun storeClient(flavor: String): File =
        File(stores, "Battle.net/World of Warcraft/$flavor/Interface/AddOns")

    @Test fun findsEveryClientUnderThePrefix() {
        val forever = client("_forever_").apply { mkdirs() }
        val retail = client("_retail_").apply { mkdirs() }

        assertEquals(setOf(forever.canonicalPath, retail.canonicalPath), WowTouchTargets.launcherClients(context).map { it.canonicalPath }.toSet())
        assertTrue(WowTouchTargets.resolve(context, BattleNet.PROGRAM, emptyList()).isNotEmpty())
    }

    @Test fun aSessionWithNoProgramStillFindsThePrefix() {
        val forever = client("_forever_").apply { mkdirs() }

        assertEquals(listOf(forever.canonicalPath), WowTouchTargets.resolve(context, null, emptyList()).map { it.canonicalPath })
    }

    /** A client installed on the phone's own storage: `/sdcard/WoW Forever/_forever_`, where a standalone app puts one. */
    @Test fun aClientOnSharedStorageIsFound() {
        val forever = File(shared, "WoW Forever/_forever_/Interface/AddOns").apply { mkdirs() }

        assertEquals(listOf(forever.canonicalPath), WowTouchTargets.externalInstalls(context).map { it.canonicalPath })
        assertTrue(WowTouchTargets.resolve(context, null, emptyList()).any { it.canonicalPath == forever.canonicalPath })
    }

    @Test fun aClientInTheStoreTreeIsFound() {
        val forever = storeClient("_forever_").apply { mkdirs() }

        assertEquals(listOf(forever.canonicalPath), WowTouchTargets.launcherClients(context).map { it.canonicalPath })
        assertTrue(WowTouchTargets.resolve(context, null, emptyList()).isNotEmpty())
    }

    @Test fun aLauncherWithoutAClientFindsNothing() {
        assertTrue(WowTouchTargets.launcherClients(context).isEmpty())
        assertTrue(WowTouchTargets.resolve(context, BattleNet.PROGRAM, emptyList()).isEmpty())
        assertTrue(WowTouchTargets.resolve(context, "/usr/bin/firefox", emptyList()).isEmpty())
    }

    @Test fun aClientStartedByItsOwnPathIsStillResolved() {
        val addOns = client("_forever_").apply { mkdirs() }
        val exe = File(addOns, "../../../Wow.exe").apply { writeText("") }

        assertTrue(WowTouchTargets.resolve(exe.path).contains(addOns))
    }
}
