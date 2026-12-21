package com.nexus.studio.timeline

import com.nexus.studio.core.common.TimeUs
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** Cómo se adapta la imagen de un clip al lienzo antes de aplicar la escala. */
enum class FitMode(val label: String) { FIT("Ajustar"), FILL("Rellenar"), STRETCH("Estirar") }

/** Cómo se mezcla una capa con las que tiene debajo. */
enum class BlendMode(val label: String) { NORMAL("Normal"), MULTIPLY("Multiplicar"), SCREEN("Trama"), ADD("Sumar") }

/** Parte que se descarta por cada lado, como fracción (0..1) de la imagen original. */
data class Crop(
    val left: Float = 0f,
    val top: Float = 0f,
    val right: Float = 0f,
    val bottom: Float = 0f,
) {
    /** Deja siempre visible al menos un 10 % de la imagen en cada eje. */
    fun sanitized(): Crop {
        val l = left.finiteOr(0f).coerceIn(0f, MAX)
        val t = top.finiteOr(0f).coerceIn(0f, MAX)
        return Crop(l, t, right.finiteOr(0f).coerceIn(0f, MAX - l), bottom.finiteOr(0f).coerceIn(0f, MAX - t))
    }

    companion object {
        const val MAX = 0.9f
        val NONE = Crop()
    }
}

/**
 * Colocación de un clip en el lienzo. No depende de la resolución: la posición
 * es el desplazamiento del centro como fracción del ancho y alto del lienzo
 * (positivo = derecha y abajo) y la rotación va en grados en sentido horario.
 */
data class ClipTransform(
    val positionX: Float = 0f,
    val positionY: Float = 0f,
    val scale: Float = 1f,
    val rotation: Float = 0f,
    val opacity: Float = 1f,
    val fit: FitMode = FitMode.FIT,
    val blend: BlendMode = BlendMode.NORMAL,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val crop: Crop = Crop.NONE,
) {
    /** Devuelve los valores dentro de sus límites; la rotación queda en (-180, 180]. */
    fun sanitized(): ClipTransform {
        var angle = rotation.finiteOr(0f) % 360f
        if (angle > 180f) angle -= 360f
        if (angle <= -180f) angle += 360f
        return copy(
            positionX = positionX.finiteOr(0f).coerceIn(-MAX_OFFSET, MAX_OFFSET),
            positionY = positionY.finiteOr(0f).coerceIn(-MAX_OFFSET, MAX_OFFSET),
            scale = scale.finiteOr(1f).coerceIn(MIN_SCALE, MAX_SCALE),
            rotation = angle,
            opacity = opacity.finiteOr(1f).coerceIn(0f, 1f),
            crop = crop.sanitized(),
        )
    }

    companion object {
        const val MIN_SCALE = 0.05f
        const val MAX_SCALE = 8f
        const val MAX_OFFSET = 1.5f
        val DEFAULT = ClipTransform()
    }
}

private fun Float.finiteOr(fallback: Float): Float = if (isNaN() || isInfinite()) fallback else this

/** Atajos habituales para "imagen dentro de imagen". */
enum class LayoutPreset(val label: String, val x: Float, val y: Float, val scale: Float) {
    FULL("Completo", 0f, 0f, 1f),
    CENTER("Centro", 0f, 0f, 0.5f),
    TOP_LEFT("Arriba izq.", -0.3f, -0.3f, 0.35f),
    TOP_RIGHT("Arriba der.", 0.3f, -0.3f, 0.35f),
    BOTTOM_LEFT("Abajo izq.", -0.3f, 0.3f, 0.35f),
    BOTTOM_RIGHT("Abajo der.", 0.3f, 0.3f, 0.35f);

    fun applyTo(transform: ClipTransform) = transform.copy(positionX = x, positionY = y, scale = scale, rotation = 0f)
}

/**
 * Rectángulo ya colocado en el lienzo, en píxeles (origen arriba a la izquierda).
 * La usan el compositor (para dibujar) y la interfaz (para tocar y arrastrar).
 */
data class LayerPlacement(
    val centerX: Float,
    val centerY: Float,
    val halfWidth: Float,
    val halfHeight: Float,
    val rotation: Float,
) {
    /** Esquinas x,y: arriba-izquierda, arriba-derecha, abajo-izquierda, abajo-derecha. */
    fun corners(): FloatArray {
        val rad = Math.toRadians(rotation.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val out = FloatArray(8)
        val xs = floatArrayOf(-halfWidth, halfWidth, -halfWidth, halfWidth)
        val ys = floatArrayOf(-halfHeight, -halfHeight, halfHeight, halfHeight)
        for (i in 0 until 4) {
            out[i * 2] = centerX + xs[i] * c - ys[i] * s
            out[i * 2 + 1] = centerY + xs[i] * s + ys[i] * c
        }
        return out
    }

    fun contains(x: Float, y: Float): Boolean {
        val rad = Math.toRadians(-rotation.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val dx = x - centerX
        val dy = y - centerY
        return abs(dx * c - dy * s) <= halfWidth && abs(dx * s + dy * c) <= halfHeight
    }

    companion object {
        fun of(
            canvasWidth: Float,
            canvasHeight: Float,
            sourceWidth: Int,
            sourceHeight: Int,
            transform: ClipTransform,
        ): LayerPlacement {
            val t = transform.sanitized()
            val sw = (if (sourceWidth > 0) sourceWidth.toFloat() else canvasWidth) * (1f - t.crop.left - t.crop.right)
            val sh = (if (sourceHeight > 0) sourceHeight.toFloat() else canvasHeight) * (1f - t.crop.top - t.crop.bottom)
            val rx = canvasWidth / sw
            val ry = canvasHeight / sh
            val (w, h) = when (t.fit) {
                FitMode.FIT -> min(rx, ry).let { sw * it to sh * it }
                FitMode.FILL -> max(rx, ry).let { sw * it to sh * it }
                FitMode.STRETCH -> canvasWidth to canvasHeight
            }
            return LayerPlacement(
                centerX = canvasWidth * (0.5f + t.positionX),
                centerY = canvasHeight * (0.5f + t.positionY),
                halfWidth = w * t.scale / 2f,
                halfHeight = h * t.scale / 2f,
                rotation = t.rotation,
            )
        }
    }
}

/** Imanes al manipular una capa con los dedos: centro del lienzo y ángulos rectos. */
object TransformSnapping {
    const val POSITION_THRESHOLD = 0.02f
    const val ANGLE_THRESHOLD = 4f

    fun position(value: Float): Float = if (abs(value) <= POSITION_THRESHOLD) 0f else value

    fun rotation(degrees: Float): Float {
        val nearest = (degrees / 90f).roundToInt() * 90f
        return if (abs(degrees - nearest) <= ANGLE_THRESHOLD) nearest else degrees
    }
}

/** Clips de video visibles en [time], ordenados de abajo hacia arriba (la primera pista es la de arriba). */
fun Timeline.videoLayersAt(time: TimeUs): List<ClipLocation> =
    tracks.asReversed()
        .filter { it.type == TrackType.VIDEO && !it.hidden }
        .mapNotNull { track -> clipAt(track.id, time)?.let { ClipLocation(track, it) } }
