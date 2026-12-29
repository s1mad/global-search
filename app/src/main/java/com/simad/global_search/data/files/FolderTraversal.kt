package com.simad.global_search.data.files

internal class FolderTraversal {
    private val children = mutableMapOf<String, List<Child>>()

    private data class Child(
        val id: String,
        val name: String,
    )

    data class Directory(
        val id: String,
        val depth: Int,
        val path: String,
    )

    private val files = mutableSetOf<String>()

    fun includeFile(id: String): Boolean = files.add(id)

    inner class Directories(
        root: String,
        rootPath: String = root,
    ) {
        private val queue = ArrayDeque<Directory>().apply { add(Directory(root, 0, rootPath)) }
        private val discovered = mutableSetOf(root)
        private val pending = mutableListOf<Child>()
        private var current = queue.first()
        private var truncated = false
        var limited = false
            private set

        fun next(): Directory? {
            while (queue.isNotEmpty()) {
                current = queue.removeFirst()
                pending.clear()
                truncated = false
                val cached = children[current.id] ?: return current
                cached.forEach { add(it.id, it.name) }
            }
            return null
        }

        fun add(
            id: String,
            name: String = id,
        ) {
            if (id in discovered) return
            if (current.depth >= 12 || discovered.size >= 1000) {
                truncated = true
                limited = true
                return
            }
            pending.add(Child(id, name))
            discovered.add(id)
            queue.add(Directory(id, current.depth + 1, "${current.path}/$name"))
        }

        fun complete() {
            if (!truncated) children[current.id] = pending.toList()
        }
    }
}
