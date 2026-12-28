package dev.inkthrum;

import android.content.Context;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.MediaRecorder;
import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.Arrays;

/** AudioRecord and packaged-asset adaptation. Rust owns decoding and matching. */
final class OfflineSpeech {
    private static native String decode(String path, short[] samples);
    interface Result { void complete(long session, JSONArray alternatives, String error); }
    private static final Object decoderLock = new Object();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Context context;
    private final Result callback;
    private volatile boolean held = true, cancelled;
    private AudioRecord recorder;
    private int tailMillis;

    OfflineSpeech(Context context, Result callback) { this.context = context.getApplicationContext(); this.callback = callback; }
    void start(long session, int limitMillis, int tailMillis) {
        this.tailMillis = tailMillis;
        int size = Math.max(4096, AudioRecord.getMinBufferSize(16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT));
        recorder = new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, 16000, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, size);
        if (recorder.getState() != AudioRecord.STATE_INITIALIZED) { recorder.release(); recorder = null; throw new IllegalStateException("Microphone unavailable"); }
        try { recorder.startRecording(); }
        catch (RuntimeException error) { recorder.release(); recorder = null; throw error; }
        new Thread(() -> {
            JSONArray alternatives = new JSONArray(); String error = "";
            short[] pcm = new short[16 * limitMillis]; int used = 0, end = pcm.length; boolean released = false;
            try {
                while (!cancelled && used < end) {
                    if (!held && !released) { released = true; end = Math.min(end, used + 16 * tailMillis); }
                    int count = recorder.read(pcm, used, Math.min(1600, end - used), AudioRecord.READ_BLOCKING);
                    if (count <= 0 && !held) break;
                    if (count < 0) throw new IOException("Microphone interrupted");
                    used += count;
                }
                synchronized (this) { recorder.release(); recorder = null; }
                synchronized (decoderLock) {
                if (!cancelled && used > 0) {
                    File model = new File(context.getFilesDir(), "speech-en-0.15");
                    copyAsset("speech", model);
                    JSONObject decoded = new JSONObject(decode(model.getAbsolutePath(), Arrays.copyOf(pcm, used)));
                    if (decoded.has("error")) throw new IOException(decoded.optString("error"));
                    JSONArray hypotheses = decoded.optJSONArray("alternatives");
                    if (hypotheses != null) for (int i = 0; i < hypotheses.length(); i++) alternatives.put(hypotheses.getJSONObject(i).optString("text"));
                    else alternatives.put(decoded.optString("text"));
                }
                }
            } catch (Exception failure) { error = "Speech could not finish. Try again or type an app name."; }
            finally { synchronized (this) { if (recorder != null) { recorder.release(); recorder = null; } } Arrays.fill(pcm, (short) 0); }
            JSONArray result = alternatives; String message = error;
            main.post(() -> { if (!cancelled) callback.complete(session, result, message); });
        }, "speech-capture").start();
    }
    /** The last word is still in the capture pipeline when the finger lifts. */
    void stop() {
        held = false;
        main.postDelayed(this::stopRecorder, 2 * tailMillis);
    }
    void cancel() { cancelled = true; held = false; stopRecorder(); }
    private synchronized void stopRecorder() {
        if (recorder != null) try { recorder.stop(); } catch (IllegalStateException ignored) { }
    }
    private void copyAsset(String asset, File target) throws IOException {
        String[] children = context.getAssets().list(asset);
        if (children != null && children.length > 0) {
            if (!target.isDirectory() && !target.mkdirs()) throw new IOException("Cannot prepare speech files");
            for (String child : children) copyAsset(asset + "/" + child, new File(target, child));
        } else if (!target.isFile()) {
            File temporary = new File(target.getPath() + ".tmp");
            try (InputStream input = context.getAssets().open(asset); FileOutputStream output = new FileOutputStream(temporary)) {
                byte[] bytes = new byte[8192]; int count;
                while ((count = input.read(bytes)) != -1) output.write(bytes, 0, count);
                output.getFD().sync();
            }
            if (!temporary.renameTo(target)) throw new IOException("Cannot save speech files");
        }
    }
}
