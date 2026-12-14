package org.telegram.messenger;

import android.widget.Toast;

import org.telegram.messenger.voip.VoIPService;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import org.webrtc.audio.JavaAudioDeviceModule;

/**
 * VeoraGram call recording: your microphone and the voice of the other side are written during a call
 * and, when the call ends, sent as one .m4a file to Saved Messages.
 */
public class PorGramCallRecorder {

    private static final int RATE = 16000;

    private static final Object lock = new Object();
    private static final Object micLock = new Object();
    private static final Object remoteLock = new Object();

    private static boolean active;
    private static int account;
    private static long startNanos;
    private static boolean sawVideo;
    private static File micFile;
    private static File remoteFile;
    private static FileOutputStream micOut;
    private static FileOutputStream remoteOut;
    private static long micFrames;
    private static long remoteFrames;

    public static void onCallState(int acc, int state, boolean privateCall) {
        if (!privateCall) {
            return;
        }
        if (state == VoIPService.STATE_ESTABLISHED) {
            start(acc);
        } else if (state == VoIPService.STATE_ENDED || state == VoIPService.STATE_HANGING_UP
            || state == VoIPService.STATE_FAILED || state == VoIPService.STATE_BUSY) {
            stop();
        }
    }

    private static void start(int acc) {
        if (PorGramConfig.callRecordMode() == 0) {
            return;
        }
        synchronized (lock) {
            if (active) {
                return;
            }
            try {
                File dir = new File(ApplicationLoader.applicationContext.getCacheDir(), "veora_calls");
                dir.mkdirs();
                micFile = new File(dir, "mic.pcm");
                remoteFile = new File(dir, "remote.pcm");
                micOut = new FileOutputStream(micFile);
                remoteOut = new FileOutputStream(remoteFile);
                micFrames = 0;
                remoteFrames = 0;
                sawVideo = false;
                account = acc;
                startNanos = System.nanoTime();
                active = true;
                JavaAudioDeviceModule.setPorGramPlaybackListener(PorGramCallRecorder::onRemote);
                AndroidUtilities.runOnUIThread(() ->
                    Toast.makeText(ApplicationLoader.applicationContext, "Идёт запись разговора", Toast.LENGTH_SHORT).show());
            } catch (Exception e) {
                FileLog.e(e);
                active = false;
            }
        }
    }

    public static void noteVideo() {
        sawVideo = true;
    }

    public static void onMic(byte[] data, int rate, int channels) {
        if (!active) {
            return;
        }
        synchronized (micLock) {
            if (!active || micOut == null) {
                return;
            }
            try {
                micFrames = write(micOut, micFrames, data, rate, channels);
            } catch (IOException e) {
                FileLog.e(e);
            }
        }
    }

    public static void onRemote(byte[] data, int rate, int channels) {
        if (!active) {
            return;
        }
        synchronized (remoteLock) {
            if (!active || remoteOut == null) {
                return;
            }
            try {
                remoteFrames = write(remoteOut, remoteFrames, data, rate, channels);
            } catch (IOException e) {
                FileLog.e(e);
            }
        }
    }

    /** Converts to 16 kHz mono and puts the chunk where it belongs on the call timeline. */
    private static long write(FileOutputStream out, long written, byte[] data, int rate, int channels) throws IOException {
        final int frames = data.length / (2 * Math.max(1, channels));
        if (frames == 0 || rate <= 0) {
            return written;
        }
        final int outFrames = (int) ((long) frames * RATE / rate);
        if (outFrames <= 0) {
            return written;
        }
        final long nowFrames = (System.nanoTime() - startNanos) * RATE / 1_000_000_000L;
        final long expectedStart = nowFrames - outFrames;
        if (expectedStart > written + RATE / 5) {
            // a gap longer than 200 ms (muted microphone, for example): silence
            long gap = expectedStart - written;
            byte[] zeros = new byte[8192];
            while (gap > 0) {
                int chunk = (int) Math.min(gap, zeros.length / 2);
                out.write(zeros, 0, chunk * 2);
                gap -= chunk;
            }
            written = expectedStart;
        }
        final int ch = Math.max(1, channels);
        final byte[] bytes = new byte[outFrames * 2];
        for (int i = 0; i < outFrames; i++) {
            int src = (int) ((long) i * rate / RATE);
            int sum = 0;
            for (int c = 0; c < ch; c++) {
                int p = (src * ch + c) * 2;
                sum += (short) ((data[p] & 0xff) | (data[p + 1] << 8));
            }
            short s = (short) (sum / ch);
            bytes[2 * i] = (byte) s;
            bytes[2 * i + 1] = (byte) (s >> 8);
        }
        out.write(bytes);
        return written + outFrames;
    }

    private static void stop() {
        final int acc;
        final File mic;
        final File remote;
        final long frames;
        final boolean video;
        synchronized (lock) {
            if (!active) {
                return;
            }
            active = false;
            JavaAudioDeviceModule.setPorGramPlaybackListener(null);
            acc = account;
            mic = micFile;
            remote = remoteFile;
            video = sawVideo;
        }
        synchronized (micLock) {
            try {
                if (micOut != null) {
                    micOut.close();
                }
            } catch (Exception ignore) {
            }
            micOut = null;
        }
        synchronized (remoteLock) {
            try {
                if (remoteOut != null) {
                    remoteOut.close();
                }
            } catch (Exception ignore) {
            }
            remoteOut = null;
        }
        frames = Math.max(micFrames, remoteFrames);
        final int mode = PorGramConfig.callRecordMode();
        new Thread(() -> finish(acc, mic, remote, frames, video, mode), "veora-call-record").start();
    }

    private static void finish(int acc, File mic, File remote, long frames, boolean video, int mode) {
        try {
            if (frames < RATE * 3L || (mode == 2 && !video)) {
                return;
            }
            final String stamp = new SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.US).format(new Date());
            final File out = new File(mic.getParentFile(), "call_" + stamp + ".m4a");
            if (!PorGramAudioEncoder.encode(mic, remote, RATE, out)) {
                return;
            }
            final long seconds = frames / RATE;
            final String caption = String.format(Locale.US, "Запись звонка, %d:%02d", seconds / 60, seconds % 60);
            final String path = out.getAbsolutePath();
            AndroidUtilities.runOnUIThread(() -> {
                AccountInstance instance = AccountInstance.getInstance(acc);
                long selfId = UserConfig.getInstance(acc).getClientUserId();
                SendMessagesHelper.prepareSendingDocument(instance, path, path, null, caption, "audio/mp4", selfId,
                    null, null, null, null, null, true, 0, null, null, false);
            });
        } catch (Throwable e) {
            FileLog.e(e);
        } finally {
            try {
                mic.delete();
                remote.delete();
            } catch (Exception ignore) {
            }
        }
    }
}
