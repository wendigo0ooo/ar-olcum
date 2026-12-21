package com.wendigo.arolcum

import com.wendigo.arolcum.ar.HitCandidate
import com.wendigo.arolcum.ar.HitKind
import com.wendigo.arolcum.ar.HitSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HitSelectorTest {
    @Test
    fun emptyCandidatesReturnNull() {
        assertNull(HitSelector.choose(emptyList()))
    }

    @Test
    fun nearestPlaneWins() {
        val candidates = listOf(
            candidate(0, HitKind.PLANE, 1.0f),
            candidate(1, HitKind.DEPTH, 1.2f),
            candidate(2, HitKind.POINT, 2.0f)
        )

        assertEquals(0, HitSelector.choose(candidates)?.index ?: -1)
    }

    @Test
    fun planeWithinSnapDistanceBeatsCloserDepth() {
        val candidates = listOf(
            candidate(0, HitKind.DEPTH, 1.00f),
            candidate(1, HitKind.PLANE, 1.10f)
        )

        assertEquals(1, HitSelector.choose(candidates)?.index ?: -1)
    }

    @Test
    fun objectDepthFarInFrontOfPlaneWins() {
        val candidates = listOf(
            candidate(0, HitKind.DEPTH, 1.00f),
            candidate(1, HitKind.PLANE, 1.25f)
        )

        assertEquals(0, HitSelector.choose(candidates)?.index ?: -1)
    }

    @Test
    fun planeWithinSnapDistanceBeatsCloserPoint() {
        val candidates = listOf(
            candidate(0, HitKind.POINT, 0.90f),
            candidate(1, HitKind.PLANE, 1.00f)
        )

        assertEquals(1, HitSelector.choose(candidates)?.index ?: -1)
    }

    @Test
    fun pointWinsWhenPlaneIsClearlyBehind() {
        val candidates = listOf(
            candidate(0, HitKind.POINT, 0.50f),
            candidate(1, HitKind.PLANE, 2.00f)
        )

        assertEquals(0, HitSelector.choose(candidates)?.index ?: -1)
    }

    @Test
    fun depthBeatsCloserPointWhenNoPlane() {
        val candidates = listOf(
            candidate(0, HitKind.POINT, 0.30f),
            candidate(1, HitKind.DEPTH, 0.36f)
        )

        assertEquals(1, HitSelector.choose(candidates)?.index ?: -1)
    }

    @Test
    fun pointWinsWhenDepthIsFarBehind() {
        val candidates = listOf(
            candidate(0, HitKind.POINT, 0.30f),
            candidate(1, HitKind.DEPTH, 1.20f)
        )

        assertEquals(0, HitSelector.choose(candidates)?.index ?: -1)
    }

    @Test
    fun nearestDepthWinsWithoutPlane() {
        val candidates = listOf(
            candidate(0, HitKind.DEPTH, 0.25f),
            candidate(1, HitKind.POINT, 0.30f)
        )

        assertEquals(0, HitSelector.choose(candidates)?.index ?: -1)
    }

    private fun candidate(index: Int, kind: HitKind, distance: Float): HitCandidate {
        return HitCandidate(index = index, kind = kind, distance = distance)
    }
}
