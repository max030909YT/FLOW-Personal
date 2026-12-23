package personal.flow

import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.*
import kotlinx.coroutines.delay
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

// Mirror the centre crop exactly as in the front-camera enrollment preview.
private fun ImageProxy.sample():FaceSample? {
    val raw=toBitmap()
    val edge=minOf(raw.width,raw.height)
    val matrix=Matrix().apply {
        postRotate(imageInfo.rotationDegrees.toFloat())
        postScale(-320f/edge,320f/edge)
    }
    val frame=Bitmap.createBitmap(raw,(raw.width-edge)/2,(raw.height-edge)/2,edge,edge,matrix,true)
    return try { FaceEngine.read(frame) } finally {
        frame.recycle()
        if(raw!==frame) raw.recycle()
    }
}

@Composable internal fun LoginCamera(g:Guard, error:(String)->Unit) {
    val host=g.host
    val attempt=g.faceTries
    LaunchedEffect(attempt) {
        delay(7000)
        if(g.loginScan && attempt==g.faceTries) { g.loginScan=false; error("FlowID не узнал лицо. Введите PIN") }
    }
    DisposableEffect(g,attempt) {
        val closed=AtomicBoolean(false)
        val worker=Executors.newSingleThreadExecutor()
        val future=ProcessCameraProvider.getInstance(host)
        var provider:ProcessCameraProvider?=null
        val analysis=ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        fun finish(match:Boolean) {
            host.mainExecutor.execute {
                if(closed.get() || attempt!=g.faceTries || !g.loginScan || !g.foreground || !g.locked || g.faceSession) return@execute
                g.loginScan=false
                if(match) {
                    g.clearFaceTries()
                    g.showMatch=true
                    g.faceSession=true
                    g.locked=false
                } else error("FlowID недоступен. Введите PIN")
            }
        }
        future.addListener({
            if(!closed.get()) try {
                val camera=future.get()
                provider=camera
                val views=parseViews(Vault.decrypt(requireNotNull(g.prefs.getString("face",null))))
                var matcher=FaceMatch(views)
                val gate=FrameGate()
                var lastFrame:Long?=null
                var ready=false
                analysis.setAnalyzer(worker) { image ->
                    try {
                        if(!closed.get() && gate.accept(image.imageInfo.timestamp)) {
                            val stamp=image.imageInfo.timestamp
                            if(lastFrame?.let { stamp-it>1_000_000_000L }==true) matcher=FaceMatch(views)
                            lastFrame=stamp
                            if(!ready) { FaceEngine.prepare(host); ready=true }
                            if(matcher.accept(image.sample())) finish(true)
                        }
                    } catch(_:Exception) { finish(false) }
                    finally { image.close() }
                }
                camera.bindToLifecycle(host,CameraSelector.DEFAULT_FRONT_CAMERA,analysis)
            } catch(_:Exception) { finish(false) }
        },host.mainExecutor)
        onDispose {
            closed.set(true)
            analysis.clearAnalyzer()
            provider?.unbind(analysis)
            worker.shutdown()
        }
    }
}
