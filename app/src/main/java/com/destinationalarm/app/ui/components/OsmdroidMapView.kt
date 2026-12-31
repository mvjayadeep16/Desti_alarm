package com.destinationalarm.app.ui.components

import android.annotation.SuppressLint
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.destinationalarm.app.data.model.DestinationTarget
import org.osmdroid.events.MapEventsReceiver
import org.osmdroid.events.MapListener
import org.osmdroid.events.ScrollEvent
import org.osmdroid.events.ZoomEvent
import org.osmdroid.tileprovider.tilesource.TileSourceFactory
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.CustomZoomButtonsController
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.MapEventsOverlay
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polygon

@SuppressLint("ClickableViewAccessibility")
@Composable
fun OsmdroidMapView(
    modifier: Modifier = Modifier,
    centerPoint: Pair<Double, Double>,
    centerNonce: Int,
    selectedTarget: DestinationTarget?,
    radiusKm: Float,
    userLocation: Pair<Double, Double>?,
    darkMapFilter: Boolean,
    isPickingLocation: Boolean,
    isTracking: Boolean,
    onCameraCenterChanged: (Double, Double, Boolean) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val latestOnCameraCenterChanged by rememberUpdatedState(onCameraCenterChanged)
    val latestIsTracking by rememberUpdatedState(isTracking)
    val isFingerDown = remember { booleanArrayOf(false) }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(TileSourceFactory.MAPNIK)
            setMultiTouchControls(true)
            zoomController.setVisibility(CustomZoomButtonsController.Visibility.NEVER)
            controller.setZoom(14.5)
            controller.setCenter(GeoPoint(centerPoint.first, centerPoint.second))

            setOnTouchListener { _, event ->
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN, MotionEvent.ACTION_MOVE -> {
                        if (!isFingerDown[0]) {
                            isFingerDown[0] = true
                            val c = mapCenter
                            latestOnCameraCenterChanged(c.latitude, c.longitude, true)
                        }
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        isFingerDown[0] = false
                        val c = mapCenter
                        latestOnCameraCenterChanged(c.latitude, c.longitude, false)
                    }
                }
                false
            }

            addMapListener(object : MapListener {
                override fun onScroll(event: ScrollEvent?): Boolean {
                    val c = mapCenter
                    latestOnCameraCenterChanged(c.latitude, c.longitude, isFingerDown[0])
                    return false
                }

                override fun onZoom(event: ZoomEvent?): Boolean {
                    val c = mapCenter
                    latestOnCameraCenterChanged(c.latitude, c.longitude, isFingerDown[0])
                    return false
                }
            })
        }
    }

    val oledDarkFilter = remember {
        val inverseMatrix = ColorMatrix(
            floatArrayOf(
                -1.0f, 0.0f, 0.0f, 0.0f, 255f,
                0.0f, -1.0f, 0.0f, 0.0f, 255f,
                0.0f, 0.0f, -1.0f, 0.0f, 255f,
                0.0f, 0.0f, 0.0f, 1.0f, 0.0f
            )
        )
        val tintMatrix = ColorMatrix().apply { setSaturation(0.35f) }
        inverseMatrix.postConcat(tintMatrix)
        ColorMatrixColorFilter(inverseMatrix)
    }

    val destinationDrawable = remember {
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(44, 44)
            setColor(Color.parseColor("#FFAB00"))
            setStroke(6, Color.parseColor("#000000"))
        }
    }

    val userDrawable = remember {
        GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setSize(34, 34)
            setColor(Color.parseColor("#00E5FF"))
            setStroke(5, Color.parseColor("#FFFFFF"))
        }
    }

    val lastNonceHolder = remember { intArrayOf(-1) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { mapView },
        update = { map ->
            map.overlayManager.tilesOverlay.setColorFilter(if (darkMapFilter) oledDarkFilter else null)

            if (lastNonceHolder[0] != centerNonce) {
                lastNonceHolder[0] = centerNonce
                val targetGeo = GeoPoint(centerPoint.first, centerPoint.second)
                if (map.zoomLevelDouble < 11.0) {
                    map.controller.setZoom(14.5)
                }
                map.controller.animateTo(targetGeo)
            }

            map.overlays.clear()

            // Tapping anywhere smoothly centers the map under the center pin
            val tapOverlay = MapEventsOverlay(object : MapEventsReceiver {
                override fun singleTapConfirmedHelper(p: GeoPoint?): Boolean {
                    if (p != null && !latestIsTracking) {
                        map.controller.animateTo(p)
                        latestOnCameraCenterChanged(p.latitude, p.longitude, false)
                    }
                    return true
                }

                override fun longPressHelper(p: GeoPoint?): Boolean {
                    if (p != null && !latestIsTracking) {
                        map.controller.animateTo(p)
                        latestOnCameraCenterChanged(p.latitude, p.longitude, false)
                    }
                    return true
                }
            })
            map.overlays.add(tapOverlay)

            // User current location dot
            if (userLocation != null) {
                val userMarker = Marker(map).apply {
                    position = GeoPoint(userLocation.first, userLocation.second)
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = userDrawable
                    title = "You"
                }
                map.overlays.add(userMarker)
            }

            // Confirmed destination circle + marker (hidden while actively picking with center pin)
            if (!isPickingLocation && selectedTarget != null) {
                val destGeo = GeoPoint(selectedTarget.latitude, selectedTarget.longitude)
                val circle = Polygon(map).apply {
                    points = Polygon.pointsAsCircle(destGeo, radiusKm * 1000.0)
                    fillPaint.color = Color.argb(45, 0, 229, 255)
                    fillPaint.style = Paint.Style.FILL
                    outlinePaint.color = Color.parseColor("#00E5FF")
                    outlinePaint.strokeWidth = 4f
                }
                map.overlays.add(circle)

                val destMarker = Marker(map).apply {
                    position = destGeo
                    setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
                    icon = destinationDrawable
                    title = selectedTarget.name
                    snippet = selectedTarget.subtitle
                }
                map.overlays.add(destMarker)
            }

            map.invalidate()
        }
    )
}
