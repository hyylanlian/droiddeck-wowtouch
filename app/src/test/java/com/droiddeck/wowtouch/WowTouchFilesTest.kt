package com.droiddeck.wowtouch

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.io.File
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The folders the overlay owns in a WoW client: the addons' assets, Settings.lua and the CVars the touch session wants. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WowTouchFilesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun saved(dir: File, name: String, text: String) = File(dir, "SavedVariables").apply { mkdirs() }.let { File(it, name).apply { writeText(text) } }

    private fun addOns(): File = Files.createTempDirectory("addons").toFile()

    @Before fun clean() {
        context.getSharedPreferences("wowtouch_settings", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test fun oldSavedVariablesAreRenamedForAccountAndCharacters() {
        val accounts = Files.createTempDirectory("wtf").toFile()
        val account = File(accounts, "ME")
        val char = File(account, "Realm/Hero")
        saved(account, "ForeverywhereTouch.lua", "old account")
        saved(account, "ForeverywhereTouch.lua.bak", "old bak")
        saved(char, "ForeverywhereTouch.lua", "old char")

        WowTouchFiles.renameSavedVariables(accounts)

        assertEquals("old account", File(account, "SavedVariables/ForeverGo.lua").readText())
        assertEquals("old bak", File(account, "SavedVariables/ForeverGo.lua.bak").readText())
        assertEquals("old char", File(char, "SavedVariables/ForeverGo.lua").readText())
        assertFalse(File(account, "SavedVariables/ForeverywhereTouch.lua").exists())
        assertFalse(File(char, "SavedVariables/ForeverywhereTouch.lua").exists())
    }

    @Test fun existingForeverGoFileIsNeverOverwritten() {
        val accounts = Files.createTempDirectory("wtf").toFile()
        val account = File(accounts, "ME")
        val old = saved(account, "ForeverywhereTouch.lua", "old")
        val new = saved(account, "ForeverGo.lua", "new")

        WowTouchFiles.renameSavedVariables(accounts)

        assertTrue("the old name is left for the client to drop", old.exists())
        assertEquals("new", new.readText())
    }

    /** Every addon folder the assets carry lands in the client, from the packaged assets themselves. */
    @Test fun installsEveryAddonFolder() {
        val addOns = addOns()

        WowTouchFiles.installAddons(context, addOns)

        TouchSpec.ADDON_FOLDERS.forEach { assertTrue("$it missing", File(addOns, it).isDirectory) }
        assertTrue(File(addOns, "ForeverGo/Core.lua").isFile)
        assertTrue(File(addOns, "ForeverGo/Beacon.lua").isFile)
        assertTrue(File(addOns, "ForeverGo_Touch/Actions.lua").isFile)
        assertTrue(File(addOns, "ForeverGo_Controller/Controller.lua").isFile)
        // Art travels with the addon: the hub's tabs are .tga files beside the Lua.
        assertTrue(File(addOns, "ForeverGo/Art/tab_app.tga").isFile)
    }

    @Test fun settingsLuaIsWrittenForTheSession() {
        val addOns = addOns()

        WowTouchFiles.writeSettings(context, addOns, touch = true, mode = SessionMode.TOUCH, pads = 0)

        val settings = File(addOns, "ForeverGo/Settings.lua")
        assertTrue(settings.isFile)
        val text = settings.readText()
        assertTrue(text.contains("ForeverGoAppSettings = {"))
        assertTrue(text.contains("touch = true"))
        assertTrue(text.contains("v = 4,"))
        assertTrue(text.contains("session = { v = \"touch\""))
    }

    @Test fun theLaunchWritesAWTFBesideTheFlavor() {
        val flavor = Files.createTempDirectory("forever").toFile()
        val addOns = File(flavor, "Interface/AddOns").apply { mkdirs() }

        assertEquals(File(flavor, "WTF"), WowTouchFiles.wtfDir(addOns))
    }

    /** Our CVar lines replace the old ones and every other line of Config.wtf stays as it was. */
    @Test fun cvarOverrideKeepsTheRestOfConfigWtf() {
        val wtf = Files.createTempDirectory("wtf").toFile()
        val config = File(wtf, "Config.wtf").apply {
            writeText("SET locale \"enUS\"\nSET maxFPS \"60\"\nSET nameplateSize \"3\"\nSET portal \"EU\"\n")
        }
        val wanted = mapOf("maxFPSBk" to "8", "nameplateSize" to "2", "GamePadEnable" to "1")

        TouchCVars.override(wtf, wanted, emptyMap())

        val lines = config.readLines()
        assertEquals("SET locale \"enUS\"", lines[0])
        assertEquals("SET maxFPS \"60\"", lines[1])
        assertEquals("SET portal \"EU\"", lines[2])
        assertFalse("the old size is gone", lines.any { it == "SET nameplateSize \"3\"" })
        assertEquals("SET nameplateSize \"2\"", lines.first { it.startsWith("SET nameplateSize") })
        assertEquals("SET maxFPSBk \"8\"", lines.first { it.startsWith("SET maxFPSBk") })
        assertEquals("SET GamePadEnable \"1\"", lines.first { it.startsWith("SET GamePadEnable") })
    }

    @Test fun heartbeatKeepsOnlyItsOwnLineFresh() {
        val dir = Files.createTempDirectory("hb").toFile()
        val settings = File(dir, "Settings.lua").apply {
            writeText("ForeverGoAppSettings = {\n\tv = 4,\n\theartbeat = 1,\n\ttouch = true,\n}\n")
        }

        TouchHeartbeat.beat(settings, 900)

        assertEquals("ForeverGoAppSettings = {\n\tv = 4,\n\theartbeat = 900,\n\ttouch = true,\n}\n", settings.readText())
    }
}
