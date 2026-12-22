package com.example.ui.render3d

import android.opengl.GLSurfaceView
import android.os.Build
import android.view.Surface
import android.view.SurfaceHolder
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import kotlin.math.roundToInt
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.GraphicsQuality
import com.example.engine.LiveMatchState
import com.example.ui.theme.StadiumMidnight

private fun applySurfaceFrameRateHint(surface: Surface?, targetFps: Int) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R || surface == null || !surface.isValid) {
        return
    }
    try {
        val hz = targetFps.coerceIn(30, 120).toFloat()
        surface.setFrameRate(hz, Surface.FRAME_RATE_COMPATIBILITY_DEFAULT)
    } catch (_: Throwable) {
        // Ignore on drivers/OEM builds that reject dynamic frame-rate hints
    }
}

@Composable
fun Cricket3DViewport(
    matchState: LiveMatchState,
    quality: GraphicsQuality,
    targetFps: Int,
    weatherTick: Float,
    modifier: Modifier = Modifier,
    onFpsMeasured: (Int) -> Unit = {}
) {
    val isPreview = LocalInspectionMode.current
    if (isPreview) {
        Box(modifier = modifier.fillMaxSize().background(StadiumMidnight))
        return
    }

    val renderer = remember { CricketGLRenderer() }
    renderer.matchState = matchState
    renderer.graphicsQuality = quality
    renderer.targetFps = targetFps
    renderer.weatherTick = weatherTick

    LaunchedEffect(weatherTick) {
        onFpsMeasured(renderer.measuredFps.roundToInt().coerceIn(1, 120))
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    val glViewHolder = remember { arrayOfNulls<GLSurfaceView>(1) }

    LaunchedEffect(targetFps) {
        applySurfaceFrameRateHint(glViewHolder[0]?.holder?.surface, targetFps)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val glView = glViewHolder[0] ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    glView.onResume()
                    applySurfaceFrameRateHint(glView.holder?.surface, targetFps)
                }
                Lifecycle.Event.ON_PAUSE -> glView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    AndroidView(
        factory = { context ->
            GLSurfaceView(context).apply {
                setEGLContextClientVersion(2)
                setEGLConfigChooser(8, 8, 8, 8, 16, 0)
                setRenderer(renderer)
                renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
                holder.addCallback(object : SurfaceHolder.Callback {
                    override fun surfaceCreated(holder: SurfaceHolder) {
                        applySurfaceFrameRateHint(holder.surface, renderer.targetFps)
                    }

                    override fun surfaceChanged(
                        holder: SurfaceHolder,
                        format: Int,
                        width: Int,
                        height: Int
                    ) {
                        applySurfaceFrameRateHint(holder.surface, renderer.targetFps)
                    }

                    override fun surfaceDestroyed(holder: SurfaceHolder) = Unit
                })
                glViewHolder[0] = this
            }
        },
        update = {
            renderer.matchState = matchState
            renderer.graphicsQuality = quality
            renderer.targetFps = targetFps
            renderer.weatherTick = weatherTick
        },
        modifier = modifier.fillMaxSize()
    )
}
