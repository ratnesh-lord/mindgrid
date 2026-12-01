package com.mindgrid.engine.core

/** Undo/redo stacks of immutable states. */
class History<S>(private val limit: Int = 1000) {
    private val undoStack = ArrayDeque<S>()
    private val redoStack = ArrayDeque<S>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    /** Records [previous] before a new state replaces it. Clears redo. */
    fun push(previous: S) {
        undoStack.addLast(previous)
        if (undoStack.size > limit) undoStack.removeFirst()
        redoStack.clear()
    }

    fun undo(current: S): S? {
        val prev = undoStack.removeLastOrNull() ?: return null
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: S): S? {
        val next = redoStack.removeLastOrNull() ?: return null
        undoStack.addLast(current)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
