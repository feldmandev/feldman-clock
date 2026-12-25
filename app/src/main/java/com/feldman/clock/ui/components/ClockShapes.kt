package com.feldman.clock.ui.components

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.graphics.shapes.RoundedPolygon

/**
 * The only big shapes the clock uses: even and round, with no points, thin petals or lopsided ones.
 * Neighbours turn into each other without a crease, and all of them can pass for a clock face.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
object ClockShapes {
    val Cookie: RoundedPolygon get() = MaterialShapes.Cookie12Sided
    val Cloud: RoundedPolygon get() = MaterialShapes.Clover8Leaf
    val Faces: List<RoundedPolygon> by lazy {
        listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, MaterialShapes.Clover8Leaf, MaterialShapes.Cookie7Sided)
    }
}
