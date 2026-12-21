package com.wendigo.arolcum.ar

enum class TrackingState {
    INITIALIZING,
    TRACKING,
    INSUFFICIENT_LIGHT,
    INSUFFICIENT_FEATURES,
    EXCESSIVE_MOTION,
    RELOCALIZING,
    PAUSED
}
