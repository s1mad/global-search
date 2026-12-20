package com.simad.global_search.data.files

internal class FolderTraversal {
    private val children = mutableMapOf<String, List<String>>()
    private val files = mutableSetOf<String>()

    fun includeFile(id: String): Boolean = files.add(id)

    inner class Directories(root: String) {
        private val queue = ArrayDeque<Pair<String, Int>>().apply { add(root to 0) }
        private val discovered = mutableSetOf(root)
        private val pending = mutableListOf<String>()
        private var depth = 0
        private var truncated = false
        var limited = false
            private set

        fun next(): String? {
            while (queue.isNotEmpty()) {
                val (id, level) = queue.removeFirst()
                depth = level
                pending.clear()
                truncated = false
                val cached = children[id] ?: return id
                cached.forEach(::add)
            }
            return null
        }

        fun add(id: String) {
            if (id in discovered) return
            if (depth >= 12 || discovered.size >= 1000) {
                truncated = true
                limited = true
                return
            }
            pending.add(id)
            discovered.add(id)
            queue.add(id to depth + 1)
        }

        fun complete(id: String) {
            if (!truncated) children[id] = pending.toList()
        }
    }
}
