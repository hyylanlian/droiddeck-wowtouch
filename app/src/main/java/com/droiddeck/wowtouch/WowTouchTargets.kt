package com.droiddeck.wowtouch

import android.content.Context
import android.util.Log
import com.droiddeck.launcher.runtime.BattleNet
import com.droiddeck.launcher.runtime.WowAddons
import java.io.File

/**
 * Which WoW clients this session touches, by their `Interface/AddOns` folder. Empty for every other program: the overlay is
 * only built when a client is found, so nothing changes for anything else the launcher starts.
 */
object WowTouchTargets {
    private const val TAG = "WowTouchTargets"
    /** Same shape the chat box recognises: the client's own executable, retail or classic or Forever. */
    private val EXE = Regex("wow[\\w-]*\\.exe", RegexOption.IGNORE_CASE)

    /** Every flavor folder a WoW install can carry; [_forever_] is the Forever client this overlay is built for. */
    val FLAVORS = listOf("_retail_", "_forever_", "_classic_", "_classic_era_", "_anniversary_")

    /** The AddOns folders directly in [dir] or in one of its flavor folders, canonical, so the same client dedupes. */
    fun addOnsIn(dir: File): List<File> =
        (listOf(dir) + FLAVORS.map { File(dir, it) })
            .map { File(it, "Interface/AddOns") }
            .filter(File::isDirectory)
            .mapNotNull { runCatching { it.canonicalFile }.getOrNull() }

    /**
     * AddOns folders of a WoW executable started by its own path: the executable's folder and up to [LEVELS] parents, so an
     * install laid out `…/World of Warcraft/_forever_/Wow.exe` and one laid out `…/Wow.exe` both resolve. Pure; empty for a
     * path that is not a WoW executable.
     */
    fun resolve(program: String?): List<File> {
        val exe = program?.let(::File) ?: return emptyList()
        if (!EXE.matches(exe.name)) return emptyList()

        val out = LinkedHashSet<File>()
        var dir = exe.parentFile
        var level = 0
        while (dir != null && level <= LEVELS) {
            out += addOnsIn(dir)
            dir = dir.parentFile
            level++
        }
        return out.toList()
    }

    /**
     * The running session's WoW clients. [program] is the launcher (`BattleNet.PROGRAM`, or the client's own path for an added
     * game) and [args] its arguments, where Battle.net names the product it was asked to launch. Never throws; empty when the
     * session is not WoW.
     */
    fun resolve(context: Context, program: String?, args: List<String>): List<File> {
        val out = LinkedHashSet(resolve(program))
        val title = titleOf(program, args)
        if (title != null) {
            val folders = runCatching { BattleNet.games(context) }.getOrElse {
                Log.w(TAG, "Battle.net installs unreadable", it)
                emptyList()
            }.filter { it.code == title.code }.map { it.folder }
            for (folder in folders) {
                runCatching { WowAddons.targets(title, folder) }.getOrElse {
                    Log.w(TAG, "no AddOns under $folder", it)
                    emptyList()
                }.forEach { out += it.addOns }
            }
        }
        // A launcher session carries no client of its own — Battle.net starts the game itself and the launch arguments may
        // name nothing at all — so whenever nothing was found, the installs on disk are what can still appear. The beacon
        // decides when one has, and a session that really is not WoW finds nothing here.
        if (out.isEmpty()) out += launcherClients(context)
        return out.toList()
    }

    /**
     * Every WoW client installed under the Battle.net prefix, on whatever drive it was put on. The launcher's own install
     * list answers first, since Battle.net writes the folder it really used (`D:\World of Warcraft` is a normal choice);
     * the usual spots on every mapped drive and a bounded walk of C: then find a client the list does not carry. Never throws.
     */
    fun launcherClients(context: Context): List<File> {
        val found = LinkedHashSet<File>()
        val stores = File(com.droiddeck.launcher.runtime.LinuxRuntime.rootDir(context), STORE_GAMES)
        Diag.i(TAG, "probe prefix=${BattleNet.prefix(context)} stores=$stores drives=${driveLetters(context)}")
        runCatching {
            val installs = BattleNet.games(context).filter { it.title.flavor != null }
            Diag.i(TAG, "Battle.net lists ${installs.size} WoW installs: ${installs.joinToString { "${it.title.code}=${it.folder}" }}")
            installs.forEach { found += addOnsIn(it.folder) }
        }.onFailure { Log.w(TAG, "Battle.net installs unreadable", it) }
        for (letter in driveLetters(context)) {
            for (folder in INSTALL_FOLDERS) {
                val windowsPath = if (folder.isEmpty()) "$letter:\\World of Warcraft" else "$letter:\\$folder\\World of Warcraft"
                val dir = runCatching { BattleNet.hostFolder(context, windowsPath) }.getOrNull() ?: continue
                found += addOnsIn(dir)
            }
        }
        runCatching { walk(File(BattleNet.prefix(context), "pfx/drive_c"), 0, found) }
            .onFailure { Log.w(TAG, "prefix walk failed", it) }
        // The stores put their installs in the guest's own tree (`Z:\root\Games\Stores\…`), which no drive walk reaches.
        runCatching { walk(stores, 0, found) }
            .onFailure { Log.w(TAG, "store games walk failed", it) }
        // A client installed on the phone's own storage (`/sdcard/WoW Forever/_forever_`) is outside every prefix: the game
        // reads its addons there, so the sync has to reach it too, whatever launcher started it.
        runCatching { externalInstalls(context).forEach { found += it } }
            .onFailure { Log.w(TAG, "external storage probe failed", it) }
        Diag.i(TAG, "probe found ${found.size}: ${found.joinToString { it.path }}")
        return found.toList()
    }

