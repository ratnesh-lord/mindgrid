package com.mindgrid.engine.pattern

import com.mindgrid.engine.core.Codec
import com.mindgrid.engine.core.Difficulty
import com.mindgrid.engine.core.Fingerprint
import com.mindgrid.engine.core.GameRules
import com.mindgrid.engine.core.Hint
import com.mindgrid.engine.core.LevelSpec
import com.mindgrid.engine.core.PuzzleEngine
import com.mindgrid.engine.core.PuzzleInfo
import com.mindgrid.engine.core.Rng
import com.mindgrid.engine.core.Variant

/**
 * Pattern Logic. Two kinds of question:
 *  - Matrix: a 3×3 grid of figures follows rules along its rows (shape, colour, count, fill, rotation);
 *    pick the figure that completes the bottom-right cell.
 *  - Sequence: pick the next number of a sequence.
 * Generation checks every rule family that could explain the visible cells: a question is only used when all
 * of them agree on a single answer, and every wrong option breaks at least one rule.
 */
data class Figure(val shape: Int, val count: Int, val color: Int, val fill: Int, val rotation: Int)

enum class Attr(val label: String) { SHAPE("shape"), COUNT("count"), COLOR("colour"), FILL("fill"), ROTATION("rotation") }

enum class RuleKind { CONSTANT, ROW_CONSTANT, PROGRESSION, DISTRIBUTE, ARITHMETIC }

class PatternPuzzle(
    val kind: String,
    /** Matrix cells, row-major; the last one is the question. Empty for sequences. */
    val cells: List<Figure>,
    /** Sequence terms shown to the player. Empty for matrices. */
    val terms: List<Long>,
    val figureOptions: List<Figure>,
    val numberOptions: List<Long>,
    val answer: Int,
    /** One sentence per rule, used for hints and the explanation after solving. */
    val explanation: List<String>,
    val lives: Int,
    val difficulty: Difficulty,
    val rating: Int,
) {
    val optionCount get() = if (kind == "matrix") figureOptions.size else numberOptions.size
}

object PatternGenerator {
    val SHAPES = listOf("circle", "square", "triangle", "diamond", "hexagon", "star")
    val COLORS = listOf("violet", "teal", "amber", "coral", "blue")
    val FILLS = listOf("solid", "outline", "striped")
    private val RANGE = mapOf(Attr.SHAPE to 6, Attr.COUNT to 4, Attr.COLOR to 5, Attr.FILL to 3, Attr.ROTATION to 4)
    // Value v of COUNT means v + 1 copies.

    fun generate(tier: Difficulty, variant: String, rng: Rng): PatternPuzzle {
        val kind = when (variant) {
            "matrix", "sequence" -> variant
            else -> if (rng.chance(0.62)) "matrix" else "sequence"
        }
        return if (kind == "matrix") matrix(tier, rng) else sequence(tier, rng)
    }

    // ---------- Matrix ----------

