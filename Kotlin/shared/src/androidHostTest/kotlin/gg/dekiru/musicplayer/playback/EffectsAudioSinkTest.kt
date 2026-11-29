package gg.dekiru.musicplayer.playback

import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.exoplayer.audio.AudioSink
import gg.dekiru.musicplayer.playback.effects.AudioEffects
import gg.dekiru.musicplayer.playback.effects.EqualizerChain
import gg.dekiru.musicplayer.playback.effects.EqualizerPreset
import java.lang.reflect.Proxy
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotSame
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * The effects for high-resolution audio, done in front of the audio sink:
 * conversion to float, the equaliser and visualiser, and offering a buffer
 * again when the sink did not take it all.
 */
class EffectsAudioSinkTest {

    /** What the sink behind [EffectsAudioSink] was given, and how it answers each buffer. */
    private class FakeSink {
        val configs = mutableListOf<AudioSink.AudioSinkConfig>()
        var failConfigure = false

        /** Every buffer offered: the object, and the floats left in it at that moment. */
        val offered = mutableListOf<ByteBuffer>()
        val offeredFloats = mutableListOf<FloatArray>()
        val offeredTimes = mutableListOf<Long>()

        /** How to answer the coming calls (bytes to take, then whether all is taken); none left: take everything. */
        val answers = ArrayDeque<Pair<Int, Boolean>>()
        var flushes = 0
        var resets = 0

        val sink: AudioSink = Proxy.newProxyInstance(AudioSink::class.java.classLoader, arrayOf(AudioSink::class.java)) { _, method, args ->
            when (method.name) {
                "configure" -> {
                    val config = args[0] as AudioSink.AudioSinkConfig
                    if (failConfigure) throw AudioSink.ConfigurationException("refused", config.format)
                    configs += config
                    null
                }
                "handleBuffer" -> {
                    val buffer = args[0] as ByteBuffer
                    offered += buffer
                    offeredTimes += args[1] as Long
                    offeredFloats += if (buffer.order() == ByteOrder.nativeOrder() && buffer.remaining() % 4 == 0) {
                        FloatArray(buffer.remaining() / 4) { buffer.getFloat(buffer.position() + it * 4) }
                    } else FloatArray(0)
                    val (take, done) = answers.removeFirstOrNull() ?: (buffer.remaining() to true)
                    buffer.position(buffer.position() + take)
                    done
                }
                "flush" -> { flushes++; null }
                "reset" -> { resets++; null }
                else -> when (method.returnType) {
                    java.lang.Boolean.TYPE -> false
                    java.lang.Long.TYPE -> 0L
                    java.lang.Integer.TYPE -> 0
                    else -> null
                }
            }
        } as AudioSink
    }

    private val effects = AudioEffects()
    private val fake = FakeSink()
    private val processor = TetsubiAudioProcessor(effects)
    private val sink = EffectsAudioSink(fake.sink, processor, effects)

    private fun pcm(encoding: Int, channels: Int = 2, rate: Int = 48000, mask: Int = Format.NO_VALUE): Format =
        Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setPcmEncoding(encoding).setChannelCount(channels)
            .setSampleRate(rate).setChannelMask(mask).build()

    private fun config(format: Format) = AudioSink.AudioSinkConfig.Builder(format).build()

    private fun pcm24(vararg values: Int): ByteBuffer {
        val b = ByteBuffer.allocateDirect(values.size * 3).order(ByteOrder.nativeOrder())
        for (v in values) { b.put(v.toByte()); b.put((v shr 8).toByte()); b.put((v shr 16).toByte()) }
        return b.apply { flip() }
    }

