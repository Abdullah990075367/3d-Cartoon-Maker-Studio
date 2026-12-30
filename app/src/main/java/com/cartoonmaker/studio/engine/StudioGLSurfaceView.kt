package com.cartoonmaker.studio.engine

import android.annotation.SuppressLint
import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ScaleGestureDetector

@SuppressLint("ViewConstructor")
class StudioGLSurfaceView(
    context: Context,
    val studioRenderer: StudioRenderer,
    private val onOrbitDelta: (dxDeg: Float, dyDeg: Float) -> Unit,
    private val onZoomDelta: (deltaDist: Float) -> Unit
) : GLSurfaceView(context) {

    private var prevX = 0f
    private var prevY = 0f

    private val scaleDetector = ScaleGestureDetector(context, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(detector: ScaleGestureDetector): Boolean {
            val delta = (1f - detector.scaleFactor) * 6f
            onZoomDelta(delta)
            return true
        }
    })

    init {
        setEGLContextClientVersion(3)
        setRenderer(studioRenderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (event.pointerCount == 1) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    prevX = event.x; prevY = event.y
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.x - prevX
                    val dy = event.y - prevY
                    prevX = event.x; prevY = event.y
                    onOrbitDelta(-dx * 0.35f, dy * 0.28f)
                }
            }
        }
        return true
    }
}
