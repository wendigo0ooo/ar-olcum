package com.wendigo.arolcum

import com.wendigo.arolcum.core.Projection
import com.wendigo.arolcum.core.Vec3
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProjectionTest {
    @Test
    fun identityProjectsOriginToScreenCenter() {
        val projected = Projection.toScreen(Vec3(0.0, 0.0, 0.0), identity(), 1080, 1920)

        assertNotNull(projected)
        assertEquals(540.0, projected!!.x.toDouble(), 0.001)
        assertEquals(960.0, projected.y.toDouble(), 0.001)
    }

    @Test
    fun topRightInNdcMapsToTopRightOfScreen() {
        val projected = Projection.toScreen(Vec3(1.0, 1.0, 0.0), identity(), 100, 200)

        assertNotNull(projected)
        assertEquals(100.0, projected!!.x.toDouble(), 0.001)
        assertEquals(0.0, projected.y.toDouble(), 0.001)
    }

    @Test
    fun perspectiveWClipsAndScales() {
        // clipW = -z: z = -2 -> clipW = 2; x = 1 -> ndcX = 0.5
        val viewProjection = perspective()

        val projected = Projection.toScreen(Vec3(1.0, 0.0, -2.0), viewProjection, 100, 200)

        assertNotNull(projected)
        assertEquals(75.0, projected!!.x.toDouble(), 0.001)
        assertEquals(100.0, projected.y.toDouble(), 0.001)
    }

    @Test
    fun pointBehindCameraReturnsNull() {
        // clipW = -z: z = +2 -> clipW = -2
        val viewProjection = perspective()

        assertNull(Projection.toScreen(Vec3(0.0, 0.0, 2.0), viewProjection, 100, 200))
    }

    @Test
    fun invalidInputsReturnNull() {
        assertNull(Projection.toScreen(Vec3(Double.NaN, 0.0, 0.0), identity(), 100, 200))
        assertNull(Projection.toScreen(Vec3(0.0, 0.0, 0.0), identity(), 0, 200))
        assertNull(Projection.toScreen(Vec3(0.0, 0.0, 0.0), identity(), 100, 0))
        assertNull(Projection.toScreen(Vec3(0.0, 0.0, 0.0), FloatArray(8), 100, 200))
    }

    private fun perspective(): FloatArray = identity().also {
        it[11] = -1f
        it[15] = 0f
    }

    private fun identity(): FloatArray = floatArrayOf(
        1f, 0f, 0f, 0f,
        0f, 1f, 0f, 0f,
        0f, 0f, 1f, 0f,
        0f, 0f, 0f, 1f
    )
}
