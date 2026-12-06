package com.shaurma.vpn

import android.content.Context
import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.util.AttributeSet
import android.view.Surface
import android.view.TextureView

/** Зацикленное видео без звука на весь экран (cover). Используется в режиме «Недрочабрь». */
class VideoBg(ctx: Context, attrs: AttributeSet? = null) : TextureView(ctx, attrs), TextureView.SurfaceTextureListener {
    private var mp: MediaPlayer? = null
    private var res = 0
    private var surface: Surface? = null

    init { surfaceTextureListener = this }

    fun play(rawName: String) {
        val id = resources.getIdentifier(rawName, "raw", context.packageName)
        if (id == 0) return
        res = id
        start()
    }

    fun stop() {
        res = 0
        release()
    }

    private fun release() {
        runCatching { mp?.stop() }
        runCatching { mp?.release() }
        mp = null
    }

    private fun start() {
        val s = surface ?: return
        if (res == 0) return
        release()
        try {
            val afd = resources.openRawResourceFd(res)
            mp = MediaPlayer().apply {
                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                afd.close()
                setSurface(s)
                isLooping = true
                setVolume(0f, 0f)
                setOnVideoSizeChangedListener { _, w, h -> cover(w, h) }
                setOnPreparedListener { it.start() }
                prepareAsync()
            }
        } catch (_: Exception) {
            release()
        }
    }

    private fun cover(vw: Int, vh: Int) {
        if (vw == 0 || vh == 0 || width == 0 || height == 0) return
        val sx = width.toFloat() / vw; val sy = height.toFloat() / vh
        val k = maxOf(sx, sy)
        val m = Matrix()
        m.setScale(vw * k / width, vh * k / height, width / 2f, height / 2f)
        setTransform(m)
    }

    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
        surface = Surface(st)
        start()
    }

    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {
        mp?.let { cover(it.videoWidth, it.videoHeight) }
    }

    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
        release(); surface?.release(); surface = null
        return true
    }

    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
}
