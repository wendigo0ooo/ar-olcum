package com.wendigo.arolcum.ar

import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.SystemClock
import android.util.Log
import com.google.ar.core.Anchor
import com.google.ar.core.Camera
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingFailureReason
import com.google.ar.core.TrackingState as ArTrackingState
import com.google.ar.core.exceptions.CameraNotAvailableException
import com.wendigo.arolcum.core.Measurement
import com.wendigo.arolcum.core.Vec3
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

/**
 * ARCore oturumunu sürer: kamera arka planını çizer, dokunuşları hit-test ile
 * [Anchor]'a bağlar ve her karede ölçüm anlık görüntüsünü [MeasureState]'e yayımlar.
 *
 * Tüm genel (public) üyeler GL iş parçacığında okunur/yazılır; dışarıdan gelen
 * çağrılar (`handleTap`, `reset`, `pause`) GLSurfaceView.queueEvent üzerinden
 * GL iş parçacığına taşınır.
 */
class ArCoreRenderer(
    private val session: Session,
    private val state: MeasureState
) : GLSurfaceView.Renderer {
    private val backgroundRenderer = CameraBackgroundRenderer()
    private val placements = ArrayList<PlacedPoint>(MAX_POINTS)
    private val projection = FloatArray(16)
    private val view = FloatArray(16)
    private val viewProjection = FloatArray(16)

    @Volatile
    var displayRotation: Int = 0

    @Volatile
    var onHitMiss: ((HitFailure) -> Unit)? = null

    @Volatile
    var onFatalError: ((Exception) -> Unit)? = null

    @Volatile
    var sessionResumed: Boolean = false

    @Volatile
    var viewportWidth = 0
        private set

    @Volatile
    var viewportHeight = 0
        private set

    private val pendingTaps = ArrayDeque<TapEvent>()

    private var appliedDisplayWidth = -1
    private var appliedDisplayHeight = -1
    private var appliedDisplayRotation = -1
    private var frameCount = 0
    private var planeCount = 0
    private var wasResumed = false

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0.0f, 0.0f, 0.0f, 1.0f)
        backgroundRenderer.createOnGlThread()
        session.setCameraTextureName(backgroundRenderer.textureId)
    }

    override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) {
        viewportWidth = width
        viewportHeight = height
        GLES20.glViewport(0, 0, width, height)
    }

    override fun onDrawFrame(gl: GL10?) {
        if (!sessionResumed || viewportWidth <= 0 || viewportHeight <= 0) {
            wasResumed = false
            pendingTaps.clear()
            return
        }
        if (!wasResumed) {
            // Oturum duraklatılıp yeniden başlatıldı: görüntü geometrisini tazele.
            wasResumed = true
            appliedDisplayWidth = -1
            appliedDisplayHeight = -1
            appliedDisplayRotation = -1
        }
        applyDisplayGeometryIfNeeded()

        val frame = try {
            session.update()
        } catch (exception: CameraNotAvailableException) {
            reportFatalError(exception)
            return
        } catch (exception: Exception) {
            reportFatalError(exception)
            return
        }

        drawCameraBackground(frame)

        val camera = frame.camera
        camera.getProjectionMatrix(projection, 0, NEAR_PLANE_M, FAR_PLANE_M)
        camera.getViewMatrix(view, 0)
        Matrix.multiplyMM(viewProjection, 0, projection, 0, view, 0)

        updatePlaneCount()
        drainPendingTaps(frame)

        val sample = samplePlacements()
        if (sample.anchorLost) {
            onHitMiss?.invoke(HitFailure.ANCHOR_LOST)
        }

        val distance = if (sample.points.size >= 2) {
            Measurement.distance(sample.points[0], sample.points[1])
        } else {
            0.0
        }
        val quality = if (sample.points.size >= 2) {
            MeasureRules.qualityFor(sample.kinds, distance, sample.anchorUnstable)
        } else {
            MeasureQuality.HIGH
        }

        state.publish(
            viewProjection = viewProjection,
            width = viewportWidth,
            height = viewportHeight,
            points = sample.points,
            distanceMeters = distance,
            quality = quality,
            tracking = mapTracking(camera),
            planeCount = planeCount
        )
    }

    /** GL iş parçacığından çağrılmalıdır. */
    fun handleTap(x: Float, y: Float, tapAt: Long) {
        if (pendingTaps.size >= MAX_PENDING_TAPS) {
            pendingTaps.removeFirst()
        }
        pendingTaps.addLast(TapEvent(x = x, y = y, at = tapAt))
    }

    /** GL iş parçacığından çağrılmalıdır. */
    fun reset() {
        clearPlacements()
    }

    private fun reportFatalError(exception: Exception) {
        Log.e(TAG, "AR oturumu güncellenemedi", exception)
        sessionResumed = false
        onFatalError?.invoke(exception)
    }

    private fun drainPendingTaps(frame: Frame) {
        val now = SystemClock.elapsedRealtime()
        var processed = 0
        while (pendingTaps.isNotEmpty() && processed < MAX_POINTS) {
            val tap = pendingTaps.removeFirst()
            if (now - tap.at > TAP_TIMEOUT_MS) continue
            processTap(frame, tap.x, tap.y)
            processed += 1
        }
    }

    private fun applyDisplayGeometryIfNeeded() {
        if (appliedDisplayWidth == viewportWidth &&
            appliedDisplayHeight == viewportHeight &&
            appliedDisplayRotation == displayRotation
        ) {
            return
        }
        session.setDisplayGeometry(displayRotation, viewportWidth, viewportHeight)
        appliedDisplayWidth = viewportWidth
        appliedDisplayHeight = viewportHeight
        appliedDisplayRotation = displayRotation
    }

    private fun drawCameraBackground(frame: Frame) {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDisable(GLES20.GL_CULL_FACE)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        backgroundRenderer.draw(frame)
    }

    private fun updatePlaneCount() {
        if (frameCount % PLANE_COUNT_INTERVAL_FRAMES == 0) {
            planeCount = trackedPlaneCount()
        }
        frameCount += 1
    }

    private fun trackedPlaneCount(): Int =
        session.getAllTrackables(Plane::class.java)
            .count { it.trackingState == ArTrackingState.TRACKING }

    private fun processTap(frame: Frame, x: Float, y: Float) {
        if (frame.camera.trackingState != ArTrackingState.TRACKING) {
            onHitMiss?.invoke(HitFailure.NOT_TRACKING)
            return
        }

        val hits = try {
            frame.hitTest(x, y)
        } catch (exception: Exception) {
            onHitMiss?.invoke(HitFailure.NO_HIT)
            return
        }
        logHits(hits)

        val candidate = selectCandidate(hits)
        if (candidate == null) {
            onHitMiss?.invoke(failureFor(hits, trackedPlaneCount()))
            return
        }

        // İki nokta ölçümü tamamlandıysa yeni dokunuş yeni ölçüm başlatır.
        if (placements.size >= MAX_POINTS) {
            clearPlacements()
        }

        val hit = hits[candidate.index]
        val anchor = try {
            hit.createAnchor()
        } catch (exception: Exception) {
            onHitMiss?.invoke(HitFailure.NO_HIT)
            return
        }

        placements.add(PlacedPoint(anchor = anchor, kind = candidate.kind))
        Log.d(TAG, "placed=${placements.size} kind=${candidate.kind} distance=${hit.distance}")
    }

    private fun selectCandidate(hits: List<HitResult>): HitCandidate? {
        val candidates = ArrayList<HitCandidate>(hits.size)
        hits.forEachIndexed { index, hit ->
            val trackable = hit.trackable
            if (trackable.trackingState != ArTrackingState.TRACKING) return@forEachIndexed
            if (!isDistanceUsable(hit)) return@forEachIndexed
            val kind = when (trackable) {
                is Plane -> HitKind.PLANE
                is DepthPoint -> HitKind.DEPTH
                is Point -> HitKind.POINT
                else -> return@forEachIndexed
            }
            if (trackable is Plane && !trackable.isPoseInPolygon(hit.hitPose)) {
                return@forEachIndexed
            }
            candidates.add(HitCandidate(index = index, kind = kind, distance = hit.distance))
        }
        return HitSelector.choose(candidates)
    }

    private fun samplePlacements(): PlacementSample {
        var anchorUnstable = false
        var anchorLost = false
        val points = ArrayList<Vec3>(placements.size)
        val kinds = ArrayList<HitKind>(placements.size)
        val iterator = placements.iterator()
        while (iterator.hasNext()) {
            val placement = iterator.next()
            when (placement.anchor.trackingState) {
                ArTrackingState.TRACKING -> {
                    points.add(anchorPosition(placement.anchor))
                    kinds.add(placement.kind)
                }

                ArTrackingState.STOPPED -> {
                    placement.anchor.detach()
                    iterator.remove()
                    anchorLost = true
                }

                else -> {
                    anchorUnstable = true
                    points.add(anchorPosition(placement.anchor))
                    kinds.add(placement.kind)
                }
            }
        }
        return PlacementSample(points, kinds, anchorUnstable, anchorLost)
    }

    private fun clearPlacements() {
        placements.forEach { it.anchor.detach() }
        placements.clear()
        state.clear()
    }

    private fun failureFor(hits: List<HitResult>, trackingPlanes: Int): HitFailure {
        if (hits.isEmpty() && trackingPlanes == 0) return HitFailure.NO_PLANE

        val outsidePlane = hits.any { result ->
            val trackable = result.trackable
            trackable is Plane &&
                trackable.trackingState == ArTrackingState.TRACKING &&
                trackable.isPoseInExtents(result.hitPose) &&
                !trackable.isPoseInPolygon(result.hitPose)
        }
        if (outsidePlane) return HitFailure.OUTSIDE_PLANE

        if (hits.isNotEmpty() && hits.none { isSurfaceCandidate(it) }) {
            return HitFailure.OUT_OF_RANGE
        }

        return HitFailure.NO_HIT
    }

    private fun isSurfaceCandidate(result: HitResult): Boolean {
        val trackable = result.trackable
        if (trackable.trackingState != ArTrackingState.TRACKING) return false
        if (!isDistanceUsable(result)) return false
        return when (trackable) {
            is Plane -> trackable.isPoseInPolygon(result.hitPose)
            is DepthPoint, is Point -> true
            else -> false
        }
    }

    private fun isDistanceUsable(result: HitResult): Boolean {
        val distance = result.distance
        if (!distance.isFinite()) return false
        return if (result.trackable is DepthPoint) {
            distance in MIN_DEPTH_DISTANCE_M..MAX_DEPTH_DISTANCE_M
        } else {
            distance in MIN_HIT_DISTANCE_M..MAX_HIT_DISTANCE_M
        }
    }

    private fun anchorPosition(anchor: Anchor): Vec3 {
        val translation = anchor.pose.translation
        return Vec3(
            translation[0].toDouble(),
            translation[1].toDouble(),
            translation[2].toDouble()
        )
    }

    private fun logHits(hits: List<HitResult>) {
        if (!Log.isLoggable(TAG, Log.DEBUG)) return
        val summary = hits.map { hit ->
            val trackable = hit.trackable
            val kind = when (trackable) {
                is Plane -> "plane"
                is DepthPoint -> "depth"
                is Point -> "point"
                else -> trackable.javaClass.simpleName
            }
            "$kind@${"%.3f".format(hit.distance)}m"
        }
        Log.d(TAG, "hits=$summary")
    }

    private fun mapTracking(camera: Camera): TrackingState {
        return when (camera.trackingState) {
            ArTrackingState.TRACKING -> TrackingState.TRACKING
            ArTrackingState.PAUSED -> when (camera.trackingFailureReason) {
                TrackingFailureReason.INSUFFICIENT_LIGHT -> TrackingState.INSUFFICIENT_LIGHT
                TrackingFailureReason.INSUFFICIENT_FEATURES -> TrackingState.INSUFFICIENT_FEATURES
                TrackingFailureReason.EXCESSIVE_MOTION -> TrackingState.EXCESSIVE_MOTION
                TrackingFailureReason.CAMERA_UNAVAILABLE -> TrackingState.PAUSED
                else -> TrackingState.RELOCALIZING
            }
            else -> TrackingState.PAUSED
        }
    }

    private data class PlacedPoint(
        val anchor: Anchor,
        val kind: HitKind
    )

    private data class TapEvent(
        val x: Float,
        val y: Float,
        val at: Long
    )

    private data class PlacementSample(
        val points: List<Vec3>,
        val kinds: List<HitKind>,
        val anchorUnstable: Boolean,
        val anchorLost: Boolean
    )

    private companion object {
        const val TAG = "ArMeasure"
        const val MAX_POINTS = 2
        const val NEAR_PLANE_M = 0.1f
        const val FAR_PLANE_M = 100.0f
        const val MIN_HIT_DISTANCE_M = 0.1f
        const val MAX_HIT_DISTANCE_M = 12.0f
        const val MIN_DEPTH_DISTANCE_M = 0.1f
        const val MAX_DEPTH_DISTANCE_M = 8.0f
        const val TAP_TIMEOUT_MS = 500L
        const val PLANE_COUNT_INTERVAL_FRAMES = 30
        const val MAX_PENDING_TAPS = 16
    }
}
