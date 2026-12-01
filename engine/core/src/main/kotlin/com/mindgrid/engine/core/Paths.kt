package com.mindgrid.engine.core

/** Path building blocks shared by the path puzzles (Dot Connect, Zip, Number Trail). */
object Paths {

    /** Boustrophedon ("snake") Hamiltonian path that covers a full w×h grid row by row. */
    fun snake(w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        var k = 0
        for (r in 0 until h) {
            if (r % 2 == 0) for (c in 0 until w) out[k++] = r * w + c
            else for (c in w - 1 downTo 0) out[k++] = r * w + c
        }
        return out
    }

    /** Column-major snake. */
    fun snakeVertical(w: Int, h: Int): IntArray {
        val out = IntArray(w * h)
        var k = 0
        for (c in 0 until w) {
            if (c % 2 == 0) for (r in 0 until h) out[k++] = r * w + c
            else for (r in h - 1 downTo 0) out[k++] = r * w + c
        }
        return out
    }

    /**
     * Randomises a Hamiltonian path with "backbite" moves. Each move connects an end of the path to one of
     * its graph neighbours and removes one edge, which always yields another Hamiltonian path of the same
     * node set. [neighbours] must only list nodes that are on the path.
     */
    fun backbite(path: IntArray, neighbours: Array<IntArray>, rng: Rng, moves: Int): IntArray {
        val p = path.copyOf()
        val n = p.size
        if (n < 3) return p
        val pos = IntArray(neighbours.size) { -1 }
        for (i in p.indices) pos[p[i]] = i
        repeat(moves) {
            if (rng.nextBoolean()) {
                val head = p[0]
                val nb = neighbours[head]
                if (nb.isEmpty()) return@repeat
                val q = nb[rng.nextInt(nb.size)]
                val i = pos[q]
                if (i <= 1) return@repeat
                reverse(p, pos, 0, i - 1)
            } else {
                val tail = p[n - 1]
                val nb = neighbours[tail]
                if (nb.isEmpty()) return@repeat
                val q = nb[rng.nextInt(nb.size)]
                val i = pos[q]
                if (i < 0 || i >= n - 2) return@repeat
                reverse(p, pos, i + 1, n - 1)
            }
        }
        return p
    }

    private fun reverse(p: IntArray, pos: IntArray, from: Int, to: Int) {
        var a = from
        var b = to
        while (a < b) {
            val t = p[a]
            p[a] = p[b]
            p[b] = t
            pos[p[a]] = a
            pos[p[b]] = b
            a++
            b--
        }
    }

    /**
     * Searches for a Hamiltonian path through every [active] node with a randomised depth-first search using
     * Warnsdorff's rule (visit the neighbour with the fewest onward options first). Returns null when no path
     * is found within [budget] search steps. Used for irregular board shapes where no simple snake exists.
     */
    fun findHamiltonian(active: BooleanArray, neighbours: Array<IntArray>, rng: Rng, budget: Int = 200_000): IntArray? {
        val nodes = active.indices.filter { active[it] }
        val total = nodes.size
        if (total == 0) return null
        if (total == 1) return intArrayOf(nodes[0])
        // Low-degree nodes must be path ends, so try them first.
        val starts = rng.shuffled(nodes).sortedBy { v -> neighbours[v].count { active[it] } }
        var steps = 0
        val visited = BooleanArray(active.size)
        val path = IntArray(total)
        for (start in starts.take(8)) {
            visited.fill(false)
            path[0] = start
            visited[start] = true
            var stepsLeft = budget / 8
            fun dfs(depth: Int): Boolean {
                if (depth == total) return true
                if (--stepsLeft <= 0) return false
                steps++
                val cur = path[depth - 1]
                val options = neighbours[cur].filter { active[it] && !visited[it] }
                if (options.isEmpty()) return false
                val ordered = rng.shuffled(options).sortedBy { o -> neighbours[o].count { active[it] && !visited[it] } }
                // Dead-end pruning: more than one unvisited node with no unvisited neighbour cannot all be ends.
                for (o in ordered) {
                    visited[o] = true
                    path[depth] = o
                    if (!createsTwoDeadEnds(o, active, visited, neighbours) && dfs(depth + 1)) return true
                    visited[o] = false
                }
                return false
            }
            if (dfs(1)) return path.copyOf()
        }
        return null
    }

    private fun createsTwoDeadEnds(head: Int, active: BooleanArray, visited: BooleanArray, neighbours: Array<IntArray>): Boolean {
        var deadEnds = 0
        for (n in neighbours[head]) {
            if (!active[n] || visited[n]) continue
            var free = 0
            for (m in neighbours[n]) if (active[m] && (!visited[m] || m == head)) free++
            // n can be entered from head and must leave again unless it is the last node.
            if (free <= 1) deadEnds++
        }
        return deadEnds > 1
    }

    /** True when consecutive cells of [path] are neighbours and no cell repeats. */
    fun isSimplePath(path: IntArray, neighbours: Array<IntArray>): Boolean {
        val seen = HashSet<Int>()
        for (i in path.indices) {
            if (!seen.add(path[i])) return false
            if (i > 0 && path[i] !in neighbours[path[i - 1]]) return false
        }
        return true
    }

    /** Number of direction changes along a path on a w-wide grid. */
    fun turns(path: IntArray, w: Int): Int {
        var turns = 0
        for (i in 2 until path.size) {
            val d1 = path[i - 1] - path[i - 2]
            val d2 = path[i] - path[i - 1]
            if (d1 != d2) turns++
        }
        return turns
    }
}