    /**
     * WoW installs on shared storage: the root's own folders (`WoW Forever`, `World of Warcraft`) and their `Games` children,
     * where a client copied out of a container or installed by a standalone app lives. Bounded to two levels; never throws.
     */
    fun externalInstalls(context: Context): List<File> {
        val ext = runCatching { android.os.Environment.getExternalStorageDirectory() }.getOrNull() ?: return emptyList()
        val dirs = LinkedHashSet<File>()
        dirs += ext
        ext.listFiles().orEmpty().filter { it.isDirectory }.forEach { dirs += it }
        dirs.toList().forEach { dir -> File(dir, "Games").takeIf { it.isDirectory }?.let { dirs += it } }
        val out = LinkedHashSet<File>()
        dirs.forEach { out += addOnsIn(it) }
        return out.toList()
    }

    /** Drives the prefix maps, as lower-case letters; `z:` is the runtime root, so it is only ever probed, never walked. */
    internal fun driveLetters(context: Context): List<String> =
        File(BattleNet.prefix(context), "pfx/dosdevices").listFiles().orEmpty()
            .mapNotNull { file -> file.name.takeIf { it.length == 2 && it[1] == ':' }?.take(1)?.lowercase() }
            .distinct()
            .sorted()

    /** Adds the AddOns folders under [dir], down to [WALK_DEPTH]; a client's own folder is not searched deeper. */
    private fun walk(dir: File, depth: Int, into: MutableSet<File>) {
        if (!dir.isDirectory || depth > WALK_DEPTH) return
        val here = addOnsIn(dir)
        if (here.isNotEmpty()) {
            into += here
            return
        }
        dir.listFiles().orEmpty().filter { it.isDirectory && !it.name.equals("windows", ignoreCase = true) }
            .forEach { walk(it, depth + 1, into) }
    }

    /** The Battle.net title the session launches, from `launch <code>` in [args]; null when [program] is not its launcher. */
    fun titleOf(program: String?, args: List<String>): BattleNet.Title? {
        if (program == com.droiddeck.launcher.session.NoSteamLaunch.PROTON_RUN) {
            val at = args.indexOf("--app")
            val app = args.getOrNull(at + 1)?.toIntOrNull()?.takeIf { at >= 0 } ?: return null
            return BattleNet.TITLES.firstOrNull { it.steam == app }?.takeIf { it.flavor != null }
        }
        if (program != BattleNet.PROGRAM) return null
        val at = args.indexOf("launch")
        val code = args.getOrNull(at + 1)?.takeIf { at >= 0 } ?: return null
        val title = BattleNet.TITLES.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: return null
        return title.takeIf { it.flavor != null }
    }

    private const val LEVELS = 4

    /** How deep the prefix walk looks for a client folder: `drive_c/Program Files (x86)/World of Warcraft`. */
    private const val WALK_DEPTH = 3

    /** Where Battle.net puts a client when its default is taken: the drive root, then the folders it usually picks. */
    private val INSTALL_FOLDERS = listOf("", "Program Files", "Program Files (x86)", "Games", "Battle.net", "Blizzard")

    /**
     * The stores' own tree, under the runtime root: `Z:\root\Games\Stores\<store>\<game>`, which is where DroidDeck's store
     * installs land (the reported default for World of Warcraft is `Z:\root\Games\Stores\Battle.net\World of Warcraft`).
     */
    private const val STORE_GAMES = "root/Games/Stores"
}
