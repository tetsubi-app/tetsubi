package gg.dekiru.musicplayer.playback

import android.content.Context
import android.os.Handler
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.audio.AudioRendererEventListener
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import gg.dekiru.musicplayer.playback.effects.AudioEffects
import gg.dekiru.musicplayer.playback.effects.EqualizerChain
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.Volatile

/**
 * The equaliser and the visualiser's feed for one audio path, on float
 * samples: follows the settings in [AudioEffects], filters a buffer when
 * the equaliser is on (Flat counts as off) and copies the first channel
 * into [AudioEffects.samples] while a visualiser is showing.
 * [TetsubiAudioProcessor] (16-bit audio) and [EffectsAudioSink]
 * (high-resolution audio) each have their own, so neither path's filter
 * memory leaks into the other. One audio thread uses it; nothing here
 * allocates per buffer.
 */
internal class EffectsStage(private val effects: AudioEffects) {

    private val chain = EqualizerChain()

    /** The equaliser version the filters were built for (−1: rebuild). */
    private var eqVersion = -1
    private var eqOn = false

    /** Whether the last buffer was filtered (so the filters start clean when filtering starts). */
    private var equalising = false

    /** True while a visualiser is showing: the buffer is to be copied with [show]. */
    val visualising: Boolean get() = effects.visualizerActive

    /** Call once per buffer: picks up equaliser changes, and says whether the buffer is to be filtered with [equalise]. */
    fun begin(sampleRate: Int, channels: Int): Boolean {
        // One volatile read.
        val state = effects.equalizer
        if (state.version != eqVersion) {
            eqVersion = state.version
            eqOn = state.enabled
            chain.configure(state.gains, sampleRate, channels)
        }
        val equalise = eqOn && !chain.isFlat
        // Old filter memory would pop when filtering starts again.
        if (equalise && !equalising) chain.reset()
        equalising = equalise
        return equalise
    }

    /** Filters [frames] frames of interleaved samples in place. */
    fun equalise(samples: FloatArray, frames: Int) = chain.process(samples, frames)

    /** Gives the visualiser [frames] samples of one channel ([sample] returns the one for a frame), stamped with [timeUs]. */
    inline fun show(sampleRate: Int, timeUs: Long, frames: Int, sample: (Int) -> Float) {
        val ring = effects.samples
        ring.beginBlock(sampleRate, timeUs.takeIf { it != C.TIME_UNSET })
        for (f in 0 until frames) ring.put(sample(f))
        ring.endBlock()
    }

    /** New stream or seek: rebuild the filters for the (maybe new) format and forget the old sound. */
    fun flush() {
        eqVersion = -1
        chain.reset()
    }

    fun reset() {
        eqVersion = -1
        eqOn = false
        equalising = false
    }
}

/**
 * The equaliser and visualiser inside ExoPlayer (as iOS's audio tap) for
 * 16-bit audio: runs on the decoded audio just before it goes to the
 * speaker. With the equaliser on it filters the sound; while a visualiser
 * is showing it copies the first channel into [AudioEffects.samples] for
 * the bars. Otherwise the audio passes through untouched (Flat counts as
 * off).
 *
 * It stays switched in whatever the settings, so turning effects on or off
 * never rebuilds the audio output, and gapless playback keeps working.
 * High-resolution audio (24-bit, 32-bit, float) never gets here: with float
 * output on, the audio sink leaves its processors out for that audio, so
 * [EffectsAudioSink] runs the same effects on it before the sink.
 * Runs on ExoPlayer's playback thread: reads the settings from
 * [AudioEffects] without locks, and allocates only when a bigger buffer
 * than before arrives.
 */
@UnstableApi
class TetsubiAudioProcessor(effects: AudioEffects) : BaseAudioProcessor() {

    private val stage = EffectsStage(effects)

    /** Float copy of a buffer while equalising. */
    private var scratch = FloatArray(0)