    private fun matrix(tier: Difficulty, rng: Rng): PatternPuzzle {
        val varying = when (tier) {
            Difficulty.BEGINNER -> 1
            Difficulty.EASY -> rng.between(1, 2)
            Difficulty.NORMAL -> 2
            Difficulty.MEDIUM -> rng.between(2, 3)
            Difficulty.HARD -> 3
            Difficulty.EXPERT -> rng.between(3, 4)
            Difficulty.MASTER -> rng.between(3, 4)
            // Five varying attributes would need rotation and shape to change together, which reads badly.
            Difficulty.INSANE -> 4
        }
        val options = when {
            tier <= Difficulty.EASY -> 4
            tier <= Difficulty.HARD -> 6
            else -> 8
        }
        val kinds = buildList {
            if (tier != Difficulty.INSANE) add(RuleKind.ROW_CONSTANT)
            add(RuleKind.PROGRESSION)
            if (tier >= Difficulty.NORMAL) add(RuleKind.DISTRIBUTE)
            if (tier >= Difficulty.HARD) add(RuleKind.ARITHMETIC)
        }
        repeat(200) {
            val attrs = rng.shuffled(Attr.entries.toList()).take(varying).toSet()
            // Rotation only reads clearly on a single non-round shape.
            if (Attr.ROTATION in attrs && Attr.SHAPE in attrs) return@repeat
            val grid = Array(9) { IntArray(5) }
            val explanation = ArrayList<String>()
            val base = Attr.entries.associateWith { a -> rng.nextInt(RANGE.getValue(a)) }.toMutableMap()
            if (Attr.ROTATION in attrs || base[Attr.ROTATION] != 0) {
                base[Attr.SHAPE] = rng.pick(listOf(2, 5)) // triangle or star show rotation
            }
            for (a in Attr.entries) {
                val values: IntArray = if (a !in attrs) IntArray(9) { base.getValue(a) } else {
                    val allowed = kinds.filter { it != RuleKind.ARITHMETIC || a == Attr.COUNT }
                    val kind = rng.pick(allowed)
                    explanation += describe(a, kind)
                    fill(a, kind, rng) ?: return@repeat
                }
                for (i in 0 until 9) grid[i][a.ordinal] = values[i]
            }
            // Rotation only appears when it is one of the rules (always on a triangle or star).
            if (Attr.ROTATION !in attrs) for (i in 0 until 9) grid[i][Attr.ROTATION.ordinal] = 0
            val figures = grid.map { Figure(it[0], it[1], it[2], it[3], it[4]) }
            // Every attribute must have exactly one answer under every rule family that fits.
            val predicted = Attr.entries.map { a -> predictions(IntArray(9) { grid[it][a.ordinal] }, a) }
            if (predicted.any { it.size != 1 }) return@repeat
            if (predicted.zip(Attr.entries).any { (set, a) -> set.first() != grid[8][a.ordinal] }) return@repeat
            if (figures.toSet().size < 3) return@repeat
            val answer = figures[8]
            val distractors = LinkedHashSet<Figure>()
            var guard = 0
            while (distractors.size < options - 1 && guard++ < 400) {
                // Mostly change one attribute (prefer the varying ones), sometimes two.
                val changes = if (rng.chance(0.25)) 2 else 1
                var f = answer
                repeat(changes) {
                    val a = if (rng.chance(0.75) && attrs.isNotEmpty()) rng.pick(attrs.toList()) else rng.pick(Attr.entries.toList())
                    if (a == Attr.ROTATION && Attr.ROTATION !in attrs) return@repeat
                    f = with(f, a, rng.nextInt(RANGE.getValue(a)))
                }
                if (f != answer) distractors += f
            }
            if (distractors.size < options - 1) return@repeat
            val all = (distractors.toList() + answer).let { rng.shuffled(it) }
            val rating = (12 * varying + 4 * options - 10 + 3 * explanation.count { it.contains("each row") || it.contains("adds") }).coerceIn(1, 100)
            return PatternPuzzle("matrix", figures, emptyList(), all, emptyList(), all.indexOf(answer), explanation, if (options <= 4) 2 else 3, tier, rating)
        }
        return sequence(tier, rng)
    }

    private fun with(f: Figure, a: Attr, v: Int) = when (a) {
        Attr.SHAPE -> f.copy(shape = v)
        Attr.COUNT -> f.copy(count = v)
        Attr.COLOR -> f.copy(color = v)
        Attr.FILL -> f.copy(fill = v)
        Attr.ROTATION -> f.copy(rotation = v)
    }

