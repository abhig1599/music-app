package com.abhi.musicapp

import com.abhi.musicapp.ui.designScale
import org.junit.Assert.assertEquals
import org.junit.Test

/** The 390dp design frame fills every phone width: shrink on narrow phones, grow up to 1.3x on wide ones. */
class DesignScaleTest {
    @Test fun scalesToEveryPhoneWidth() {
        assertEquals(320 / 390f, designScale(320), 1e-4f)
        assertEquals(360 / 390f, designScale(360), 1e-4f)
        assertEquals(1f, designScale(390), 1e-4f)
        assertEquals(412 / 390f, designScale(412), 1e-4f)
        assertEquals(480 / 390f, designScale(480), 1e-4f)
        assertEquals(1.3f, designScale(673), 1e-4f)
    }

    @Test fun shortWideScreensGrowLessSoNothingIsCovered() {
        assertEquals(412 / 390f, designScale(412, 915), 1e-4f)   // Pixel: height is plenty
        assertEquals(841 / 720f, designScale(673, 841), 1e-4f)   // foldable opened: limited by height
        assertEquals(360 / 390f, designScale(360, 640), 1e-4f)   // shrinking is never limited
    }
}
