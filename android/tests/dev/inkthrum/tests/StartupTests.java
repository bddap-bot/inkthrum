package dev.inkthrum.tests;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONObject;

/** Observe cold processes from the test package, without instrumenting the app. */
public class StartupTests extends Instrumentation {
    private final JSONArray samples = new JSONArray();

    @Override public void onCreate(Bundle arguments) {
        super.onCreate(arguments);
        start();
    }

    private String shell(String command) throws Exception {
        try (ParcelFileDescriptor.AutoCloseInputStream input = new ParcelFileDescriptor.AutoCloseInputStream(
                     getUiAutomation().executeShellCommand(command));
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (output.size() + count > 1024 * 1024) throw new AssertionError("Shell output limit");
                output.write(buffer, 0, count);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8).trim();
        }
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo node, String label, int depth) {
        if (node == null || depth > 32) return null;
        if ("dev.inkthrum".contentEquals(String.valueOf(node.getPackageName()))
                && node.isVisibleToUser() && node.isEnabled()
                && (label.equalsIgnoreCase(String.valueOf(node.getText()))
                    || label.equalsIgnoreCase(String.valueOf(node.getContentDescription())))) {
            return AccessibilityNodeInfo.obtain(node);
        }
        for (int i = 0; i < Math.min(node.getChildCount(), 128); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            AccessibilityNodeInfo found = find(child, label, depth + 1);
            if (child != null) child.recycle();
            if (found != null) return found;
        }
        return null;
    }

    private AccessibilityNodeInfo await(String label, boolean clickable) {
        long deadline = SystemClock.uptimeMillis() + 15000;
        do {
            AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            AccessibilityNodeInfo node = find(root, label, 0);
            if (root != null) root.recycle();
            if (node != null) {
                boolean focused = false;
                for (AccessibilityWindowInfo window : getUiAutomation().getWindows()) {
                    focused |= window.getId() == node.getWindowId() && window.isFocused();
                    window.recycle();
                }
                Rect bounds = new Rect();
                node.getBoundsInScreen(bounds);
                if (focused && !bounds.isEmpty() && (!clickable || node.isClickable())) return node;
                node.recycle();
            }
            SystemClock.sleep(10);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Visible focused control missing: " + label);
    }

    private void tap(AccessibilityNodeInfo node) {
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        node.recycle();
        long down = SystemClock.uptimeMillis();
        for (int action : new int[]{MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP}) {
            MotionEvent event = MotionEvent.obtain(down, SystemClock.uptimeMillis(), action,
                    bounds.centerX(), bounds.centerY(), 0);
            event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            boolean accepted = getUiAutomation().injectInputEvent(event, true);
            event.recycle();
            if (!accepted) throw new AssertionError("Touch injection rejected");
        }
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            android.accessibilityservice.AccessibilityServiceInfo info = getUiAutomation().getServiceInfo();
            info.flags |= android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS;
            getUiAutomation().setServiceInfo(info);
            // First-run setup is outside the ten process-cold, cache-warm trials.
            shell("am start -W -n dev.inkthrum/.HomeActivity");
            tap(await("Skip", true));
            await("Draw on the list to find an app", false).recycle();
            for (int trial = 1; trial <= 10; trial++) {
                shell("input keyevent HOME");
                shell("am force-stop dev.inkthrum");
                if (!shell("pidof dev.inkthrum").isEmpty()) throw new AssertionError("App still running");
                SystemClock.sleep(500);
                if (!shell("pidof dev.inkthrum").isEmpty()) throw new AssertionError("App restarted before trial");
                long start = SystemClock.elapsedRealtimeNanos();
                String launch = shell("am start -n dev.inkthrum/.HomeActivity");
                if (launch.contains("Error") || launch.contains("Warning")) throw new AssertionError(launch);
                AccessibilityNodeInfo apps = await("All apps", true);
                long control = SystemClock.elapsedRealtimeNanos();
                tap(apps);
                await("All apps · alphabetical", false).recycle();
                long response = SystemClock.elapsedRealtimeNanos();
                String pid = shell("pidof dev.inkthrum");
                if (!pid.matches("[0-9]+")) throw new AssertionError("Missing app process");
                JSONObject sample = new JSONObject().put("trial", trial).put("pid", pid)
                        .put("process_absent_before_launch", true)
                        .put("control_available_ms", (control - start) / 1e6)
                        .put("verified_interactive_ms", (response - start) / 1e6)
                        .put("tap_to_observed_response_ms", (response - control) / 1e6)
                        .put("drawer_response_verified", true).put("launch_output", launch);
                samples.put(sample);
                Bundle progress = new Bundle();
                progress.putString("sample", sample.toString());
                sendStatus(0, progress);
            }
            result.putString("samples", samples.toString());
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());
            result.putString("samples", samples.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
