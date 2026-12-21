package com.wendigo.arolcum

import com.wendigo.arolcum.ar.HitKind
import com.wendigo.arolcum.ar.MeasureQuality
import com.wendigo.arolcum.ar.MeasureRules
import org.junit.Assert.assertEquals
import org.junit.Test

class MeasureRulesTest {
    @Test
    fun planePointsMakeHighQuality() {
        val quality = MeasureRules.qualityFor(
            kinds = listOf(HitKind.PLANE, HitKind.PLANE),
            distanceMeters = 1.0,
            anchorUnstable = false
        )

        assertEquals(MeasureQuality.HIGH, quality)
    }

    @Test
    fun nonPlanePointsLowerQuality() {
        assertEquals(
            MeasureQuality.LOW,
            MeasureRules.qualityFor(listOf(HitKind.PLANE, HitKind.DEPTH), 1.0, anchorUnstable = false)
        )
        assertEquals(
            MeasureQuality.LOW,
            MeasureRules.qualityFor(listOf(HitKind.POINT, HitKind.POINT), 1.0, anchorUnstable = false)
        )
    }

    @Test
    fun unstableAnchorLowersQuality() {
        assertEquals(
            MeasureQuality.LOW,
            MeasureRules.qualityFor(listOf(HitKind.PLANE, HitKind.PLANE), 1.0, anchorUnstable = true)
        )
    }

    @Test
    fun outOfRangeDistanceIsUnreliable() {
        assertEquals(
            MeasureQuality.UNRELIABLE,
            MeasureRules.qualityFor(listOf(HitKind.PLANE, HitKind.PLANE), 0.001, anchorUnstable = false)
        )
        assertEquals(
            MeasureQuality.UNRELIABLE,
            MeasureRules.qualityFor(listOf(HitKind.PLANE, HitKind.PLANE), 13.0, anchorUnstable = false)
        )
        assertEquals(
            MeasureQuality.UNRELIABLE,
            MeasureRules.qualityFor(
                listOf(HitKind.PLANE, HitKind.PLANE),
                Double.NaN,
                anchorUnstable = false
            )
        )
    }

    @Test
    fun limitsAreInclusive() {
        assertEquals(
            MeasureQuality.HIGH,
            MeasureRules.qualityFor(
                listOf(HitKind.PLANE, HitKind.PLANE),
                MeasureRules.MIN_DISTANCE_M,
                anchorUnstable = false
            )
        )
        assertEquals(
            MeasureQuality.HIGH,
            MeasureRules.qualityFor(
                listOf(HitKind.PLANE, HitKind.PLANE),
                MeasureRules.MAX_DISTANCE_M,
                anchorUnstable = false
            )
        )
    }
}
