package com.lucid.player

import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.math.pow

class PlaybackTuningTest {
    @Test
    fun speedHasFiveStepsOnEitherSideOfNormal() {
        assertEquals(1f, PlaybackTuning.speedMultiplier(0), 0.0001f)
        assertEquals(0.5f, PlaybackTuning.speedMultiplier(-5), 0.0001f)
        assertEquals(1.5f, PlaybackTuning.speedMultiplier(5), 0.0001f)
        assertEquals(0.5f, PlaybackTuning.speedMultiplier(-6), 0.0001f)
        assertEquals(1.5f, PlaybackTuning.speedMultiplier(6), 0.0001f)
    }

    @Test
    fun pitchHasFiveSemitoneStepsAndClampsOutsideRange() {
        val semitone = 2.0.pow(1.0 / 12.0).toFloat()
        assertEquals(1f, PlaybackTuning.pitchMultiplier(0), 0.0001f)
        assertEquals(1f / semitone, PlaybackTuning.pitchMultiplier(-1), 0.0001f)
        assertEquals(semitone.pow(5), PlaybackTuning.pitchMultiplier(5), 0.0001f)
        assertEquals(semitone.pow(-5), PlaybackTuning.pitchMultiplier(-5), 0.0001f)
        assertEquals(PlaybackTuning.pitchMultiplier(5), PlaybackTuning.pitchMultiplier(6))
        assertEquals(PlaybackTuning.pitchMultiplier(-5), PlaybackTuning.pitchMultiplier(-6))
    }
}