    private fun fill(a: Attr, kind: RuleKind, rng: Rng): IntArray? {
        val range = RANGE.getValue(a)
        val out = IntArray(9)
        when (kind) {
            RuleKind.ROW_CONSTANT -> {
                val vals = rng.shuffled((0 until range).toList()).take(3)
                if (vals.size < 3) return null
                for (r in 0 until 3) for (c in 0 until 3) out[r * 3 + c] = vals[r]
            }
            RuleKind.PROGRESSION -> {
                if (range < 3) return null
                val d = if (rng.nextBoolean()) 1 else -1
                for (r in 0 until 3) {
                    val start = if (d > 0) rng.nextInt(range - 2) else rng.between(2, range - 1)
                    for (c in 0 until 3) out[r * 3 + c] = start + d * c
                }
            }
            RuleKind.DISTRIBUTE -> {
                val vals = rng.shuffled((0 until range).toList()).take(3)
                if (vals.size < 3) return null
                val shift = if (rng.nextBoolean()) 1 else 2
                for (r in 0 until 3) for (c in 0 until 3) out[r * 3 + c] = vals[(c + r * shift) % 3]
            }
            RuleKind.ARITHMETIC -> {
                // count value v means v + 1 items: items(col3) = items(col1) + items(col2).
                val combos = listOf(1 to 1, 1 to 2, 2 to 1, 1 to 3, 3 to 1, 2 to 2)
                for (r in 0 until 3) {
                    val (x, y) = rng.pick(combos)
                    out[r * 3] = x - 1
                    out[r * 3 + 1] = y - 1
                    out[r * 3 + 2] = x + y - 1
                }
            }
            RuleKind.CONSTANT -> out.fill(rng.nextInt(range))
        }
        return out
    }

    private fun describe(a: Attr, kind: RuleKind): String = when (kind) {
        RuleKind.ROW_CONSTANT -> "The ${a.label} stays the same along each row."
        RuleKind.PROGRESSION -> when (a) {
            Attr.COUNT -> "The number of figures changes by one from left to right in each row."
            Attr.ROTATION -> "Each figure turns 45° further than the one before it in each row."
            else -> "The ${a.label} steps through a fixed order from left to right in each row."
        }
        RuleKind.DISTRIBUTE -> "Each row uses the same three ${a.label}s, each exactly once."
        RuleKind.ARITHMETIC -> "In each row, the third cell's count adds the first two."
        RuleKind.CONSTANT -> "The ${a.label} never changes."
    }

    /** All values for the last cell predicted by rule families that fit the eight visible cells. */
    fun predictions(v: IntArray, a: Attr): Set<Int> {
        val range = RANGE.getValue(a)
        val out = HashSet<Int>()
        fun row(r: Int) = intArrayOf(v[r * 3], v[r * 3 + 1], v[r * 3 + 2])
        // Constant everywhere.
        if ((0 until 8).all { v[it] == v[0] }) out += v[0]
        // Constant per row.
        if ((0..1).all { r -> row(r).all { it == row(r)[0] } } && v[6] == v[7]) out += v[6]
        // Constant per column.
        if ((0..2).all { c -> v[c] == v[3 + c] } && v[0] == v[6] && v[1] == v[7]) out += v[2]
        // Progressions along rows (same step in every row).
        for (d in listOf(-1, 1)) {
            if ((0..1).all { r -> row(r)[1] - row(r)[0] == d && row(r)[2] - row(r)[1] == d } && v[7] - v[6] == d) {
                val p = v[7] + d
                if (p in 0 until range) out += p
            }
        }
        // Progressions down columns.
        for (d in listOf(-1, 1)) {
            if ((0..2).all { c -> v[3 + c] - v[c] == d } && v[6] - v[3] == d && v[7] - v[4] == d) {
                val p = v[5] + d
                if (p in 0 until range) out += p
            }
        }
        // Each row is a permutation of the same three values.
        val s0 = row(0).toSet()
        if (s0.size == 3 && row(1).toSet() == s0 && v[6] in s0 && v[7] in s0 && v[6] != v[7]) out += (s0 - setOf(v[6], v[7])).first()
        // Each column is a permutation of the same three values.
        val c0 = setOf(v[0], v[3], v[6])
        if (c0.size == 3 && setOf(v[1], v[4], v[7]) == c0 && v[2] in c0 && v[5] in c0 && v[2] != v[5]) out += (c0 - setOf(v[2], v[5])).first()
        // Count arithmetic along rows (items = value + 1).
        if (a == Attr.COUNT && (0..1).all { r -> row(r)[2] + 1 == (row(r)[0] + 1) + (row(r)[1] + 1) }) {
            val p = v[6] + v[7] + 1
            if (p in 0 until range) out += p
        }
        return out
    }

