package com.mangacn.app

import android.content.Context
import java.io.File

data class Project(val id: String, val dir: File, val title: String, val pageCount: Int) {
    val pages: List<File> get() = Store.pageFiles(dir)
}

object Store {
    fun root(ctx: Context): File = File(ctx.filesDir, "projects").apply { mkdirs() }

    fun pageFiles(dir: File): List<File> =
        dir.listFiles { f -> f.name.startsWith("p_") }?.sortedBy { it.name } ?: emptyList()

    fun load(dir: File): Project? {
        val n = pageFiles(dir).size
        if (n == 0) return null
        val t = File(dir, "title.txt").takeIf { it.exists() }?.readText() ?: dir.name
        return Project(dir.name, dir, t, n)
    }

    fun list(ctx: Context): List<Project> =
        root(ctx).listFiles()?.filter { it.isDirectory }
            ?.mapNotNull { load(it) }
            ?.sortedByDescending { it.id } ?: emptyList()

    fun delete(p: Project) {
        p.dir.deleteRecursively()
    }
}
