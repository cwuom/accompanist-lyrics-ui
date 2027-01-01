package com.mocharealm.accompanist.lyrics.ui.utils.modifier

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.ApproachLayoutModifierNode
import androidx.compose.ui.layout.ApproachMeasureScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LookaheadScope
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.round

/** The place of a row among the others; [squeezePx] is how far the empty edges of two rows may overlap. */
data class StackedRow(val stack: RowStack, val index: Int, val focusIndex: Int, val squeezePx: Int)

class SpringPlacementModifierNode(
    var lookaheadScope: LookaheadScope,
    var itemKey: Any,
    var isManualScrolling: Boolean,
    var stiffness: Float,
    var place: StackedRow
) : ApproachLayoutModifierNode, Modifier.Node() {
    private var row = RowStack.Row()

    private var isFirstFrame = true

    override fun onAttach() = register()

    override fun onDetach() = place.stack.remove(place.index, row)

    private fun register() {
        // A list reuses the nodes of rows that left the screen and measures them again only if their size changes
        val knownHeight = row.height
        row = place.stack.add(place.index).apply { height = knownHeight }
        isFirstFrame = true
    }

    private fun spec(): FiniteAnimationSpec<IntOffset> =
        if (isFirstFrame || isManualScrolling) snap() else spring(dampingRatio = 0.95f, stiffness = stiffness)

    private fun drawnTop(own: Int): Int = place.stack.topOf(place.index, place.focusIndex, place.squeezePx) ?: own

    override fun isMeasurementApproachInProgress(lookaheadSize: IntSize): Boolean = false

    override fun Placeable.PlacementScope.isPlacementApproachInProgress(
        lookaheadCoordinates: LayoutCoordinates
    ): Boolean {
        val target = with(lookaheadScope) {
            lookaheadScopeCoordinates.localLookaheadPositionOf(lookaheadCoordinates).round()
        }
        val own = row.moveTo(target, coroutineScope, spec())
        // A row at rest still has to make room for one that moves or shrinks
        return place.stack.isMoving() || drawnTop(own.y) != target.y
    }

    override fun ApproachMeasureScope.approachMeasure(
        measurable: Measurable,
        constraints: Constraints
    ): MeasureResult {
        val placeable = measurable.measure(constraints)
        row.height = placeable.height
        return layout(placeable.width, placeable.height) {
            val coordinates = coordinates
            if (coordinates != null) {
                val target = with(lookaheadScope) {
                    lookaheadScopeCoordinates.localLookaheadPositionOf(coordinates).round()
                }

                val animatedOffset = row.moveTo(target, coroutineScope, spec())

                isFirstFrame = false

                val placementOffset = with(lookaheadScope) {
                    lookaheadScopeCoordinates.localPositionOf(coordinates, Offset.Zero).round()
                }

                placeable.place(
                    animatedOffset.x - placementOffset.x,
                    drawnTop(animatedOffset.y) - placementOffset.y
                )
            } else {
                placeable.place(0, 0)
            }
        }
    }

    fun updateState(
        newScope: LookaheadScope,
        newKey: Any,
        newIsManualScrolling: Boolean,
        newStiffness: Float,
        newPlace: StackedRow
    ) {
        val isOtherRow = itemKey != newKey || place.stack !== newPlace.stack || place.index != newPlace.index
        if (isOtherRow) place.stack.remove(place.index, row)
        lookaheadScope = newScope
        isManualScrolling = newIsManualScrolling
        stiffness = newStiffness
        itemKey = newKey
        place = newPlace
        if (isOtherRow) register()
    }
}

data class SpringPlacementNodeElement(
    val lookaheadScope: LookaheadScope,
    val itemKey: Any,
    val isManualScrolling: Boolean,
    val stiffness: Float,
    val place: StackedRow
) : ModifierNodeElement<SpringPlacementModifierNode>() {
    override fun update(node: SpringPlacementModifierNode) {
        node.updateState(lookaheadScope, itemKey, isManualScrolling, stiffness, place)
    }
    override fun create(): SpringPlacementModifierNode =
        SpringPlacementModifierNode(lookaheadScope, itemKey, isManualScrolling, stiffness, place)
}

fun Modifier.springPlacement(
    lookaheadScope: LookaheadScope,
    itemKey: Any,
    isManualScrolling: Boolean,
    stiffness: Float,
    place: StackedRow
) = this.then(SpringPlacementNodeElement(lookaheadScope, itemKey, isManualScrolling, stiffness, place))