    /** Presentation time (µs) of the buffer being played in, set by [EffectsAudioSink]. */
    @Volatile
    var inputTimeUs: Long = C.TIME_UNSET

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat =
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT, C.ENCODING_PCM_FLOAT -> inputAudioFormat
            // Not ours to touch: switched out, the audio goes round it.
            else -> AudioFormat.NOT_SET
        }

    /** New stream or seek: rebuild the filters for the (maybe new) format and forget the old sound. */
    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        stage.flush()
    }

    override fun onReset() {
        stage.reset()
        scratch = FloatArray(0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val size = inputBuffer.remaining()
        if (size == 0) return
        // PCM is in the device's byte order; make sure reads see it that way.
        if (inputBuffer.order() != ByteOrder.nativeOrder()) inputBuffer.order(ByteOrder.nativeOrder())
        val format = inputAudioFormat
        val channels = format.channelCount
        val frames = size / format.bytesPerFrame
        val isFloat = format.encoding == C.ENCODING_PCM_FLOAT
        val sampleBytes = if (isFloat) 4 else 2

        val equalise = stage.begin(format.sampleRate, channels)
        val visualise = stage.visualising
        val output = replaceOutputBuffer(size)
        val start = inputBuffer.position()

        if (!equalise) {
            if (visualise) {
                val step = format.bytesPerFrame
                stage.show(format.sampleRate, inputTimeUs, frames) { f ->
                    val at = start + f * step
                    if (isFloat) inputBuffer.getFloat(at) else inputBuffer.getShort(at) / 32768f
                }
            }
            output.put(inputBuffer)
            output.flip()
            return
        }

        val count = frames * channels
        if (scratch.size < count) scratch = FloatArray(count)
        for (i in 0 until count) {
            val at = start + i * sampleBytes
            scratch[i] = if (isFloat) inputBuffer.getFloat(at) else inputBuffer.getShort(at) / 32768f
        }
        stage.equalise(scratch, frames)
        for (i in 0 until count) {
            if (isFloat) output.putFloat(scratch[i]) else output.putShort(EqualizerChain.toPcm16(scratch[i]))
        }
        if (visualise) stage.show(format.sampleRate, inputTimeUs, frames) { f -> scratch[f * channels] }
        // Any odd bytes past the last whole frame go through as they are.
        for (i in start + count * sampleBytes until inputBuffer.limit()) output.put(inputBuffer.get(i))
        inputBuffer.position(inputBuffer.limit())
        output.flip()
    }
}

/**
 * The audio output with the effects for high-resolution audio, and timing
 * for the visualiser.
 *
 * With float output on, the audio sink sends 24-bit, 32-bit and float PCM
 * to the audio track as float and leaves its own processors (so
 * [TetsubiAudioProcessor]) out for that audio. So this does that part
 * before the sink: it turns each such buffer into float samples (scaled as
 * the sink would have), runs the equaliser and feeds the visualiser, and
 * hands the sink float audio. 16-bit audio and anything that is not PCM go
 * to the sink as they come, and [TetsubiAudioProcessor] does the 16-bit
 * work inside it.
 *
 * It also notes the presentation time of each buffer going in (to stamp
 * the samples copied for the visualiser) and the position being heard, so
 * the bars follow the music rather than the audio buffered ahead of it.
 * Runs on ExoPlayer's playback thread, and allocates only when a bigger
 * buffer than before arrives.
 */
