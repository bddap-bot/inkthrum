package dev.inkthrum.tests;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.text.Layout;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Inspect actual laid-out native controls at the configured system font size. */
public class LargeTextTests extends PreferenceTests {
    private final JSONArray controls = new JSONArray();
    private boolean passed = true;
    private final JSONArray phases = new JSONArray();

    private void record(String name, boolean ok) throws Exception {
        checks.put(new JSONObject().put("case", name).put("pass", ok));
        passed &= ok;
    }

    private void firstResult(String screen) throws Exception {
        android.widget.AbsListView list = (android.widget.AbsListView) field("list");
        Rect visible = new Rect();
        View first = list.getChildAt(0);
        float density = home.getResources().getDisplayMetrics().density;
        record("P06 " + screen + " exposes a 48dp app result", first != null
                && first.getGlobalVisibleRect(visible) && visible.height() / density >= 47.5f);
    }

    private void inspect(View view, String screen) throws Exception {
        if (!view.isShown()) return;
        if (view instanceof TextView && view.isClickable()) {
            TextView text = (TextView) view;
            String label = String.valueOf(text.getContentDescription());
            if (label.equals("null")) label = text.getText().toString();
            Rect visible = new Rect();
            boolean shown = view.getGlobalVisibleRect(visible);
            float density = home.getResources().getDisplayMetrics().density;
            // Partially scrolled rows are expected; main controls must remain usable.
            boolean row = label.startsWith("Open ") && !(text instanceof android.widget.TextClock);
            Layout layout = text.getLayout();
            boolean fits = layout != null;
            int width = text.getWidth() - text.getCompoundPaddingLeft() - text.getCompoundPaddingRight();
            int height = text.getHeight() - text.getCompoundPaddingTop() - text.getCompoundPaddingBottom();
            if (layout != null) {
                for (int line = 0; line < layout.getLineCount(); line++) {
                    fits &= layout.getEllipsisCount(line) == 0 && layout.getLineWidth(line) <= width + 1;
                }
                fits &= layout.getHeight() <= height + 1;
            }
            fits &= shown && visible.width() >= view.getWidth() && visible.height() >= view.getHeight();
            boolean target = shown && visible.width() / density >= 47.5f && visible.height() / density >= 47.5f;
            controls.put(new JSONObject().put("screen", screen).put("label", label)
                    .put("text", text.getText()).put("text_px", text.getTextSize())
                    .put("bounds_px", visible.toShortString()).put("width_dp", visible.width() / density)
                    .put("height_dp", visible.height() / density).put("text_fits", fits).put("target_48dp", target));
            if (!row) {
                String control = label + " (" + view.getClass().getSimpleName() + ")";
                record("P06 " + screen + " target: " + control, target);
                record("P06 " + screen + " text: " + control, fits);
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) inspect(group.getChildAt(i), screen);
        }
    }

    private void awaitTyping() throws Exception {
        long deadline = SystemClock.uptimeMillis() + 10000;
        do {
            final boolean[] ready = {false};
            main(() -> {
                View query = (View) field("query");
                android.view.WindowInsets insets = query.getRootWindowInsets();
                ready[0] = query.isShown() && query.hasFocus() && insets != null
                        && insets.isVisible(android.view.WindowInsets.Type.ime());
            });
            if (ready[0]) return;
            SystemClock.sleep(100);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Native editor and system keyboard did not become ready");
    }

    private void phase(String name) throws Exception {
        main(() -> {
            View query = (View) field("query");
            android.view.WindowInsets insets = query.getRootWindowInsets();
            phases.put(new JSONObject().put("phase", name).put("query_shown", query.isShown())
                    .put("query_focused", query.hasFocus()).put("ime_visible", insets != null && insets.isVisible(android.view.WindowInsets.Type.ime())));
        });
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (find(getUiAutomation().getRootInActiveWindow(), "Skip") != null) tap("Skip");
            main(() -> {
                android.widget.TextClock clock = (android.widget.TextClock) field("clock");
                clock.setFormat12Hour("'10:59 PM'");
                clock.setFormat24Hour("'10:59 PM'");
            });
            waitForIdleSync();
            main(() -> { inspect((View) field("root"), "home"); firstResult("home"); });
            tap("All apps");
            main(() -> { inspect((View) field("root"), "drawer"); firstResult("drawer"); });
            tap("Type an app name");
            phase("after Type tap");
            awaitTyping();
            main(() -> ((EditText) field("query")).setText("Clock"));
            phase("after query input");
            SystemClock.sleep(700);
            phase("after settling");
            main(() -> {
                View query = (View) field("query");
                android.view.WindowInsets insets = query.getRootWindowInsets();
                record("P06 typing keeps the native editor visible", query.isShown());
                record("P06 typing shows the system keyboard", insets != null && insets.isVisible(android.view.WindowInsets.Type.ime()));
            });
            main(() -> inspect((View) field("root"), "typing"));
            Rect row = new Rect();
            node("Open Clock").getBoundsInScreen(row);
            float density = home.getResources().getDisplayMetrics().density;
            record("P06 typed result exposes a 48dp target above keyboard", row.height() / density >= 47.5f);
            tap("Done");
            main(() -> { inspect((View) field("root"), "search"); firstResult("search"); });
            tap("Home suggestions");
            Rect inkArea = new Rect();
            main(() -> ((View) field("ink")).getGlobalVisibleRect(inkArea));
            float left = inkArea.left + inkArea.width() / 4f, right = inkArea.right - inkArea.width() / 4f;
            float top = inkArea.top + inkArea.height() / 6f, bottom = inkArea.bottom - inkArea.height() / 6f;
            touch(android.view.MotionEvent.ACTION_DOWN, left, top); SystemClock.sleep(40);
            touch(android.view.MotionEvent.ACTION_MOVE, left, bottom); SystemClock.sleep(40);
            touch(android.view.MotionEvent.ACTION_UP, right, bottom); SystemClock.sleep(800);
            main(() -> {
                record("P06 handwriting exposes a query", ((EditText) field("query")).length() > 0);
                record("P06 handwriting exposes correction choices", ((ViewGroup) field("letters")).getChildCount() > 0);
                inspect((View) field("root"), "handwriting"); firstResult("handwriting");
            });
            result.putFloat("font_scale", home.getResources().getConfiguration().fontScale);
            result.putInt("orientation", home.getResources().getConfiguration().orientation);
            result.putInt("density_dpi", home.getResources().getDisplayMetrics().densityDpi);
            result.putInt("screen_width_dp", home.getResources().getConfiguration().screenWidthDp);
            result.putInt("screen_height_dp", home.getResources().getConfiguration().screenHeightDp);
            result.putString("phases", phases.toString());
            result.putString("controls", controls.toString());
            result.putString("checks", checks.toString());
            if (!passed) result.putString("failure", "One or more native control size or text checks failed");
            finish(passed ? Activity.RESULT_OK : Activity.RESULT_CANCELED, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());
            result.putString("phases", phases.toString());
            result.putString("controls", controls.toString());
            result.putString("checks", checks.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
