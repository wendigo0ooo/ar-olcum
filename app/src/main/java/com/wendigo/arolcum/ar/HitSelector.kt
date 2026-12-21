package com.wendigo.arolcum.ar

internal enum class HitKind {
    PLANE,
    DEPTH,
    POINT
}

internal data class HitCandidate(
    val index: Int,
    val kind: HitKind,
    val distance: Float
)

/**
 * Hit-test adayları arasından ölçüm noktası için en uygun olanı seçer.
 *
 * Kural: düzlem (Plane) anchor'ı yüzeye kaynaklıdır ve yerinde kalır; derinlik
 * (DepthPoint) ve özellik noktası (Point) anchor'ları tahmini konumdan gelir ve
 * ARCore dünya modelini güncelledikçe kayabilir. Bu yüzden en yakın aday derinlik
 * veya özellik noktası olsa bile, aynı yüzeyi işaret eden bir düzlem adayı
 * [PLANE_SNAP_M] kadar yakınsa düzlem tercih edilir.
 *
 * Derinlik adayı, özellik noktasına [DEPTH_SNAP_M] kadar yakınsa özellik noktası
 * yerine derinlik tercih edilir (derinlik haritası nokta bulutundan daha güvenilir).
 */
internal object HitSelector {
    private const val PLANE_SNAP_M = 0.15f
    private const val DEPTH_SNAP_M = 0.10f

    fun choose(candidates: List<HitCandidate>): HitCandidate? {
        if (candidates.isEmpty()) return null

        val sorted = candidates.sortedBy { it.distance }
        val nearest = sorted.first()
        val nearestPlane = sorted.firstOrNull { it.kind == HitKind.PLANE }

        return when (nearest.kind) {
            HitKind.PLANE -> nearest

            HitKind.DEPTH -> {
                if (nearestPlane != null && nearestPlane.distance <= nearest.distance + PLANE_SNAP_M) {
                    nearestPlane
                } else {
                    nearest
                }
            }

            HitKind.POINT -> {
                if (nearestPlane != null && nearestPlane.distance <= nearest.distance + PLANE_SNAP_M) {
                    nearestPlane
                } else {
                    val nearestDepth = sorted.firstOrNull { it.kind == HitKind.DEPTH }
                    if (nearestDepth != null && nearestDepth.distance <= nearest.distance + DEPTH_SNAP_M) {
                        nearestDepth
                    } else {
                        nearest
                    }
                }
            }
        }
    }
}