@UnstableApi
internal class EffectsAudioSink(
    sink: AudioSink,
    private val processor: TetsubiAudioProcessor,
    private val effects: AudioEffects,
) : ForwardingAudioSink(sink) {

    private val stage = EffectsStage(effects)

    /** The encoding of the high-resolution audio coming in, or [C.ENCODING_INVALID]: buffers go to the sink as they are. */
    private var encoding = C.ENCODING_INVALID
    private var channels = 0
    private var sampleRate = 0

    /** A buffer's samples as float. */
    private var samples = FloatArray(0)

    /** The float audio handed to the sink in place of a high-resolution buffer. */
    private var converted: ByteBuffer = ByteBuffer.allocateDirect(0).order(ByteOrder.nativeOrder())

    /** The buffer [converted] was made from, until the sink has taken all of it. */
    private var pendingSource: ByteBuffer? = null

    override fun configure(audioSinkConfig: AudioSink.AudioSinkConfig) {
        val format = audioSinkConfig.format
        val highResolution = format.sampleMimeType == MimeTypes.AUDIO_RAW &&
            isHighResolution(format.pcmEncoding) && format.channelCount > 0 && format.sampleRate > 0
        // The sink first: if it refuses the format, what is remembered here stays with the audio still playing.
        super.configure(if (highResolution) asFloat(audioSinkConfig) else audioSinkConfig)
        encoding = if (highResolution) format.pcmEncoding else C.ENCODING_INVALID
        channels = format.channelCount
        sampleRate = format.sampleRate
        pendingSource = null
        stage.flush()
    }

    override fun handleBuffer(buffer: ByteBuffer, presentationTimeUs: Long, encodedAccessUnitCount: Int): Boolean {
        if (encoding == C.ENCODING_INVALID) {
            processor.inputTimeUs = presentationTimeUs
            return super.handleBuffer(buffer, presentationTimeUs, encodedAccessUnitCount)
        }
        // The sink may take only part of a buffer and ask for it again: it must then get the same converted
        // buffer, where it left off, and the audio must not go through the filters a second time.
        if (pendingSource !== buffer) {
            convert(buffer, presentationTimeUs)
            pendingSource = buffer
        }
        if (!super.handleBuffer(converted, presentationTimeUs, encodedAccessUnitCount)) return false
        buffer.position(buffer.limit())
        pendingSource = null
        return true
    }

    /** Seek or stop: what the sink had not taken yet is dropped with the rest, and the filters forget the old sound. */
    override fun flush() {
        pendingSource = null
        stage.flush()
        super.flush()
    }

    override fun reset() {
        pendingSource = null
        stage.flush()
        stage.reset()
        super.reset()
    }

    override fun getCurrentPositionUs(sourceEnded: Boolean): Long {
        val position = super.getCurrentPositionUs(sourceEnded)
        if (position != AudioSink.CURRENT_POSITION_NOT_SET && effects.visualizerActive) effects.reportPosition(position)
        return position
    }

    /** Fills [converted] with [source]'s whole frames as float, with the effects applied. [source] is left as it is. */
    private fun convert(source: ByteBuffer, timeUs: Long) {
        val sampleBytes = if (encoding == C.ENCODING_PCM_24BIT) 3 else 4
        // Bytes past the last whole frame (PCM has none) are dropped: they are not a whole sample for every channel.
        val frames = source.remaining() / (sampleBytes * channels)
        val count = frames * channels
        if (samples.size < count) samples = FloatArray(count)
        if (converted.capacity() < count * 4) converted = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder())
        val start = source.position()
        // The same scaling as the sink's own conversion to float, so with the effects off nothing changes.
        when (encoding) {
            C.ENCODING_PCM_24BIT -> for (i in 0 until count) {
                val at = start + i * 3
                val value = (source.get(at).toInt() and 0xFF) or ((source.get(at + 1).toInt() and 0xFF) shl 8) or (source.get(at + 2).toInt() shl 16)
                samples[i] = value / 8_388_608f
            }
            C.ENCODING_PCM_32BIT -> for (i in 0 until count) {
                val at = start + i * 4
                val value = (source.get(at).toInt() and 0xFF) or ((source.get(at + 1).toInt() and 0xFF) shl 8) or
                    ((source.get(at + 2).toInt() and 0xFF) shl 16) or (source.get(at + 3).toInt() shl 24)
                samples[i] = (value * PCM_32BIT_TO_FLOAT).toFloat()
            }
            else -> {
                // Float PCM is in the device's byte order; make sure reads see it that way.
                val order = source.order()
                source.order(ByteOrder.nativeOrder())
                for (i in 0 until count) samples[i] = source.getFloat(start + i * 4)
                source.order(order)
            }
        }
        if (stage.begin(sampleRate, channels)) stage.equalise(samples, frames)
        if (stage.visualising) stage.show(sampleRate, timeUs, frames) { f -> samples[f * channels] }
        converted.clear()
        for (i in 0 until count) converted.putFloat(samples[i])
        converted.flip()
    }

    private companion object {
        const val PCM_32BIT_TO_FLOAT = 1.0 / 2_147_483_648.0

        /**
         * The PCM the sink plays as float when float output is on. The
         * big-endian kinds are left to the sink: no decoder here makes them.
         */
        fun isHighResolution(pcmEncoding: Int): Boolean =
            pcmEncoding == C.ENCODING_PCM_24BIT || pcmEncoding == C.ENCODING_PCM_32BIT || pcmEncoding == C.ENCODING_PCM_FLOAT

        /** [config] with float PCM as the format; everything else (channels, rate, channel mask, gapless trim) is kept. */
        @Suppress("DEPRECATION") // the buffer size override is deprecated, but a renderer may still set it
        fun asFloat(config: AudioSink.AudioSinkConfig): AudioSink.AudioSinkConfig {
            val format: Format = config.format.buildUpon().setPcmEncoding(C.ENCODING_PCM_FLOAT).build()
            return AudioSink.AudioSinkConfig.Builder(format)
                .setPreferredBufferSizeOverride(config.preferredBufferSizeOverride)
                .setOutputChannelMapping(config.outputChannelMapping)
                .setTimeline(config.timeline)
                .setMediaPeriodId(config.mediaPeriodId)
                .build()
        }
    }
}

