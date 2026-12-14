package org.telegram.messenger;

import android.media.MediaCodec;
import android.media.MediaCodecInfo;
import android.media.MediaFormat;
import android.media.MediaMuxer;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;

/**
 * Encodes raw 16 bit PCM (one or two files that are mixed together) to AAC in an .m4a file.
 * There is no MP3 encoder in the app, AAC in m4a is the closest widely supported audio file.
 */
public class PorGramAudioEncoder {

    private static int readFully(InputStream in, byte[] buf, int len) throws IOException {
        int total = 0;
        while (total < len) {
            int n = in.read(buf, total, len - total);
            if (n <= 0) {
                break;
            }
            total += n;
        }
        return total;
    }

    /** pcmB may be null. Both inputs are mono 16 bit little endian at the given sample rate. */
    public static boolean encode(File pcmA, File pcmB, int sampleRate, File out) {
        MediaCodec codec = null;
        MediaMuxer muxer = null;
        InputStream a = null;
        InputStream b = null;
        boolean muxerStarted = false;
        try {
            MediaFormat format = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, 1);
            format.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC);
            format.setInteger(MediaFormat.KEY_BIT_RATE, sampleRate >= 32000 ? 96000 : 48000);
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384);
            codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC);
            codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE);
            codec.start();
            muxer = new MediaMuxer(out.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            a = new FileInputStream(pcmA);
            b = pcmB != null && pcmB.exists() ? new FileInputStream(pcmB) : null;

            final byte[] bufA = new byte[4096];
            final byte[] bufB = new byte[4096];
            final byte[] mix = new byte[4096];
            final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            int track = -1;
            boolean inputDone = false;
            boolean outputDone = false;
            long fedSamples = 0;
            while (!outputDone) {
                if (!inputDone) {
                    int inIndex = codec.dequeueInputBuffer(10000);
                    if (inIndex >= 0) {
                        ByteBuffer ib = codec.getInputBuffer(inIndex);
                        ib.clear();
                        int readA = readFully(a, bufA, bufA.length);
                        int readB = b != null ? readFully(b, bufB, bufB.length) : 0;
                        int n = Math.max(readA, readB) & ~1;
                        long pts = fedSamples * 1_000_000L / sampleRate;
                        if (n <= 0) {
                            codec.queueInputBuffer(inIndex, 0, 0, pts, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                            inputDone = true;
                        } else {
                            for (int i = 0; i < n; i += 2) {
                                int sa = i + 1 < readA ? (short) ((bufA[i] & 0xff) | (bufA[i + 1] << 8)) : 0;
                                int sb = i + 1 < readB ? (short) ((bufB[i] & 0xff) | (bufB[i + 1] << 8)) : 0;
                                int m = sa + sb;
                                if (m > 32767) {
                                    m = 32767;
                                } else if (m < -32768) {
                                    m = -32768;
                                }
                                mix[i] = (byte) m;
                                mix[i + 1] = (byte) (m >> 8);
                            }
                            ib.put(mix, 0, n);
                            codec.queueInputBuffer(inIndex, 0, n, pts, 0);
                            fedSamples += n / 2;
                        }
                    }
                }
                int outIndex = codec.dequeueOutputBuffer(info, 10000);
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    track = muxer.addTrack(codec.getOutputFormat());
                    muxer.start();
                    muxerStarted = true;
                } else if (outIndex >= 0) {
                    ByteBuffer ob = codec.getOutputBuffer(outIndex);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_CODEC_CONFIG) != 0) {
                        info.size = 0;
                    }
                    if (info.size > 0 && muxerStarted && ob != null) {
                        ob.position(info.offset);
                        ob.limit(info.offset + info.size);
                        muxer.writeSampleData(track, ob, info);
                    }
                    codec.releaseOutputBuffer(outIndex, false);
                    if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) {
                        outputDone = true;
                    }
                }
            }
            return muxerStarted;
        } catch (Throwable e) {
            FileLog.e(e);
            return false;
        } finally {
            try {
                if (a != null) {
                    a.close();
                }
                if (b != null) {
                    b.close();
                }
            } catch (Exception ignore) {
            }
            try {
                if (codec != null) {
                    codec.stop();
                    codec.release();
                }
            } catch (Exception ignore) {
            }
            try {
                if (muxer != null) {
                    if (muxerStarted) {
                        muxer.stop();
                    }
                    muxer.release();
                }
            } catch (Exception ignore) {
            }
        }
    }
}
