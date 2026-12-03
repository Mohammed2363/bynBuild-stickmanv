package com.gokux.stickwarrior

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Handler
import android.os.Looper
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.exp

/**
 * يولّد تأثيرات صوتية برمجيًا (موجات صوتية مباشرة) بدون أي ملفات صوت
 * خارجية — كل صوت عبارة عن نغمة قصيرة تُحسب رياضيًا وتُشغَّل فورًا.
 * (محدث بواسطة GokuX - الإصدار 2.0)
 */
object SoundUtil {
    private const val SAMPLE_RATE = 44100
    private val handler = Handler(Looper.getMainLooper())

    // كاش للـ AudioTrack عشان نقلل الـ Garbage Collection
    private var cachedTrack: AudioTrack? = null

    private fun playTone(frequency: Double, durationMs: Int, volume: Float = 0.5f, 
                         descending: Boolean = false, waveform: Waveform = Waveform.SINE) {
        // نشغل الصوت في Thread منفصل عشان ميعطلش الـ UI
        Thread {
            try {
                val numSamples = (durationMs / 1000.0 * SAMPLE_RATE).toInt().coerceAtLeast(1)
                val buffer = ShortArray(numSamples)
                for (i in 0 until numSamples) {
                    val progress = i.toDouble() / numSamples
                    // تغيير التردد لو الوضع "descending" أو "ascending"
                    val freq = when {
                        descending -> frequency * (1.0 - progress * 0.6)
                        else -> frequency
                    }
                    val angle = 2.0 * PI * i * freq / SAMPLE_RATE
                    
                    // توليد الموجة حسب النوع
                    val sample = when (waveform) {
                        Waveform.SINE -> sin(angle)
                        Waveform.SQUARE -> if (sin(angle) > 0) 1.0 else -1.0
                        Waveform.NOISE -> (Math.random() * 2 - 1)
                    }
                    
                    // تلاشي الصوت تدريجيًا (Fade Out) عشان مفيش صوت "طقة"
                    val fade = exp(-4.0 * progress) * (1.0 - progress).coerceIn(0.0, 1.0)
                    
                    buffer[i] = (sample * Short.MAX_VALUE * volume * fade).toInt().toShort()
                }

                // بناء الـ AudioTrack (لو مش موجود أو محتاج إعادة بناء)
                if (cachedTrack == null) {
                    cachedTrack = AudioTrack.Builder()
                        .setAudioAttributes(
                            AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_GAME)
                                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                                .build()
                        )
                        .setAudioFormat(
                            AudioFormat.Builder()
                                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                                .setSampleRate(SAMPLE_RATE)
                                .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                                .build()
                        )
                        .setBufferSizeInBytes(buffer.size * 2)
                        .setTransferMode(AudioTrack.MODE_STATIC)
                        .build()
                }
                
                val track = cachedTrack ?: return@Thread
                track.stop()
                track.flush()
                track.write(buffer, 0, buffer.size)
                track.play()
                
                // تنظيم إغلاق الـ Track بعد ما الصوت يخلص
                handler.postDelayed({
                    try {
                        track.stop()
                    } catch (_: Exception) {}
                }, (durationMs + 60).toLong())
                
            } catch (_: Exception) {
                // تجاهل أخطاء الصوت عشان اللعبة متقفش
            }
        }.start()
    }

    enum class Waveform { SINE, SQUARE, NOISE }

    // ===== الأصوات الأساسية =====
    fun punch() = playTone(180.0, 90, 0.5f, descending = true)
    fun hit() = playTone(110.0, 120, 0.6f, descending = true)
    fun jump() = playTone(500.0, 80, 0.3f)
    fun explosion() = playTone(80.0, 280, 0.6f, descending = true)
    fun powerUp() = playTone(650.0, 220, 0.4f)
    fun blast() = playTone(300.0, 260, 0.6f, descending = true)

    // ===== الأصوات الجديدة =====
    /** صوت ضربة قوية (Finisher) */
    fun criticalHit() {
        playTone(300.0, 150, 0.7f, descending = true, waveform = Waveform.SQUARE)
        handler.postDelayed({
            playTone(150.0, 200, 0.8f, descending = true)
        }, 100)
    }
    
    /** صوت الاندفاع (Dash) */
    fun dash() = playTone(800.0, 150, 0.4f, descending = true, waveform = Waveform.SINE)
    
    /** صوت الشفاء (Heal) */
    fun heal() = playTone(600.0, 300, 0.3f, descending = false, waveform = Waveform.SINE)

    /** نغمة الفوز (Victory) - بتعزف نغمة صاعدة */
    fun victory() {
        playTone(523.25, 150, 0.5f) // C5
        handler.postDelayed({ playTone(659.25, 150, 0.5f) }, 160) // E5
        handler.postDelayed({ playTone(783.99, 150, 0.5f) }, 320) // G5
        handler.postDelayed({ playTone(1046.50, 400, 0.5f) }, 480) // C6
    }

    /** نغمة الخسارة (Game Over) - نغمة هابطة */
    fun gameOver() {
        playTone(392.00, 250, 0.5f, descending = true) // G4
        handler.postDelayed({ playTone(329.63, 250, 0.5f, descending = true) }, 260) // E4
        handler.postDelayed({ playTone(261.63, 500, 0.5f, descending = true) }, 520) // C4
    }
}