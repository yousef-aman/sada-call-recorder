package app.sada.ui.list

import kotlin.math.PI
import kotlin.math.sin

object EchoRings {
    const val COUNT = 3
    const val MAX_ALPHA = 0.35f
    private const val STAGGER = 0.15f
    private const val SPAN = 0.55f

    private fun local(progress: Float, index: Int): Float = ((progress - index * STAGGER) / SPAN).coerceIn(0f, 1f)

    // Fraction of the maximum radius, easing out
    fun radius(progress: Float, index: Int): Float {
        val t = local(progress, index)
        return 1 - (1 - t) * (1 - t)
    }

    fun alpha(progress: Float, index: Int): Float = MAX_ALPHA * sin(PI * local(progress, index)).toFloat()
}