/**
 * ExoPlayer's usual renderers, with the equaliser and visualiser working
 * with [effects]: [TetsubiAudioProcessor] in the audio output
 * (`DefaultAudioSink`) for 16-bit audio, and [EffectsAudioSink] around it
 * for high-resolution audio. ALAC is decoded by
 * audioDEK ([AudioDekAudioRenderer]), which comes before the MediaCodec
 * audio renderer, and MediaCodec is given no ALAC decoders at all (a device
 * may list one that fails, or none), so ALAC is never handed to it.
 */
@UnstableApi
fun effectsRenderersFactory(context: Context, effects: AudioEffects): DefaultRenderersFactory =
    object : DefaultRenderersFactory(context) {
        override fun buildAudioRenderers(
            context: Context,
            extensionRendererMode: Int,
            mediaCodecSelector: MediaCodecSelector,
            enableDecoderFallback: Boolean,
            audioSink: AudioSink,
            eventHandler: Handler,
            eventListener: AudioRendererEventListener,
            out: ArrayList<Renderer>,
        ) {
            // First, so for ALAC it wins even if another renderer also claimed it.
            out.add(AudioDekAudioRenderer(eventHandler, eventListener, audioSink))
            super.buildAudioRenderers(context, extensionRendererMode, mediaCodecSelector, enableDecoderFallback, audioSink, eventHandler, eventListener, out)
        }

        override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioOutputPlaybackParams: Boolean): AudioSink {
            val processor = TetsubiAudioProcessor(effects)
            val sink = DefaultAudioSink.Builder(context)
                .setEnableFloatOutput(enableFloatOutput)
                .setEnableAudioOutputPlaybackParameters(enableAudioOutputPlaybackParams)
                .setAudioProcessors(arrayOf(processor))
                .build()
            return EffectsAudioSink(sink, processor, effects)
        }
    }.setMediaCodecSelector(withoutAlac(MediaCodecSelector.DEFAULT))
        // 24- and 32-bit PCM (audioDEK's 24-bit ALAC, 24-bit FLAC) reaches the audio track as float: a float32 holds
        // every 24-bit sample exactly, whereas ExoPlayer's default would cut it to 16 bits. 16-bit stays 16-bit.
        // The sink then skips its processors for that audio, which is why EffectsAudioSink does the effects for it.
        .setEnableAudioFloatOutput(true)

/** [base] without any decoder for ALAC: the MediaCodec renderer then cannot claim it. */
@UnstableApi
fun withoutAlac(base: MediaCodecSelector): MediaCodecSelector = MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
    if (mimeType.equals(MimeTypes.AUDIO_ALAC, ignoreCase = true)) emptyList() else base.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
}
