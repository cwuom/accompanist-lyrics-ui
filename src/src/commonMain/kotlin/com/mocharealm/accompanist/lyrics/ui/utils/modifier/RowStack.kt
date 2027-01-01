package com.mocharealm.accompanist.lyrics.ui.utils.modifier

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector2D
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.VectorConverter
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * Keeps the rows of a list apart while each of them follows the list with a spring of its own.
 *
 * Rows far from the sung line follow more slowly. When lines change faster than the springs come to
 * rest, or a row is still shrinking, one row would be drawn on top of another. The sung row stays
 * where its spring puts it; the rows above it may not reach below its top, those below not above its end.
 */
class RowStack {
    internal class Row {
        private var position: Animatable<IntOffset, AnimationVector2D>? = null

        /** Height the row is drawn with, which differs from its final height while it grows or shrinks */
        var height by mutableIntStateOf(0)

        val isMoving: Boolean get() = position?.let { it.isRunning || it.value != it.targetValue } ?: false
        val offset: IntOffset? get() = position?.value

        fun moveTo(target: IntOffset, scope: CoroutineScope, spec: FiniteAnimationSpec<IntOffset>): IntOffset {
            val animatable = position ?: Animatable(target, IntOffset.VectorConverter).also { position = it }
            if (animatable.targetValue != target) {
                scope.launch(start = CoroutineStart.UNDISPATCHED) { animatable.animateTo(target, spec) }
            }
            return animatable.value
        }
    }

    private val rows = HashMap<Int, Row>()

    internal fun add(index: Int): Row = Row().also { rows[index] = it }

    internal fun remove(index: Int, row: Row) {
        if (rows[index] === row) rows.remove(index)
    }

    internal fun isMoving(): Boolean = rows.values.any { it.isMoving }

    /** Where the row [index] is drawn. [squeeze] is how far the empty edges of two rows may overlap */
    internal fun topOf(index: Int, focusIndex: Int, squeeze: Int): Int? = resolveRowTop(
        index = index,
        focusIndex = focusIndex,
        squeeze = squeeze,
        topOf = { rows[it]?.offset?.y },
        heightOf = { rows[it]?.height ?: 0 }
    )
}

/** Walks from the sung row to [index] and moves every row that would cover the one before it */
internal fun resolveRowTop(
    index: Int,
    focusIndex: Int,
    squeeze: Int,
    topOf: (Int) -> Int?,
    heightOf: (Int) -> Int
): Int? {
    val isAbove = index < focusIndex
    // The edge that the next row may not cross: the top of the last one on the way up, its end on the way down
    var edge: Int? = null
    var resolved: Int? = null
    for (row in if (isAbove) focusIndex downTo index else focusIndex..index) {
        // Rows that are not on screen do not hold the others
        val own = topOf(row)
        val height = heightOf(row)
        // An empty row has no edges to give away
        val give = minOf(squeeze, height)
        resolved = own?.let { top ->
            val limit = edge ?: return@let top
            if (isAbove) minOf(top, limit - height + give) else maxOf(top, limit - give)
        }
        if (resolved != null) edge = if (isAbove) resolved else resolved + height
    }
    return resolved
}
