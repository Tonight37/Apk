package com.example.remote

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.max

/**
 * Zero-dependency ISO BMFF (fragmented MP4 / fMP4) live muxer for H.264 Annex-B streams.
 *
 * Emits:
 * - Init segment (`ftyp` + `moov` containing `avc1`/`avcC`) as soon as SPS + PPS are seen.
 * - Single-sample media fragments (`moof` + `mdat`) with exact `tfdt` monotonic timestamps so
 *   browser Media Source Extensions (MSE) can play hardware H.264 at 30-60 FPS over plain HTTP LAN
 *   (where WebCodecs `VideoDecoder` is blocked by browser SecureContext rules).
 */
internal class Fmp4Muxer(
    private val width: Int,
    private val height: Int,
    targetFps: Int = 60,
) {
    private val timescale = 90_000
    private val clampedFps: Int = targetFps.coerceIn(5, 60)
    private val defaultFrameUs: Long = 1_000_000L / clampedFps
    private val defaultFrameTicks: Int = (timescale / clampedFps).coerceIn(750, 18_000)

    private var sps: ByteArray? = null
    private var pps: ByteArray? = null
    private var initEmitted = false
    private var seqNum = 1
    private var baseDecodeTimeTicks = 0L
    private var prevPtsUs = -1L

    val isInitialized: Boolean get() = initEmitted
    var lastSampleWasKeyFrame: Boolean = false
        private set
    val totalFragmentsEmitted: Int get() = (seqNum - 1).coerceAtLeast(0)

    fun codecString(): String {
        val s = sps ?: return "avc1.42E01F"
        if (s.size < 4) return "avc1.42E01F"
        return String.format(
            java.util.Locale.US,
            "avc1.%02X%02X%02X",
            s[1].toInt() and 0xFF,
            s[2].toInt() and 0xFF,
            s[3].toInt() and 0xFF,
        )
    }

    /**
     * Feeds a codec-config buffer (SPS/PPS Annex-B). Returns the `ftyp`+`moov` init segment bytes
     * the first time both SPS and PPS are available, or null if already emitted / incomplete.
     */
    fun feedCodecConfig(annexB: ByteArray): ByteArray? {
        for (nal in splitAnnexBNals(annexB)) {
            if (nal.isEmpty()) continue
            when (nal[0].toInt() and 0x1F) {
                7 -> if (sps == null || !sps.contentEquals(nal)) sps = nal
                8 -> if (pps == null || !pps.contentEquals(nal)) pps = nal
            }
        }
        return maybeEmitInit()
    }

    /**
     * Feeds an encoded H.264 Annex-B access unit with presentation time in microseconds.
     * Returns zero or more concatenated MP4 boxes (`ftyp+moov` if newly initialized, followed by
     * `moof+mdat` for this access unit), or null if waiting for SPS/PPS or keyframe.
     */
    fun feedFrame(annexB: ByteArray, ptsUs: Long, isKeyFrame: Boolean): ByteArray? {
        val nals = splitAnnexBNals(annexB)
        var detectedKey = isKeyFrame
        val sampleNals = ArrayList<ByteArray>(nals.size)
        var totalPayload = 0

        for (nal in nals) {
            if (nal.isEmpty()) continue
            when (nal[0].toInt() and 0x1F) {
                7 -> {
                    if (sps == null || (!initEmitted && !sps.contentEquals(nal))) sps = nal
                }
                8 -> {
                    if (pps == null || (!initEmitted && !pps.contentEquals(nal))) pps = nal
                }
                9, 12 -> {
                    // Drop AUD (9) and filler (12) NALs inside fMP4 AVCC samples for maximum MSE compatibility
                }
                5 -> {
                    detectedKey = true
                    sampleNals.add(nal)
                    totalPayload += 4 + nal.size
                }
                else -> {
                    sampleNals.add(nal)
                    totalPayload += 4 + nal.size
                }
            }
        }

        val initBytes = maybeEmitInit()
        if (!initEmitted || sampleNals.isEmpty()) {
            return initBytes
        }

        // Wait for an IDR keyframe as the very first sample after init segment.
        if (seqNum == 1 && !detectedKey) {
            return initBytes
        }

        lastSampleWasKeyFrame = detectedKey
        val maxFrameUs = max(750_000L, defaultFrameUs * 4L)
        val durationTicks = if (prevPtsUs < 0L || ptsUs <= prevPtsUs) {
            defaultFrameTicks
        } else {
            val deltaUs = (ptsUs - prevPtsUs).coerceIn(4_000L, maxFrameUs)
            max(1, ((deltaUs * timescale.toLong()) / 1_000_000L).toInt())
        }
        prevPtsUs = ptsUs

        val avccBuf = ByteBuffer.allocate(totalPayload).order(ByteOrder.BIG_ENDIAN)
        for (nal in sampleNals) {
            avccBuf.putInt(nal.size)
            avccBuf.put(nal)
        }
        val payload = avccBuf.array()

        val sampleFlags = if (detectedKey) 0x02000000 else 0x01010000
        val frag = buildFragment(
            sequenceNumber = seqNum,
            decodeTimeTicks = baseDecodeTimeTicks,
            sampleDuration = durationTicks,
            sampleFlags = sampleFlags,
            payload = payload,
        )
        seqNum++
        baseDecodeTimeTicks += durationTicks.toLong()

        return if (initBytes != null) {
            ByteArray(initBytes.size + frag.size).also { out ->
                System.arraycopy(initBytes, 0, out, 0, initBytes.size)
                System.arraycopy(frag, 0, out, initBytes.size, frag.size)
            }
        } else {
            frag
        }
    }

    private fun maybeEmitInit(): ByteArray? {
        if (initEmitted) return null
        val s = sps ?: return null
        val p = pps ?: return null
        initEmitted = true
        val ftyp = buildFtyp()
        val moov = buildMoov(s, p)
        return ByteArray(ftyp.size + moov.size).also { out ->
            System.arraycopy(ftyp, 0, out, 0, ftyp.size)
            System.arraycopy(moov, 0, out, ftyp.size, moov.size)
        }
    }

    private fun buildFtyp(): ByteArray {
        val baos = ByteArrayOutputStream(32)
        baos.writeAscii("isom")
        baos.writeBe32(0x00000200)
        baos.writeAscii("isom")
        baos.writeAscii("iso6")
        baos.writeAscii("avc1")
        baos.writeAscii("mp41")
        return box("ftyp", baos.toByteArray())
    }

    private fun buildMoov(spsBytes: ByteArray, ppsBytes: ByteArray): ByteArray {
        val mvhd = buildMvhd()
        val trak = buildTrak(spsBytes, ppsBytes)
        val mvex = buildMvex()
        return box("moov", mvhd, trak, mvex)
    }

    private fun buildMvhd(): ByteArray {
        val b = ByteBuffer.allocate(100).order(ByteOrder.BIG_ENDIAN)
        b.putInt(0) // version=0, flags=0
        b.putInt(0) // creation_time
        b.putInt(0) // modification_time
        b.putInt(timescale)
        b.putInt(0) // duration (0 for live stream)
        b.putInt(0x00010000) // rate = 1.0
        b.putShort(0x0100.toShort()) // volume = 1.0
        b.putShort(0) // reserved
        b.putInt(0); b.putInt(0) // reserved
        putIdentityMatrix(b)
        for (i in 0 until 6) b.putInt(0) // pre_defined
        b.putInt(2) // next_track_ID
        return box("mvhd", b.array())
    }

    private fun buildTrak(spsBytes: ByteArray, ppsBytes: ByteArray): ByteArray {
        return box("trak", buildTkhd(), buildMdia(spsBytes, ppsBytes))
    }

    private fun buildTkhd(): ByteArray {
        val b = ByteBuffer.allocate(84).order(ByteOrder.BIG_ENDIAN)
        b.putInt(0x00000003) // version=0, flags=3 (enabled | in_movie)
        b.putInt(0) // creation_time
        b.putInt(0) // modification_time
        b.putInt(1) // track_ID
        b.putInt(0) // reserved
        b.putInt(0) // duration
        b.putInt(0); b.putInt(0) // reserved
        b.putShort(0) // layer
        b.putShort(0) // alternate_group
        b.putShort(0) // volume
        b.putShort(0) // reserved
        putIdentityMatrix(b)
        b.putInt(width.coerceAtLeast(16) shl 16)
        b.putInt(height.coerceAtLeast(16) shl 16)
        return box("tkhd", b.array())
    }

    private fun buildMdia(spsBytes: ByteArray, ppsBytes: ByteArray): ByteArray {
        val mdhd = ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // version=0, flags=0
            putInt(0) // creation_time
            putInt(0) // modification_time
            putInt(timescale)
            putInt(0) // duration
            putShort(0x55C4.toShort()) // language = 'und'
            putShort(0) // pre_defined
        }.array()

        val nameBytes = "VideoHandler\u0000".toByteArray(Charsets.US_ASCII)
        val hdlr = ByteBuffer.allocate(24 + nameBytes.size).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // version=0, flags=0
            putInt(0) // pre_defined
            put("vide".toByteArray(Charsets.US_ASCII))
            putInt(0); putInt(0); putInt(0) // reserved
            put(nameBytes)
        }.array()

        return box("mdia", box("mdhd", mdhd), box("hdlr", hdlr), buildMinf(spsBytes, ppsBytes))
    }

    private fun buildMinf(spsBytes: ByteArray, ppsBytes: ByteArray): ByteArray {
        val vmhd = ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(1) // version=0, flags=1
            putShort(0) // graphicsmode
            putShort(0); putShort(0); putShort(0) // opcolor
        }.array()

        val url = box("url ", byteArrayOf(0, 0, 0, 1)) // self-contained
        val drefBody = ByteBuffer.allocate(8 + url.size).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // version=0, flags=0
            putInt(1) // entry_count
            put(url)
        }.array()
        val dinf = box("dinf", box("dref", drefBody))

        return box("minf", box("vmhd", vmhd), dinf, buildStbl(spsBytes, ppsBytes))
    }

    private fun buildStbl(spsBytes: ByteArray, ppsBytes: ByteArray): ByteArray {
        val avcC = buildAvcC(spsBytes, ppsBytes)
        val avc1Body = ByteBuffer.allocate(78 + avcC.size).order(ByteOrder.BIG_ENDIAN).apply {
            for (i in 0 until 6) put(0) // reserved
            putShort(1) // data_reference_index
            putShort(0); putShort(0) // pre_defined, reserved
            putInt(0); putInt(0); putInt(0) // pre_defined
            putShort(width.coerceAtLeast(16).toShort())
            putShort(height.coerceAtLeast(16).toShort())
            putInt(0x00480000) // horizresolution = 72 dpi
            putInt(0x00480000) // vertresolution = 72 dpi
            putInt(0) // reserved
            putShort(1) // frame_count
            for (i in 0 until 32) put(0) // compressorname
            putShort(0x0018) // depth = 24
            putShort((-1).toShort()) // pre_defined = -1
            put(avcC)
        }.array()
        val avc1 = box("avc1", avc1Body)
        val stsdBody = ByteBuffer.allocate(8 + avc1.size).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // version=0, flags=0
            putInt(1) // entry_count
            put(avc1)
        }.array()

        val emptyFull = ByteArray(8)
        return box(
            "stbl",
            box("stsd", stsdBody),
            box("stts", emptyFull),
            box("stsc", emptyFull),
            box("stsz", ByteArray(12)),
            box("stco", emptyFull),
        )
    }

    private fun buildAvcC(spsBytes: ByteArray, ppsBytes: ByteArray): ByteArray {
        val baos = ByteArrayOutputStream(24 + spsBytes.size + ppsBytes.size)
        val profileIdc = spsBytes.getOrElse(1) { 0x42.toByte() }.toInt() and 0xFF
        baos.write(1) // configurationVersion
        baos.write(profileIdc) // AVCProfileIndication
        baos.write(spsBytes.getOrElse(2) { 0xE0.toByte() }.toInt() and 0xFF) // profile_compatibility
        baos.write(spsBytes.getOrElse(3) { 0x1F.toByte() }.toInt() and 0xFF) // AVCLevelIndication
        baos.write(0xFF) // lengthSizeMinusOne = 3 (4-byte NAL length)
        baos.write(0xE1) // numOfSequenceParameterSets = 1
        baos.write((spsBytes.size ushr 8) and 0xFF)
        baos.write(spsBytes.size and 0xFF)
        baos.write(spsBytes)
        baos.write(1) // numOfPictureParameterSets = 1
        baos.write((ppsBytes.size ushr 8) and 0xFF)
        baos.write(ppsBytes.size and 0xFF)
        baos.write(ppsBytes)
        if (profileIdc == 100 || profileIdc == 110 || profileIdc == 122 || profileIdc == 244) {
            baos.write(0xFD) // reserved(6)=111111 + chroma_format_idc=1 (4:2:0)
            baos.write(0xF8) // reserved(5)=11111 + bit_depth_luma_minus8=0
            baos.write(0xF8) // reserved(5)=11111 + bit_depth_chroma_minus8=0
            baos.write(0x00) // numOfSequenceParameterSetExt=0
        }
        return box("avcC", baos.toByteArray())
    }

    private fun buildMvex(): ByteArray {
        val trex = ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(0) // version=0, flags=0
            putInt(1) // track_ID
            putInt(1) // default_sample_description_index
            putInt(defaultFrameTicks) // default_sample_duration
            putInt(0) // default_sample_size
            putInt(0x00010000) // default_sample_flags
        }.array()
        return box("mvex", box("trex", trex))
    }

    private fun buildFragment(
        sequenceNumber: Int,
        decodeTimeTicks: Long,
        sampleDuration: Int,
        sampleFlags: Int,
        payload: ByteArray,
    ): ByteArray {
        val mfhd = box(
            "mfhd",
            ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).apply {
                putInt(0) // version=0, flags=0
                putInt(sequenceNumber)
            }.array(),
        )
        val tfhd = box(
            "tfhd",
            ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN).apply {
                putInt(0x00020000) // version=0, flags = default-base-is-moof
                putInt(1) // track_ID
            }.array(),
        )
        val tfdt = box(
            "tfdt",
            ByteBuffer.allocate(12).order(ByteOrder.BIG_ENDIAN).apply {
                putInt(0x01000000) // version=1, flags=0
                putLong(decodeTimeTicks)
            }.array(),
        )

        // Pre-compute exact moof size: moof(8) + mfhd(16) + traf(8 + tfhd(16) + tfdt(20) + trun(32))
        val trunSize = 32
        val moofSize = 8 + mfhd.size + 8 + tfhd.size + tfdt.size + trunSize
        val dataOffset = moofSize + 8 // start of mdat payload relative to start of moof

        val trun = box(
            "trun",
            ByteBuffer.allocate(24).order(ByteOrder.BIG_ENDIAN).apply {
                putInt(0x00000701) // flags: data-offset | duration | size | flags
                putInt(1) // sample_count
                putInt(dataOffset)
                putInt(sampleDuration)
                putInt(payload.size)
                putInt(sampleFlags)
            }.array(),
        )
        val traf = box("traf", tfhd, tfdt, trun)
        val moof = box("moof", mfhd, traf)
        val mdat = box("mdat", payload)

        return ByteArray(moof.size + mdat.size).also { out ->
            System.arraycopy(moof, 0, out, 0, moof.size)
            System.arraycopy(mdat, 0, out, moof.size, mdat.size)
        }
    }

    private fun putIdentityMatrix(b: ByteBuffer) {
        b.putInt(0x00010000); b.putInt(0); b.putInt(0)
        b.putInt(0); b.putInt(0x00010000); b.putInt(0)
        b.putInt(0); b.putInt(0); b.putInt(0x40000000)
    }

    private fun box(type: String, vararg children: ByteArray): ByteArray {
        var total = 8
        for (c in children) total += c.size
        val out = ByteArray(total)
        out[0] = ((total ushr 24) and 0xFF).toByte()
        out[1] = ((total ushr 16) and 0xFF).toByte()
        out[2] = ((total ushr 8) and 0xFF).toByte()
        out[3] = (total and 0xFF).toByte()
        out[4] = type[0].code.toByte()
        out[5] = type[1].code.toByte()
        out[6] = type[2].code.toByte()
        out[7] = type[3].code.toByte()
        var pos = 8
        for (c in children) {
            System.arraycopy(c, 0, out, pos, c.size)
            pos += c.size
        }
        return out
    }

    private fun ByteArrayOutputStream.writeAscii(s: String) {
        for (ch in s) write(ch.code and 0xFF)
    }

    private fun ByteArrayOutputStream.writeBe32(v: Int) {
        write((v ushr 24) and 0xFF)
        write((v ushr 16) and 0xFF)
        write((v ushr 8) and 0xFF)
        write(v and 0xFF)
    }

    companion object {
        /**
         * Splits an Annex-B byte buffer containing 3-byte (`00 00 01`) and/or 4-byte (`00 00 00 01`)
         * start codes into individual raw NAL units (without start codes).
         */
        internal fun splitAnnexBNals(data: ByteArray): List<ByteArray> {
            val nals = ArrayList<ByteArray>(4)
            val len = data.size
            var i = 0
            var nalStart = -1

            while (i < len) {
                var scLen = 0
                if (i + 3 < len &&
                    data[i] == 0.toByte() &&
                    data[i + 1] == 0.toByte() &&
                    data[i + 2] == 0.toByte() &&
                    data[i + 3] == 1.toByte()
                ) {
                    scLen = 4
                } else if (i + 2 < len &&
                    data[i] == 0.toByte() &&
                    data[i + 1] == 0.toByte() &&
                    data[i + 2] == 1.toByte()
                ) {
                    scLen = 3
                }
                if (scLen > 0) {
                    if (nalStart >= 0 && i > nalStart) {
                        nals.add(data.copyOfRange(nalStart, i))
                    }
                    nalStart = i + scLen
                    i = nalStart
                } else {
                    i++
                }
            }
            if (nalStart >= 0 && nalStart < len) {
                nals.add(data.copyOfRange(nalStart, len))
            } else if (nalStart < 0 && len > 0) {
                nals.add(data)
            }
            return nals
        }
    }
}
