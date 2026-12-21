package com.wendigo.arolcum.core

/** Ekran üzerindeki 2B piksel konumu (sol üst köşe orijin, y aşağı). */
data class ScreenPoint(val x: Float, val y: Float)

/**
 * Dünya koordinatındaki bir noktayı kamera görüntüsü üzerindeki piksel konumuna indirger.
 *
 * [viewProjection] OpenGL düzeninde (sütun-major) 4x4 projeksiyon * görünüm matrisidir.
 * Nokta kameranın arkasındaysa veya sayısal değerler geçersizse null döner.
 */
object Projection {
    private const val MIN_CLIP_W = 0.0001f

    fun toScreen(
        point: Vec3,
        viewProjection: FloatArray,
        width: Int,
        height: Int
    ): ScreenPoint? {
        if (width <= 0 || height <= 0 || viewProjection.size < 16 || !point.isFinite()) return null

        val x = point.x.toFloat()
        val y = point.y.toFloat()
        val z = point.z.toFloat()

        val clipX =
            viewProjection[0] * x + viewProjection[4] * y + viewProjection[8] * z + viewProjection[12]
        val clipY =
            viewProjection[1] * x + viewProjection[5] * y + viewProjection[9] * z + viewProjection[13]
        val clipW =
            viewProjection[3] * x + viewProjection[7] * y + viewProjection[11] * z + viewProjection[15]

        if (clipW <= MIN_CLIP_W) return null

        val ndcX = clipX / clipW
        val ndcY = clipY / clipW
        if (!ndcX.isFinite() || !ndcY.isFinite()) return null

        return ScreenPoint(
            x = (ndcX * 0.5f + 0.5f) * width,
            y = (1f - (ndcY * 0.5f + 0.5f)) * height
        )
    }
}