    // ---------- Sequence ----------

    private class Family(val name: String, val explain: String, val fit: (List<Long>) -> Long?)

    private val families: List<Family> = listOf(
        Family("arithmetic", "Each term adds the same amount.") { t ->
            val d = t[1] - t[0]
            if ((1 until t.size).all { t[it] - t[it - 1] == d }) t.last() + d else null
        },
        Family("geometric", "Each term is multiplied by the same number.") { t ->
            if (t[0] == 0L || t.any { it == 0L } || t[1] % t[0] != 0L) null else {
                val r = t[1] / t[0]
                if (r !in -9..9 || r == 1L || r == 0L) null
                else if ((1 until t.size).all { t[it] == t[it - 1] * r }) t.last() * r else null
            }
        },
        Family("second-order", "The differences between terms grow by the same amount each time.") { t ->
            val d = (1 until t.size).map { t[it] - t[it - 1] }
            val e = d[1] - d[0]
            if (e != 0L && (1 until d.size).all { d[it] - d[it - 1] == e }) t.last() + d.last() + e else null
        },
        Family("fibonacci", "Each term is the sum of the two before it.") { t ->
            if ((2 until t.size).all { t[it] == t[it - 1] + t[it - 2] }) t[t.size - 1] + t[t.size - 2] else null
        },
        Family("alternating", "Two sequences take turns, each adding its own amount.") { t ->
            if (t.size < 5) null else {
                val dEven = t[2] - t[0]
                val dOdd = t[3] - t[1]
                val ok = (2 until t.size).all { t[it] - t[it - 2] == if (it % 2 == 0) dEven else dOdd }
                if (ok && dEven != dOdd) t[t.size - 2] + (if (t.size % 2 == 0) dEven else dOdd) else null
            }
        },
        Family("double-plus", "Each term doubles the previous one and adds the same number.") { t ->
            val c = t[1] - 2 * t[0]
            if (c != 0L && (1 until t.size).all { t[it] == 2 * t[it - 1] + c }) 2 * t.last() + c else null
        },
        Family("squares", "The terms are consecutive square numbers shifted by a constant.") { t ->
            var found: Long? = null
            for (s in 0 until 40) {
                val c = t[0] - s.toLong() * s
                if (t.indices.all { k -> t[k] == (s + k).toLong() * (s + k) + c }) {
                    found = (s + t.size).toLong() * (s + t.size) + c
                    break
                }
            }
            found
        },
    )

    private fun sequence(tier: Difficulty, rng: Rng): PatternPuzzle {
        val allowed = when (tier) {
            Difficulty.BEGINNER -> listOf("arithmetic")
            Difficulty.EASY -> listOf("arithmetic", "geometric")
            Difficulty.NORMAL -> listOf("arithmetic", "geometric", "squares")
            Difficulty.MEDIUM -> listOf("geometric", "squares", "second-order")
            Difficulty.HARD -> listOf("squares", "second-order", "fibonacci")
            Difficulty.EXPERT -> listOf("second-order", "fibonacci", "alternating")
            Difficulty.MASTER -> listOf("fibonacci", "alternating", "double-plus")
            Difficulty.INSANE -> listOf("alternating", "double-plus", "second-order")
        }
        val options = if (tier <= Difficulty.EASY) 4 else 6
        repeat(200) {
            val name = rng.pick(allowed)
            val length = if (name == "alternating") 6 else 5
            val terms = make(name, length, rng) ?: return@repeat
            if (terms.any { kotlin.math.abs(it) > 99_999 }) return@repeat
            val shown = terms.dropLast(1)
            val answer = terms.last()
            val predictions = families.mapNotNull { f -> f.fit(shown)?.let { f to it } }
            if (predictions.map { it.second }.toSet() != setOf(answer)) return@repeat
            val distractors = LinkedHashSet<Long>()
            val spread = maxOf(2L, kotlin.math.abs(answer - shown.last()) / 3)
            var guard = 0
            while (distractors.size < options - 1 && guard++ < 200) {
                val delta = rng.between(1, maxOf(2, spread.toInt())) * if (rng.nextBoolean()) 1 else -1
                val candidate = when (rng.nextInt(4)) {
                    0 -> answer + delta
                    1 -> shown.last() + (shown.last() - shown[shown.size - 2]) // "same step" trap
                    2 -> answer + 2L * delta
                    else -> answer - delta
                }
                if (candidate != answer) distractors += candidate
            }
            if (distractors.size < options - 1) return@repeat
            val all = rng.shuffled(distractors.toList() + answer)
            val explain = predictions.first { it.second == answer }.first.explain
            val rating = (8 + 9 * allowed.indexOf(name) + 6 * tier.ordinal + options).coerceIn(1, 100)
            return PatternPuzzle("sequence", emptyList(), shown, emptyList(), all, all.indexOf(answer), listOf(explain), if (options <= 4) 2 else 3, tier, rating)
        }
        // Fallback: a plain arithmetic sequence (unique by construction).
        val shown = listOf(2L, 4, 6, 8, 10)
        val all = listOf(12L, 11, 14, 13)
        return PatternPuzzle("sequence", emptyList(), shown, emptyList(), all, 0, listOf("Each term adds 2."), 2, tier, 5)
    }

