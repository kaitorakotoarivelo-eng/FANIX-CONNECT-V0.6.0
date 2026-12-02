package com.fanix.connect.ui

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.ExifInterface
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.util.Size
import android.webkit.MimeTypeMap
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.fanix.connect.core.Journal
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Lecture d'un message vocal à la fois. */
object VoicePlayer {
    private var mp: MediaPlayer? = null
    private val _playing = MutableStateFlow<String?>(null)
    val playing: StateFlow<String?> = _playing

    fun toggle(id: String, path: String) {
        if (_playing.value == id) {
            stop()
            return
        }
        stop()
        try {
            val m = MediaPlayer()
            m.setDataSource(path)
            m.prepare()
            m.setOnCompletionListener { stop() }
            m.start()
            mp = m
            _playing.value = id
        } catch (e: Exception) {
            stop()
        }
    }

    fun stop() {
        try { mp?.stop() } catch (_: Exception) {}
        try { mp?.release() } catch (_: Exception) {}
        mp = null
        _playing.value = null
    }
}

/** Enregistrement d'un message vocal (AAC). */
class VoiceRecorder(private val ctx: Context) {
    private var rec: MediaRecorder? = null
    private var file: File? = null
    private var t0 = 0L

    @Suppress("DEPRECATION")
    fun start(): Boolean {
        return try {
            val dir = File(ctx.filesDir, "media/out").apply { mkdirs() }
            val f = File(dir, "voice_" + System.currentTimeMillis() + ".m4a")
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(ctx) else MediaRecorder()
            r.setAudioSource(MediaRecorder.AudioSource.MIC)
            r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            r.setAudioEncodingBitRate(48000)
            r.setAudioSamplingRate(22050)
            r.setOutputFile(f.absolutePath)
            r.prepare()
            r.start()
            rec = r
            file = f
            t0 = System.currentTimeMillis()
            true
        } catch (e: Exception) {
            try { rec?.release() } catch (_: Exception) {}
            rec = null
            false
        }
    }

    /** @return le fichier et sa durée, ou null si l'enregistrement était trop court. */
    fun stop(): Pair<File, Long>? {
        val r = rec ?: return null
        val f = file
        val dur = System.currentTimeMillis() - t0
        rec = null
        file = null
        return try {
            r.stop()
            r.release()
            if (f != null && dur >= 600) Pair(f, dur) else { f?.delete(); null }
        } catch (e: Exception) {
            try { r.release() } catch (_: Exception) {}
            f?.delete()
            null
        }
    }
}

fun decodeSampled(path: String, maxSide: Int): Bitmap? {
    return try {
        val o = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, o)
        var s = 1
        while (o.outWidth / s > maxSide * 2 || o.outHeight / s > maxSide * 2) s *= 2
        val bmp = BitmapFactory.decodeFile(path, BitmapFactory.Options().apply { inSampleSize = s }) ?: return null
        val ori = try {
            ExifInterface(path).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        } catch (e: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }
        val deg = when (ori) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
        if (deg == 0f) bmp
        else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
    } catch (e: Exception) {
        null
    }
}

fun openFile(ctx: Context, path: String) {
    try {
        val f = File(path)
        val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", f)
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(f.extension.lowercase()) ?: "*/*"
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    } catch (e: Exception) {
        Toast.makeText(ctx, "Aucune application pour ouvrir ce fichier", Toast.LENGTH_LONG).show()
    }
}

fun fmtSize(b: Long): String = when {
    b >= 1_048_576 -> String.format("%.1f Mo", b / 1_048_576.0)
    b >= 1024 -> String.format("%d Ko", b / 1024)
    else -> "$b o"
}

fun fmtDur(ms: Long): String {
    val s = (ms / 1000).toInt()
    return String.format("%d:%02d", s / 60, s % 60)
}

fun hasPerm(ctx: Context, p: String): Boolean =
    ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

/**
 * Demande une permission puis exécute l'action (que la personne ait accepté ou non :
 * l'action doit gérer l'absence de permission).
 */
@Composable
fun rememberPerm(permission: String): (() -> Unit) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<(() -> Unit)?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        val a = pending
        pending = null
        a?.invoke()
    }
    return { action ->
        if (hasPerm(ctx, permission)) {
            action()
        } else {
            pending = action
            launcher.launch(permission)
        }
    }
}

private fun ImageProxy.toJpeg(quality: Int): ByteArray? {
    val w = width
    val h = height
    val yP = planes[0]
    val uP = planes[1]
    val vP = planes[2]
    val nv21 = ByteArray(w * h * 3 / 2)
    val yBuf = yP.buffer
    var pos = 0
    for (row in 0 until h) {
        yBuf.position(row * yP.rowStride)
        yBuf.get(nv21, pos, w)
        pos += w
    }
    val uBuf = uP.buffer
    val vBuf = vP.buffer
    val rs = uP.rowStride
    val ps = uP.pixelStride
    for (row in 0 until h / 2) {
        for (col in 0 until w / 2) {
            val idx = row * rs + col * ps
            nv21[pos++] = vBuf.get(idx)
            nv21[pos++] = uBuf.get(idx)
        }
    }
    val out = ByteArrayOutputStream()
    YuvImage(nv21, ImageFormat.NV21, w, h, null).compressToJpeg(Rect(0, 0, w, h), quality, out)
    return out.toByteArray()
}

/** Aperçu de la caméra frontale + envoi d'images JPEG (environ 9 par seconde). */
@Composable
fun LocalCamera(modifier: Modifier, onFrame: (ByteArray, Int) -> Unit) {
    val ctx = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(ctx).apply { scaleType = PreviewView.ScaleType.FILL_CENTER } }
    val cb by rememberUpdatedState(onFrame)

    DisposableEffect(owner) {
        val executor = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(ctx)
        var provider: ProcessCameraProvider? = null
        var last = 0L
        future.addListener({
            try {
                val p = future.get()
                provider = p
                val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                val analysis = ImageAnalysis.Builder()
                    .setTargetResolution(Size(320, 240))
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                analysis.setAnalyzer(executor) { img ->
                    try {
                        val now = System.currentTimeMillis()
                        if (now - last >= 110) {
                            last = now
                            val j = img.toJpeg(55)
                            if (j != null) cb(j, img.imageInfo.rotationDegrees)
                        }
                    } catch (_: Exception) {
                    } finally {
                        img.close()
                    }
                }
                p.unbindAll()
                p.bindToLifecycle(owner, CameraSelector.DEFAULT_FRONT_CAMERA, preview, analysis)
            } catch (e: Exception) {
                Journal.add("Caméra indisponible : ${e.message}")
            }
        }, ContextCompat.getMainExecutor(ctx))
        onDispose {
            try { provider?.unbindAll() } catch (_: Exception) {}
            executor.shutdown()
        }
    }
    AndroidView(factory = { previewView }, modifier = modifier)
}
