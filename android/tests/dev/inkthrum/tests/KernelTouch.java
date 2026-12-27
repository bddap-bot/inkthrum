package dev.inkthrum.tests;

import android.os.Build;
import android.os.Process;
import android.os.SystemClock;
import java.io.FileOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import org.json.JSONArray;
import org.json.JSONObject;

/** Root-only emulator test adapter, launched by app_process, never by the app. */
public final class KernelTouch {
    private KernelTouch() { }

    public static void main(String[] args) throws Exception {
        if (Process.myUid() != 0 || !"x86_64".equals(Build.SUPPORTED_ABIS[0])
                || !(Build.HARDWARE.equals("ranchu") || Build.HARDWARE.equals("goldfish")))
            throw new IllegalStateException("Rooted x86_64 Android emulator required");
        if (args.length != 2 || !args[0].matches("/dev/input/event[0-9]+") || args[1].length() > 32768)
            throw new IllegalArgumentException("Bounded device and gesture required");
        JSONArray points = new JSONArray(args[1]);
        if (points.length() < 2 || points.length() > 100) throw new IllegalArgumentException("Point limit");
        byte[][] frames = new byte[points.length()][];
        long[] delays = new long[points.length()];
        long totalDelay = 0;
        for (int i = 0; i < points.length(); i++) {
            JSONObject point = points.getJSONObject(i);
            long delay = point.getLong("delay_ms");
            if (delay < 0 || delay > 1500) throw new IllegalArgumentException("Delay limit");
            totalDelay += delay;
            if (totalDelay > 5000) throw new IllegalArgumentException("Gesture duration limit");
            delays[i] = delay;
            JSONArray events = point.getJSONArray("events");
            if (events.length() < 2 || events.length() > 6) throw new IllegalArgumentException("Frame limit");
            ByteBuffer frame = ByteBuffer.allocate(events.length() * 24).order(ByteOrder.LITTLE_ENDIAN);
            for (int j = 0; j < events.length(); j++) {
                JSONArray event = events.getJSONArray(j);
                int type = event.getInt(0), code = event.getInt(1), value = event.getInt(2);
                boolean allowed = type == 0 && code == 0 && value == 0;
                if (type == 3) {
                    allowed = code == 47 && value == 0
                            || code == 57 && value >= -1 && value < 100
                            || (code == 53 || code == 54) && value >= 0 && value <= 32767
                            || code == 58 && value >= 0 && value <= 1024;
                }
                if (!allowed) throw new IllegalArgumentException("Unsupported input event");
                frame.putLong(0).putLong(0).putShort((short)type).putShort((short)code).putInt(value);
            }
            frames[i] = frame.array();
        }
        JSONArray times = new JSONArray();
        try (FileOutputStream output = new FileOutputStream(args[0])) {
            for (int i = 0; i < frames.length; i++) {
                output.write(frames[i]);
                times.put(SystemClock.elapsedRealtimeNanos());
                SystemClock.sleep(delays[i]);
            }
        }
        System.out.println(new JSONObject().put("frame_times_ns", times));
    }
}