    private fun make(name: String, length: Int, rng: Rng): List<Long>? {
        val out = ArrayList<Long>()
        when (name) {
            "arithmetic" -> {
                val a = rng.between(1, 30).toLong()
                val d = rng.between(2, 12).toLong() * if (rng.chance(0.2)) -1 else 1
                repeat(length) { out += a + d * it }
            }
            "geometric" -> {
                val a = rng.between(1, 6).toLong()
                val r = rng.between(2, 3).toLong()
                repeat(length) { out += a * pow(r, it) }
            }
            "squares" -> {
                val s = rng.between(1, 9)
                val c = rng.between(-5, 10).toLong()
                repeat(length) { out += (s + it).toLong() * (s + it) + c }
            }
            "second-order" -> {
                var x = rng.between(1, 20).toLong()
                var d = rng.between(1, 5).toLong()
                val e = rng.between(1, 4).toLong()
                repeat(length) {
                    out += x
                    x += d
                    d += e
                }
            }
            "fibonacci" -> {
                var a = rng.between(1, 6).toLong()
                var b = rng.between(a.toInt(), 9).toLong()
                repeat(length) {
                    out += a
                    val n = a + b
                    a = b
                    b = n
                }
            }
            "alternating" -> {
                val a = rng.between(1, 20).toLong()
                val b = rng.between(30, 60).toLong()
                val da = rng.between(2, 6).toLong()
                val db = -rng.between(1, 5).toLong()
                repeat(length) { k -> out += if (k % 2 == 0) a + da * (k / 2) else b + db * (k / 2) }
            }
            "double-plus" -> {
                var x = rng.between(1, 6).toLong()
                val c = rng.pick(listOf(-1, 1, 2, 3)).toLong()
                repeat(length) {
                    out += x
                    x = 2 * x + c
                }
            }
            else -> return null
        }
        return out
    }

    private fun pow(b: Long, e: Int): Long {
        var r = 1L
        repeat(e) { r *= b }
        return r
    }
}

data class PatternState(val wrong: Set<Int> = emptySet(), val chosen: Int = -1, val eliminated: Set<Int> = emptySet())

object PatternRules : GameRules<PatternPuzzle, PatternState> {
    override fun initialState(puzzle: PatternPuzzle) = PatternState()

    fun choose(p: PatternPuzzle, s: PatternState, option: Int): PatternState {
        if (isSolved(p, s) || isFailed(p, s) || option in s.wrong || option in s.eliminated) return s
        return if (option == p.answer) s.copy(chosen = option) else s.copy(wrong = s.wrong + option)
    }