    private fun pcm32(vararg values: Int): ByteBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.LITTLE_ENDIAN).apply { values.forEach { putInt(it) }; flip() }

    private fun pcmFloat(vararg values: Float): ByteBuffer =
        ByteBuffer.allocateDirect(values.size * 4).order(ByteOrder.nativeOrder()).apply { values.forEach { putFloat(it) }; flip() }

    /** A 24-bit stereo tone with something in the bass for the equaliser to work on. */
    private fun tone24(frames: Int, channels: Int = 2, from: Int = 0): IntArray =
        IntArray(frames * channels) { i ->
            val f = from + i / channels
            val c = i % channels
            (2_000_000 * kotlin.math.sin(2 * Math.PI * (60 + 40 * c) * f / 48000.0)).toInt()
        }

    private fun bassBoost() = effects.setEqualizer(true, EqualizerPreset.BASS_BOOST.gains!!)

    @Test
    @Suppress("DEPRECATION") // the buffer size override is deprecated, but must still be carried over
    fun twentyFourBitReachesTheSinkAsFloatExactly() {
        val format = Format.Builder().setSampleMimeType(MimeTypes.AUDIO_RAW).setPcmEncoding(C.ENCODING_PCM_24BIT)
            .setChannelCount(6).setSampleRate(96000).setChannelMask(0xFC).setEncoderDelay(7).setEncoderPadding(9).build()
        sink.configure(AudioSink.AudioSinkConfig.Builder(format).setPreferredBufferSizeOverride(4096).build())

        val given = fake.configs.single()
        assertEquals(C.ENCODING_PCM_FLOAT, given.format.pcmEncoding)
        assertEquals(MimeTypes.AUDIO_RAW, given.format.sampleMimeType)
        assertEquals(6, given.format.channelCount)
        assertEquals(96000, given.format.sampleRate)
        assertEquals(0xFC, given.format.channelMask)
        assertEquals(7, given.format.encoderDelay)
        assertEquals(9, given.format.encoderPadding)
        assertEquals(4096, given.preferredBufferSizeOverride)

        val values = intArrayOf(0x123456, -1, -0x800000, 0x7FFFFF, 0, 1)
        val source = pcm24(*values)
        assertTrue(sink.handleBuffer(source, 1_000, 1))
        assertEquals(ByteOrder.nativeOrder(), fake.offered.single().order())
        assertContentEquals(FloatArray(6) { values[it] / 8_388_608f }, fake.offeredFloats.single())
        assertEquals(listOf(1_000L), fake.offeredTimes)
        assertEquals(source.limit(), source.position())
        // Every 24-bit value survives the trip through float.
        assertContentEquals(values, IntArray(6) { (fake.offeredFloats.single()[it] * 8_388_608f).toInt() })
    }

    @Test
    fun thirtyTwoBitAndFloatReachTheSinkAsFloat() {
        sink.configure(config(pcm(C.ENCODING_PCM_32BIT)))
        assertEquals(C.ENCODING_PCM_FLOAT, fake.configs.last().format.pcmEncoding)
        val values = intArrayOf(Int.MIN_VALUE, Int.MAX_VALUE, 0x12345678, -256)
        assertTrue(sink.handleBuffer(pcm32(*values), 0, 1))
        assertContentEquals(FloatArray(4) { (values[it] / 2_147_483_648.0).toFloat() }, fake.offeredFloats.last())

        sink.configure(config(pcm(C.ENCODING_PCM_FLOAT)))
        assertEquals(C.ENCODING_PCM_FLOAT, fake.configs.last().format.pcmEncoding)
        val floats = floatArrayOf(0.25f, -1f, 1.5f, 1e-9f)
        val source = pcmFloat(*floats)
        assertTrue(sink.handleBuffer(source, 0, 1))
        assertNotSame(source, fake.offered.last())
        assertContentEquals(floats, fake.offeredFloats.last())
    }

    @Test
    fun sixteenBitAndOtherAudioGoStraightToTheSink() {
        val others = listOf(
            pcm(C.ENCODING_PCM_16BIT),
            pcm(C.ENCODING_PCM_24BIT_BIG_ENDIAN),
            pcm(C.ENCODING_PCM_32BIT_BIG_ENDIAN),
            Format.Builder().setSampleMimeType(MimeTypes.AUDIO_AC3).setChannelCount(6).setSampleRate(48000).build(),
        )
        for (format in others) {
            val config = config(format)
            sink.configure(config)
            assertSame(config, fake.configs.last())
            val source = ByteBuffer.allocateDirect(12).order(ByteOrder.nativeOrder())
            fake.answers += 4 to false
            assertFalse(sink.handleBuffer(source, 5_000, 1))
            assertSame(source, fake.offered.last())
            assertEquals(4, source.position()) // the sink's own progress shows on the buffer
            assertTrue(sink.handleBuffer(source, 5_000, 1))
            assertSame(source, fake.offered.last())
            assertEquals(12, source.position())
            // The time is noted for the processor inside the sink.
            assertEquals(5_000L, processor.inputTimeUs)
        }
    }

    @Test
    fun aBufferTheSinkRefusesIsOfferedAgainUnchangedAndFilteredOnce() {
        bassBoost()
        sink.configure(config(pcm(C.ENCODING_PCM_24BIT)))
        val first = tone24(256)
        val second = tone24(256, from = 256)
        val source = pcm24(*first)

        fake.answers += 0 to false
        fake.answers += 0 to false
        assertFalse(sink.handleBuffer(source, 0, 1))
        assertEquals(0, source.position())
        assertFalse(sink.handleBuffer(source, 0, 1))
        assertEquals(0, source.position())
        assertTrue(sink.handleBuffer(source, 0, 1))
        assertEquals(source.limit(), source.position())
        assertEquals(3, fake.offered.size)
        assertSame(fake.offered[0], fake.offered[1])
        assertSame(fake.offered[0], fake.offered[2])
        assertContentEquals(fake.offeredFloats[0], fake.offeredFloats[1])
        assertContentEquals(fake.offeredFloats[0], fake.offeredFloats[2])

        assertTrue(sink.handleBuffer(pcm24(*second), 0, 1))

        // One pass of the equaliser over both buffers in turn: a second pass over the first buffer would
        // have changed its samples or left other filter memory for the second.
        val chain = EqualizerChain().apply { configure(EqualizerPreset.BASS_BOOST.gains!!, 48000, 2) }
        val expectedFirst = FloatArray(first.size) { first[it] / 8_388_608f }.also { chain.process(it, 256) }
        val expectedSecond = FloatArray(second.size) { second[it] / 8_388_608f }.also { chain.process(it, 256) }
        assertContentEquals(expectedFirst, fake.offeredFloats[0])
        assertContentEquals(expectedSecond, fake.offeredFloats[3])
    }

    @Test
    fun aHalfTakenBufferCarriesOnWhereTheSinkLeftOff() {
        sink.configure(config(pcm(C.ENCODING_PCM_24BIT)))
        val values = intArrayOf(100, 200, 300, 400)
        val source = pcm24(*values)
        fake.answers += 8 to false
        assertFalse(sink.handleBuffer(source, 0, 1))
        assertEquals(0, source.position())
        assertTrue(sink.handleBuffer(source, 0, 1))
        assertEquals(source.limit(), source.position())
        assertSame(fake.offered[0], fake.offered[1])
        assertContentEquals(FloatArray(4) { values[it] / 8_388_608f }, fake.offeredFloats[0])
        assertContentEquals(floatArrayOf(300 / 8_388_608f, 400 / 8_388_608f), fake.offeredFloats[1])
    }

    @Test
    fun flushResetAndConfigureDropAPendingBuffer() {
        val drops = listOf<() -> Unit>({ sink.flush() }, { sink.reset() }, { sink.configure(config(pcm(C.ENCODING_PCM_24BIT))) })
        sink.configure(config(pcm(C.ENCODING_PCM_24BIT)))
        for (drop in drops) {
            // The decoder may hand out the same buffer object again after a seek, with other audio in it.
            val source = pcm24(1, 2, 3, 4)
            fake.answers += 6 to false
            assertFalse(sink.handleBuffer(source, 0, 1))
            drop()
            source.clear()
            source.put(pcm24(50, 60, 70, 80)).flip()
            assertTrue(sink.handleBuffer(source, 0, 1))
            assertContentEquals(FloatArray(4) { (50 + 10 * it) / 8_388_608f }, fake.offeredFloats.last())
        }
        assertEquals(1, fake.flushes)
        assertEquals(1, fake.resets)
    }

    @Test
    fun theEqualiserNowChangesTwentyFourBitAudio() {
        sink.configure(config(pcm(C.ENCODING_PCM_24BIT)))
        val values = tone24(512)
        val plain = FloatArray(values.size) { values[it] / 8_388_608f }

        assertTrue(sink.handleBuffer(pcm24(*values), 0, 1))
        assertContentEquals(plain, fake.offeredFloats.last())

        // Enabled but flat: still untouched.
        effects.setEqualizer(true, EqualizerPreset.FLAT.gains!!)
        assertTrue(sink.handleBuffer(pcm24(*values), 0, 1))
        assertContentEquals(plain, fake.offeredFloats.last())

        bassBoost()
        assertTrue(sink.handleBuffer(pcm24(*values), 0, 1))
        val boosted = fake.offeredFloats.last()
        assertEquals(plain.size, boosted.size)
        assertTrue(plain.indices.any { kotlin.math.abs(plain[it] - boosted[it]) > 0.01f })

        effects.setEqualizer(false, EqualizerPreset.BASS_BOOST.gains!!)
        assertTrue(sink.handleBuffer(pcm24(*values), 0, 1))
        assertContentEquals(plain, fake.offeredFloats.last())
    }

    @Test
    fun eightChannelsAreEachFilteredOnTheirOwn() {
        bassBoost()
        sink.configure(config(pcm(C.ENCODING_PCM_32BIT, channels = 8, mask = 0xFF)))
        assertEquals(8, fake.configs.last().format.channelCount)
        val values = tone24(300, channels = 8)
        assertTrue(sink.handleBuffer(pcm32(*IntArray(values.size) { values[it] shl 8 }), 0, 1))
        val chain = EqualizerChain().apply { configure(EqualizerPreset.BASS_BOOST.gains!!, 48000, 8) }
        val expected = FloatArray(values.size) { ((values[it] shl 8) / 2_147_483_648.0).toFloat() }.also { chain.process(it, 300) }
        assertContentEquals(expected, fake.offeredFloats.last())
    }

    @Test
    fun theVisualiserGetsTheFirstChannelOfHighResolutionAudio() {
        sink.configure(config(pcm(C.ENCODING_PCM_24BIT, rate = 96000)))
        val values = tone24(64)
        val out = FloatArray(64)

        assertTrue(sink.handleBuffer(pcm24(*values), 0, 1))
        assertFalse(effects.samples.read(out)) // nothing is copied while no visualiser shows

        effects.setVisualizerActive(true)
        fake.answers += 0 to false
        val source = pcm24(*values)
        assertFalse(sink.handleBuffer(source, 2_000_000, 1))
        assertTrue(sink.handleBuffer(source, 2_000_000, 1))
        assertEquals(96000, effects.samples.sampleRate)
        assertTrue(effects.samples.read(out))
        assertContentEquals(FloatArray(64) { values[it * 2] / 8_388_608f }, out)
        // Copied once, although the buffer was offered twice.
        assertFalse(effects.samples.read(FloatArray(65)))

        // With the equaliser on, the bars show the filtered sound.
        bassBoost()
        assertTrue(sink.handleBuffer(pcm24(*values), 2_100_000, 1))
        assertTrue(effects.samples.read(out))
        assertContentEquals(FloatArray(64) { fake.offeredFloats.last()[it * 2] }, out)
    }

    @Test
    fun aRefusedFormatLeavesTheOldOneInPlace() {
        sink.configure(config(pcm(C.ENCODING_PCM_24BIT)))
        fake.failConfigure = true
        assertFailsWith<AudioSink.ConfigurationException> { sink.configure(config(pcm(C.ENCODING_PCM_16BIT))) }
        // Still 24-bit audio to this sink: converted, not passed on as it is.
        val source = pcm24(1, 2)
        assertTrue(sink.handleBuffer(source, 0, 1))
        assertNotSame(source, fake.offered.last())
        assertContentEquals(floatArrayOf(1 / 8_388_608f, 2 / 8_388_608f), fake.offeredFloats.last())

        fake.failConfigure = false
        sink.configure(config(pcm(C.ENCODING_PCM_16BIT)))
        fake.failConfigure = true
        assertFailsWith<AudioSink.ConfigurationException> { sink.configure(config(pcm(C.ENCODING_PCM_24BIT))) }
        val sixteen = ByteBuffer.allocateDirect(4).order(ByteOrder.nativeOrder())
        assertTrue(sink.handleBuffer(sixteen, 0, 1))
        assertSame(sixteen, fake.offered.last())
    }

    @Test
    fun bytesPastTheLastWholeFrameAreDropped() {
        sink.configure(config(pcm(C.ENCODING_PCM_24BIT)))
        val source = ByteBuffer.allocateDirect(8).order(ByteOrder.nativeOrder())
        source.put(pcm24(10, 20)).put(1).put(2).flip()
        assertTrue(sink.handleBuffer(source, 0, 1))
        assertContentEquals(floatArrayOf(10 / 8_388_608f, 20 / 8_388_608f), fake.offeredFloats.last())
        assertEquals(8, source.position())

        // An empty buffer is an empty buffer to the sink too.
        val empty = ByteBuffer.allocateDirect(0)
        assertTrue(sink.handleBuffer(empty, 0, 1))
        assertEquals(0, fake.offered.last().remaining())
    }

    @Test
    fun aBufferPartWayInIsReadFromItsPosition() {
        sink.configure(config(pcm(C.ENCODING_PCM_24BIT)))
        val source = pcm24(1, 2, 3, 4, 5, 6)
        source.position(6).limit(12)
        assertTrue(sink.handleBuffer(source, 0, 1))
        assertContentEquals(floatArrayOf(3 / 8_388_608f, 4 / 8_388_608f), fake.offeredFloats.last())
        assertEquals(12, source.position())
    }
}
