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

    /** The AddOns folders directly in [dir] or in one of its flavor folders. */
    fun addOnsIn(dir: File): List<File> =
        (listOf(dir) + FLAVORS.map { File(dir, it) })
            .map { File(it, "Interface/AddOns") }
            .filter(File::isDirectory)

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
        val title = titleOf(program, args) ?: return out.toList()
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
        return out.toList()
    }

    /**
     * Whether this session is a WoW one at all, without touching the disk's Battle.net bookkeeping: a Battle.net launch of a
     * WoW product, or a client started by its own path. Cheap enough for the drawer to ask on every recomposition.
     */
    fun launched(program: String?, args: List<String>): Boolean = titleOf(program, args) != null || resolve(program).isNotEmpty()

    /** The Battle.net title the session launches, from `launch <code>` in [args]; null when [program] is not its launcher. */
    fun titleOf(program: String?, args: List<String>): BattleNet.Title? {
        if (program != BattleNet.PROGRAM) return null
        val at = args.indexOf("launch")
        val code = args.getOrNull(at + 1)?.takeIf { at >= 0 } ?: return null
        val title = BattleNet.TITLES.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: return null
        return title.takeIf { it.flavor != null }
    }

    private const val LEVELS = 4
}
