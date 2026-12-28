package com.jehutyx.apps.xpidermetal.ui.components

import android.graphics.Bitmap
import coil.size.Size
import coil.transform.Transformation
import com.jehutyx.apps.xpidermetal.core.util.CoverEffect

/** Coil keeps the result in memory, so each cover is only worked out once. */
internal class CoverEffectTransformation(private val effect: CoverEffect) : Transformation {
    override val cacheKey: String = "cover_effect_${effect.name}"

    override suspend fun transform(input: Bitmap, size: Size): Bitmap {
        val pixels = IntArray(input.width * input.height)
        input.getPixels(pixels, 0, input.width, 0, 0, input.width, input.height)
        return Bitmap.createBitmap(effect.apply(pixels, input.width, input.height), input.width, input.height, Bitmap.Config.ARGB_8888)
    }

    override fun equals(other: Any?) = other is CoverEffectTransformation && other.effect == effect
    override fun hashCode() = effect.hashCode()
}
