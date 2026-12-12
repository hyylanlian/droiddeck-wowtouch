package com.droiddeck.wowtouch

import com.droiddeck.launcher.runtime.BattleNet
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WowTouchTargetsTest {
    private fun dir() = Files.createTempDirectory("wow").toFile()

    private fun addOns(root: File, flavor: String? = null): File =
        File(if (flavor == null) root else File(root, flavor), "Interface/AddOns").apply { mkdirs() }

    @Test fun resolvesEveryFlavorAroundTheExecutable() {
        val root = dir()
        val retail = addOns(root, "_retail_")
        val forever = addOns(root, "_forever_")
        File(root, "Wow.exe").writeText("")

        val found = WowTouchTargets.resolve(File(root, "Wow.exe").path)
        assertEquals(setOf(retail.canonicalPath, forever.canonicalPath), found.map { it.canonicalPath }.toSet())
    }

    @Test fun resolvesTheFlavorAnExecutableSitsIn() {
        val flavor = dir()
        val addOns = addOns(flavor)
        File(flavor, "WowClassic.exe").writeText("")

        assertEquals(listOf(addOns), WowTouchTargets.resolve(File(flavor, "WowClassic.exe").path))
    }

    @Test fun otherProgramsAndBareExecutablesFindNothing() {
        val root = dir()
        addOns(root, "_retail_")
        File(root, "notepad.exe").writeText("")

        assertTrue(WowTouchTargets.resolve(File(root, "notepad.exe").path).isEmpty())
        assertTrue(WowTouchTargets.resolve(null).isEmpty())
        assertTrue(WowTouchTargets.resolve("").isEmpty())
    }

    @Test fun battleNetLaunchesResolveTheirTitle() {
        val forever = WowTouchTargets.titleOf(BattleNet.PROGRAM, listOf("launch", "WoWF"))
        assertEquals("_forever_", forever?.flavor)
        assertEquals("wow", WowTouchTargets.titleOf(BattleNet.PROGRAM, listOf("launch", "WoW"))?.uid)
        assertNull("Diablo has no flavors", WowTouchTargets.titleOf(BattleNet.PROGRAM, listOf("launch", "D3")))
        assertNull("a client started by its own path", WowTouchTargets.titleOf("/tmp/Wow.exe", listOf("launch", "WoWF")))
        assertNull("no launch argument", WowTouchTargets.titleOf(BattleNet.PROGRAM, emptyList()))
        assertNull(WowTouchTargets.titleOf(BattleNet.PROGRAM, listOf("launch")))
    }

    @Test fun launchedDrawsTheLineForTheDrawer() {
        assertTrue(WowTouchTargets.launched(BattleNet.PROGRAM, listOf("launch", "WoWF")))
        val flavor = dir()
        addOns(flavor, "_forever_")
        File(flavor, "Wow.exe").writeText("")
        assertTrue(WowTouchTargets.launched(File(flavor, "Wow.exe").path, emptyList()))
        assertFalse(WowTouchTargets.launched("/usr/bin/firefox", emptyList()))
        assertFalse(WowTouchTargets.launched(null, emptyList()))
    }
}

class WowTouchAccountTest {
    private fun wtf(): File = Files.createTempDirectory("wtf").toFile()

    private fun saved(wtf: File, account: String, name: String = TouchKeySync.FILE): File =
        File(wtf, "Account/$account/SavedVariables").apply { mkdirs() }.resolve(name)

    /** The newest ForeverGo file names the account, whichever of its SavedVariables names it was written under. */
    @Test fun newestAccountWins() {
        val wtf = wtf()
        val a = saved(wtf, "AAA")
        val b = saved(wtf, "BBB")
        val old = saved(wtf, "CCC", TouchKeySync.OLD_FILE)
        assertEquals("BBB", WowTouchAccount.newest(wtf) { file -> if (file == b) 300L else if (file == a) 100L else 50L })
        assertEquals("CCC", WowTouchAccount.newest(wtf) { file -> if (file == old) 900L else 100L })
        assertEquals("AAA", WowTouchAccount.newest(wtf) { 100L })
    }

    @Test fun noSavedVariablesIsTheDefaultProfile() {
        val wtf = wtf()
        File(wtf, "Account/EMPTY").mkdirs()
        assertEquals(WowTouchAccount.DEFAULT, WowTouchAccount.newest(wtf))
    }
}
