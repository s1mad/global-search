package com.simad.global_search.data.files

internal class FolderTraversal {
    private val roots = mutableSetOf<String>()
    private val files = mutableSetOf<String>()

    fun registerRoot(id: String): Boolean = roots.add(id)

    fun includeFile(id: String): Boolean = files.add(id)

    inner class Directories(root: String) {
        private val queue = ArrayDeque<Pair<String, Int>>().apply { add(root to 0) }
        private val discovered = mutableSetOf(root)
        private var depth = 0
        var limited = false
            private set

        fun next(): String? {
            val (id, level) = queue.removeFirstOrNull() ?: return null
            depth = level
            return id
        }

        fun add(id: String) {
            if (id in roots || id in discovered) return
            if (depth >= 12 || discovered.size >= 1000) {
                limited = true
                return
            }
            discovered.add(id)
            queue.add(id to depth + 1)
        }
    }
}
