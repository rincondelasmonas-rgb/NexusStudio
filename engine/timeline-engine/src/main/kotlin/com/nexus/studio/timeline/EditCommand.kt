package com.nexus.studio.timeline

/**
 * Una operación de edición. Es una función pura: recibe una línea de tiempo y
 * devuelve la nueva, sin tocar la original. Las operaciones concretas (dividir,
 * mover, recortar...) llegan en la Fase 3 implementando esta interfaz.
 */
interface EditCommand {
    val label: String
    fun apply(timeline: Timeline): Timeline
}

/**
 * Transacción: varias operaciones que se deshacen y rehacen como una sola.
 */
class CompositeCommand(
    override val label: String,
    private val commands: List<EditCommand>,
) : EditCommand {
    override fun apply(timeline: Timeline): Timeline =
        commands.fold(timeline) { current, command -> command.apply(current) }
}

/** Historial de ediciones con deshacer y rehacer. */
interface EditHistory {
    val timeline: Timeline
    val canUndo: Boolean
    val canRedo: Boolean
    fun execute(command: EditCommand)
    fun undo()
    fun redo()
}

/**
 * Historial lineal basado en instantáneas. Como la línea de tiempo es
 * inmutable, guardar el estado anterior es barato (comparte casi todo) y el
 * deshacer nunca depende de que cada comando sepa revertirse correctamente.
 */
class LinearEditHistory(
    initial: Timeline,
    private val maxDepth: Int = 200,
) : EditHistory {

    private var current: Timeline = initial
    private val undoStack = ArrayDeque<Timeline>()
    private val redoStack = ArrayDeque<Timeline>()

    override val timeline: Timeline get() = current
    override val canUndo: Boolean get() = undoStack.isNotEmpty()
    override val canRedo: Boolean get() = redoStack.isNotEmpty()

    override fun execute(command: EditCommand) {
        val next = command.apply(current)
        if (next == current) return
        undoStack.addLast(current)
        if (undoStack.size > maxDepth) undoStack.removeFirst()
        redoStack.clear()
        current = next
    }

    override fun undo() {
        if (undoStack.isEmpty()) return
        redoStack.addLast(current)
        current = undoStack.removeLast()
    }

    override fun redo() {
        if (redoStack.isEmpty()) return
        undoStack.addLast(current)
        current = redoStack.removeLast()
    }
}
