package com.abhi.musicapp

import android.graphics.Canvas
import android.graphics.drawable.RippleDrawable
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * Tests only (see robolectric.properties): tap ripples are not drawn. Android draws them with a RuntimeShader, and
 * Robolectric 4.13 crashes the whole test process when it has to create one, so any screenshot taken just after a tap
 * could take the run down with it.
 */
@Implements(RippleDrawable::class)
open class NoRipple : org.robolectric.shadows.ShadowDrawable() {
    @Implementation protected fun draw(@Suppress("UNUSED_PARAMETER") canvas: Canvas) = Unit
}
