package com.example.ui.render3d

import android.opengl.GLSurfaceView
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

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            val glView = glViewHolder[0] ?: return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_RESUME -> glView.onResume()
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
