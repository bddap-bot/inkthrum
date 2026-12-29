package dev.inkthrum.tests;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.UiAutomation;
import android.content.Intent;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.accessibility.AccessibilityManager;
import android.view.accessibility.AccessibilityNodeInfo;
import org.json.JSONArray;
import org.json.JSONObject;

/** Inject real exploration/activation gestures while TalkBack remains bound. */
public class TalkBackTests extends Instrumentation {
    private final JSONArray checks = new JSONArray();
    private int gestureId;

    @Override public UiAutomation getUiAutomation() {
        return super.getUiAutomation(UiAutomation.FLAG_DONT_SUPPRESS_ACCESSIBILITY_SERVICES);
    }

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    private String label(AccessibilityNodeInfo node) {
        if (node == null) return "";
        CharSequence description = node.getContentDescription();
        return String.valueOf(description == null ? node.getText() : description);
    }

    private AccessibilityNodeInfo find(AccessibilityNodeInfo node, String text, int depth) {
        if (node == null || depth > 32) return null;
        if (node.isVisibleToUser() && (text.equalsIgnoreCase(label(node)) || text.equalsIgnoreCase(String.valueOf(node.getText()))))
            return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < Math.min(node.getChildCount(), 128); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            AccessibilityNodeInfo found = find(child, text, depth + 1);
            if (child != null) child.recycle();
            if (found != null) return found;
        }
        return null;
    }

    private AccessibilityNodeInfo await(String text) {
        long deadline = SystemClock.uptimeMillis() + 10000;
        do {
            AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            AccessibilityNodeInfo found = find(root, text, 0);
            if (root != null) root.recycle();
            if (found != null) return found;
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Missing native node: " + text);
    }

    private AccessibilityNodeInfo editor(AccessibilityNodeInfo node, int depth) {
        if (node == null || depth > 32) return null;
        if (node.isVisibleToUser() && node.isEditable()) return AccessibilityNodeInfo.obtain(node);
        for (int i = 0; i < Math.min(node.getChildCount(), 128); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            AccessibilityNodeInfo found = editor(child, depth + 1);
            if (child != null) child.recycle();
            if (found != null) return found;
        }
        return null;
    }

    private AccessibilityNodeInfo awaitEditor(boolean visible) {
        long deadline = SystemClock.uptimeMillis() + 10000;
        do {
            AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
            AccessibilityNodeInfo query = editor(root, 0);
            if (root != null) root.recycle();
            if ((query != null) == visible) return query;
            if (query != null) query.recycle();
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Query editor visibility did not become " + visible);
    }

    private void check(String name, boolean passed) throws Exception {
        checks.put(new JSONObject().put("case", name).put("pass", passed));
        if (!passed) throw new AssertionError(name);
    }

    private void gesture(float[][] points) {
        // UiAutomation injection bypasses touch exploration. The host harness
        // sends a whole timed gesture through the kernel touchscreen instead.
        try {
            JSONArray sequence = new JSONArray();
            for (float[] point : points) {
                JSONArray item = new JSONArray();
                for (float value : point) item.put(value);
                sequence.put(item);
            }
            java.io.File ack = new java.io.File(getContext().getFilesDir(), "gesture-" + (++gestureId));
            if (ack.exists() && !ack.delete()) throw new IllegalStateException("Stale gesture acknowledgement");
            Bundle request = new Bundle(); request.putString("gesture", sequence.toString());
            request.putString("gesture_ack", ack.getAbsolutePath());
            sendStatus(0, request);
            long deadline = SystemClock.uptimeMillis() + 15000;
            while (!ack.exists() && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(25);
            if (!ack.exists()) throw new IllegalStateException("Kernel gesture was not acknowledged");
            if (!ack.delete()) throw new IllegalStateException("Cannot clear gesture acknowledgement");
        } catch (Exception error) { throw new IllegalStateException(error); }
    }

    private void tap(float x, float y) {
        gesture(new float[][]{{MotionEvent.ACTION_DOWN, x, y, 80}, {MotionEvent.ACTION_UP, x, y, 0}});
    }

    private String focus() {
        AccessibilityNodeInfo node = getUiAutomation().findFocus(AccessibilityNodeInfo.FOCUS_ACCESSIBILITY);
        String text = label(node);
        if (node != null) node.recycle();
        return text;
    }

    private void awaitFocus(String text) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 5000;
        while (!text.equalsIgnoreCase(focus()) && SystemClock.uptimeMillis() < deadline) SystemClock.sleep(100);
        check("P06 TalkBack focus: " + text + " (observed " + focus() + ")", text.equalsIgnoreCase(focus()));
    }

    private void explore(String text) throws Exception {
        AccessibilityNodeInfo node = await(text); Rect rect = new Rect(); node.getBoundsInScreen(rect); node.recycle();
        tap(rect.centerX(), rect.centerY()); awaitFocus(text);
    }

    private void activate(String text) throws Exception {
        explore(text); SystemClock.sleep(500);
        AccessibilityNodeInfo node = await(text); Rect rect = new Rect(); node.getBoundsInScreen(rect); node.recycle();
        float x = rect.centerX(), y = rect.centerY();
        gesture(new float[][]{{MotionEvent.ACTION_DOWN, x, y, 60}, {MotionEvent.ACTION_UP, x, y, 80},
                {MotionEvent.ACTION_DOWN, x, y, 60}, {MotionEvent.ACTION_UP, x, y, 0}});
        SystemClock.sleep(500);
    }

    private void next(String expected) throws Exception {
        SystemClock.sleep(500);
        AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow(); Rect rect = new Rect();
        root.getBoundsInScreen(rect); root.recycle();
        float x = rect.centerX(), y = rect.centerY();
        float[][] points = new float[6][4];
        points[0] = new float[]{MotionEvent.ACTION_DOWN, x - 120, y, 10};
        for (int i = 1; i <= 4; i++) points[i] = new float[]{MotionEvent.ACTION_MOVE, x - 120 + 60 * i, y, 10};
        points[5] = new float[]{MotionEvent.ACTION_UP, x + 120, y, 0};
        gesture(points); awaitFocus(expected);
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            getUiAutomation();
            AccessibilityManager manager = getContext().getSystemService(AccessibilityManager.class);
            boolean talkback = false;
            for (AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN))
                talkback |= info.getResolveInfo().serviceInfo.packageName.equals("com.android.talkback");
            check("P06 actual TalkBack spoken service enabled", talkback);
            check("P06 actual touch exploration enabled", manager.isTouchExplorationEnabled());
            activate("Skip"); await("Draw on the list to find an app").recycle();
            check("P06 TalkBack can skip the first-run guide", true);
            activate("All apps"); await("All apps · alphabetical").recycle();
            check("P06 TalkBack double tap opens drawer", true);
            explore("Hold to talk. Speak an app name and release."); next("Home suggestions"); next("Type an app name");
            activate("Home suggestions"); await("Draw on the list to find an app").recycle();
            activate("Type an app name");
            AccessibilityNodeInfo query = awaitEditor(true);
            check("P06 TalkBack opens native query editor", query != null);
            Bundle input = new Bundle();
            input.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "Test Orbit");
            check("P06 native editor accepts accessible text input", query.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, input));
            query.recycle(); await("Open Test Orbit").recycle();
            activate("Done");
            awaitEditor(false);
            check("P06 TalkBack closes query editor", true);
            activate("Open Test Orbit"); await("Test Orbit launched").recycle();
            check("P06 TalkBack double tap launches the selected app", true);
            getContext().startActivity(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await("Draw on the list to find an app").recycle();
            String talk = "Hold to talk. Speak an app name and release.";
            explore(talk); SystemClock.sleep(500);
            AccessibilityNodeInfo button = await(talk); Rect bounds = new Rect();
            button.getBoundsInScreen(bounds); button.recycle();
            float x = bounds.centerX(), y = bounds.centerY();
            gesture(new float[][]{{MotionEvent.ACTION_DOWN, x, y, 60}, {MotionEvent.ACTION_UP, x, y, 80},
                    {MotionEvent.ACTION_DOWN, x, y, 1200}, {MotionEvent.ACTION_UP, x, y, 0}});
            await("Deny").recycle();
            check("P06 TalkBack double tap and hold reaches microphone permission", true);
            activate("Deny");
            await("Microphone denied. Typing and drawing still work. Hold to talk again to allow it, or enable it in Android app settings.").recycle();
            check("P06 TalkBack microphone denial leaves an explained fallback", true);
            check("P06 TalkBack remains active after interactions", manager.isTouchExplorationEnabled());
            result.putString("checks", checks.toString()); finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString()); result.putString("focus", focus());
            result.putString("checks", checks.toString()); finish(Activity.RESULT_CANCELED, result);
        }
    }
}
