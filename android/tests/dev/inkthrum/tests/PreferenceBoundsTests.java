package dev.inkthrum.tests;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.nio.file.Files;
import java.util.Arrays;

/** Semantically invalid saved state must recover without overwriting or unbinding. */
public class PreferenceBoundsTests extends PreferenceTests {
    private int widgetId;
    @Override protected void home() {
        try {
            main(() -> getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            node("Draw on the list to find an app");
        } catch (Exception error) { throw new RuntimeException(error); }
    }
    @Override public void onCreate(Bundle args) {
        widgetId = Integer.parseInt(args.getString("widget_id"));
        super.onCreate(args);
    }
    private JSONObject widgets() throws Exception {
        final String[] value = {null};
        main(() -> {
            java.lang.reflect.Method call = home.getClass().getDeclaredMethod("call", String.class);
            call.setAccessible(true);
            value[0] = (String) call.invoke(null, "{\"action\":\"widgets\"}");
        });
        return new JSONObject(value[0]);
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            java.nio.file.Path file = new java.io.File(getTargetContext().getFilesDir(), "state.json").toPath();
            byte[] original = Files.readAllBytes(file);
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            final int[] count = {0};
            main(() -> count[0] = ((LinearLayout)field("favoriteDock")).getChildCount());
            result.putInt("dock_count", count[0]);
            check("Q06 invalid five-favorite state cannot crowd the dock", count[0] <= 4);
            check("Q06 semantic corruption loads safe defaults", state().getJSONArray("favorites").length() == 0);
            check("Q06 unreadable preferences cannot reconcile native widgets", !widgets().getBoolean("can_reconcile"));
            check("Q06 semantic corruption preserves the real configured widget binding",
                    AppWidgetManager.getInstance(getTargetContext()).getAppWidgetInfo(widgetId) != null);
            if (find(getUiAutomation().getRootInActiveWindow(), "Skip") != null) tap("Skip");
            TextView message = (TextView)field("message");
            String notice = message.getText().toString();
            android.view.accessibility.AccessibilityNodeInfo explanation = node(notice);
            android.graphics.Rect visible = new android.graphics.Rect();
            check("Q06 semantic corruption gives a visible preserved-state explanation",
                    message.isShown() && message.getAlpha() > 0 && message.getGlobalVisibleRect(visible)
                    && !visible.isEmpty() && explanation.isVisibleToUser()
                    && notice.contains("Could not save preferences"));
            search("Clock"); node("Open Clock");
            // Close the keyboard and allow its native layout transition to finish before tapping.
            getUiAutomation().waitForIdle(300, 5000); tap("Open Clock");
            long deadline = SystemClock.uptimeMillis() + 10000;
            boolean launched = false;
            do {
                android.view.accessibility.AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
                if (root != null && "com.android.deskclock".contentEquals(root.getPackageName())) { launched = true; break; }
                SystemClock.sleep(100);
            } while (SystemClock.uptimeMillis() < deadline);
            check("Q06 semantic corruption still allows a selected app launch", launched);
            check("Q06 failed recovery writes preserve the original semantic-corruption bytes",
                    Arrays.equals(original, Files.readAllBytes(file)));
            check("Q06 launching during recovery retains the configured widget binding",
                    AppWidgetManager.getInstance(getTargetContext()).getAppWidgetInfo(widgetId) != null);
            result.putString("checks", checks.toString()); finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString()); result.putString("checks", checks.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