    override fun isSolved(puzzle: PatternPuzzle, state: PatternState) = state.chosen == puzzle.answer
    override fun isFailed(puzzle: PatternPuzzle, state: PatternState) = !isSolved(puzzle, state) && state.wrong.size >= puzzle.lives
    override fun progress(puzzle: PatternPuzzle, state: PatternState) = if (isSolved(puzzle, state)) 1f else 0f
    override fun moves(state: PatternState) = state.wrong.size + if (state.chosen >= 0) 1 else 0
    override fun mistakes(state: PatternState) = state.wrong.size

    /** Explains one rule and removes one wrong option. */
    override fun hint(puzzle: PatternPuzzle, state: PatternState): Hint<PatternState>? {
        if (isSolved(puzzle, state)) return null
        val removable = (0 until puzzle.optionCount).filter { it != puzzle.answer && it !in state.wrong && it !in state.eliminated }
        val rule = puzzle.explanation.getOrElse(state.eliminated.size) { puzzle.explanation.last() }
        if (removable.isEmpty()) return Hint(state.copy(chosen = puzzle.answer), "The answer is highlighted.", listOf(puzzle.answer))
        return Hint(state.copy(eliminated = state.eliminated + removable.first()), rule, listOf(removable.first()))
    }

    override fun encode(state: PatternState) = Codec.encode(
        mapOf("w" to Codec.ints(state.wrong.toIntArray()), "c" to "${state.chosen}", "x" to Codec.ints(state.eliminated.toIntArray())),
    )

    override fun decode(puzzle: PatternPuzzle, data: String): PatternState? {
        val f = Codec.decode(data)
        return PatternState(
            (Codec.ints(f["w"]) ?: return null).toSet(),
            f["c"]?.toIntOrNull() ?: -1,
            (Codec.ints(f["x"]) ?: return null).toSet(),
        )
    }
}

class PatternLogicEngine : PuzzleEngine<PatternPuzzle, PatternState> {
    override val modeId = "pattern_logic"
    override val rules = PatternRules
    override val variants = listOf(
        Variant("mixed", "Mixed", "Matrices and number sequences."),
        Variant("matrix", "Matrices", "Complete the 3×3 grid of figures."),
        Variant("sequence", "Sequences", "Find the next number."),
    )

    override fun generate(spec: LevelSpec) = PatternGenerator.generate(spec.difficulty, spec.variant ?: "mixed", Rng(spec.seed))

    override fun info(puzzle: PatternPuzzle) = PuzzleInfo(
        fingerprint = Fingerprint.text("pattern/${puzzle.kind}/${puzzle.cells}/${puzzle.terms}"),
        rating = puzzle.rating,
        sizeLabel = if (puzzle.kind == "matrix") "3×3" else "${puzzle.terms.size} terms",
        variantId = puzzle.kind,
        variantLabel = if (puzzle.kind == "matrix") "Matrix" else "Sequence",
        mechanics = listOf(puzzle.kind),
    )

    override fun verify(puzzle: PatternPuzzle): Boolean {
        if (puzzle.answer !in 0 until puzzle.optionCount) return false
        return if (puzzle.kind == "matrix") {
            val answer = puzzle.figureOptions[puzzle.answer]
            if (puzzle.cells.size != 9 || puzzle.cells[8] != answer) return false
            if (puzzle.figureOptions.toSet().size != puzzle.figureOptions.size) return false
            Attr.entries.all { a ->
                val v = IntArray(9) { i -> value(puzzle.cells[i], a) }
                val pred = PatternGenerator.predictions(v, a)
                pred == setOf(value(answer, a)) &&
                    puzzle.figureOptions.indices.filter { it != puzzle.answer }.all { o -> Attr.entries.any { b -> value(puzzle.figureOptions[o], b) != value(answer, b) } }
            }
        } else {
            puzzle.numberOptions.toSet().size == puzzle.numberOptions.size
        }
    }

    private fun value(f: Figure, a: Attr) = when (a) {
        Attr.SHAPE -> f.shape
        Attr.COUNT -> f.count
        Attr.COLOR -> f.color
        Attr.FILL -> f.fill
        Attr.ROTATION -> f.rotation
    }
}
