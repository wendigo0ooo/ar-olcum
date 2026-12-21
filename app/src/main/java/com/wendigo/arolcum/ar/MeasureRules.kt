package com.wendigo.arolcum.ar

/**
 * İki nokta arasındaki ölçümün güven seviyesini belirleyen saf kurallar.
 */
internal object MeasureRules {
    const val MIN_DISTANCE_M = 0.005
    const val MAX_DISTANCE_M = 12.0

    /**
     * Ölçüm güveni:
     * - mesafe sonlu değilse veya aralık dışındaysa [MeasureQuality.UNRELIABLE]
     * - anchor geçici olarak takip dışıysa [MeasureQuality.LOW]
     * - noktalardan biri düzlem üzerinde değilse (derinlik / özellik noktası) [MeasureQuality.LOW]
     * - aksi halde [MeasureQuality.HIGH]
     */
    fun qualityFor(
        kinds: List<HitKind>,
        distanceMeters: Double,
        anchorUnstable: Boolean
    ): MeasureQuality {
        if (!distanceMeters.isFinite() ||
            distanceMeters < MIN_DISTANCE_M ||
            distanceMeters > MAX_DISTANCE_M
        ) {
            return MeasureQuality.UNRELIABLE
        }
        if (anchorUnstable) return MeasureQuality.LOW
        return if (kinds.any { it != HitKind.PLANE }) {
            MeasureQuality.LOW
        } else {
            MeasureQuality.HIGH
        }
    }
}
