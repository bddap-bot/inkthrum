package dev.inkthrum.tests;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;

/** Cold-start recovery must not mistake unavailable saved state for an empty host. */
public class WidgetInitTests extends PreferenceTests {
    private String phase;
    private int expectedId;

    @Override public void onCreate(Bundle args) {
        phase = args.getString("phase", "prepare");
        expectedId = Integer.parseInt(args.getString("id", "0"));
        super.onCreate(args);
    }

    private JSONObject widgets() throws Exception {
        final String[] response = {null};
        main(() -> {
            java.lang.reflect.Method call = home.getClass().getDeclaredMethod("call", String.class);
            call.setAccessible(true);
            response[0] = (String) call.invoke(null, "{\"action\":\"widgets\"}");
        });
        return new JSONObject(response[0]);
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (phase.equals("prepare")) {
                if (find(getUiAutomation().getRootInActiveWindow(), "Skip") != null) tap("Skip");
                tap("Widgets"); tap("Add widget"); tapListChoice("Inkthrum widget");
                long deadline = SystemClock.uptimeMillis() + 10000;
                while (find(getUiAutomation().getRootInActiveWindow(), "Save widget") == null
                        && SystemClock.uptimeMillis() < deadline) {
                    if (find(getUiAutomation().getRootInActiveWindow(), "Create") != null) tap("Create");
                    else if (find(getUiAutomation().getRootInActiveWindow(), "Allow") != null) tap("Allow");
                    else SystemClock.sleep(100);
                }
                node("Save widget"); tap("Save widget"); node("Add widget");
                JSONArray saved = widgets().getJSONArray("widgets");
                check("Q06 prepare one confirmed real widget", saved.length() == 1);
                int id = saved.getJSONObject(0).getInt("id");
                result.putInt("widget_id", id);
                node("Configured widget " + id);
                check("Q06 configured widget has a native host binding",
                        AppWidgetManager.getInstance(getTargetContext()).getAppWidgetInfo(id) != null);
            } else if (phase.equals("verify")) {
                int labelLength = 0;
                for (LauncherActivityInfo activity : getTargetContext().getSystemService(LauncherApps.class)
                        .getActivityList("dev.inkthrum.invalidfixture", Process.myUserHandle()))
                    labelLength = activity.getLabel().length();
                JSONObject state = widgets();
                boolean bound = AppWidgetManager.getInstance(getTargetContext()).getAppWidgetInfo(expectedId) != null;
                result.putInt("invalid_label_characters", labelLength);
                result.putBoolean("host_bound", bound);
                result.putString("widget_state", state.toString());
                check("Q06 oversized-label fixture reaches the platform catalog", labelLength == 257);
                check("Q06 cold startup with invalid catalog preserves the native widget binding", bound);
                JSONArray saved = state.getJSONArray("widgets");
                check("Q06 saved widget preferences remain available after catalog validation",
                        saved.length() == 1 && saved.getJSONObject(0).getInt("id") == expectedId);
                check("Q06 saved onboarding choice survives oversized label", state().getBoolean("tutorial_seen"));
                check("Q02 bounded label diagnostic is visible",
                        ((android.widget.TextView)field("message")).getText().toString().contains("shortened"));
                tap("Widgets"); node("Configured widget " + expectedId); tap("Close widgets");
                check("Q06 saved widget RemoteViews remain usable after cold start");
                search("Clock"); node("Open Clock");
                check("Q02 unrelated apps remain searchable with oversized label");
                tap("Open Clock");
                long deadline = SystemClock.uptimeMillis() + 10000;
                boolean launched = false;
                while (SystemClock.uptimeMillis() < deadline) {
                    android.view.accessibility.AccessibilityNodeInfo root = getUiAutomation().getRootInActiveWindow();
                    if (root != null && "com.android.deskclock".contentEquals(root.getPackageName())) { launched = true; break; }
                    SystemClock.sleep(100);
                }
                check("Q02 selected unrelated app launches with oversized label", launched);
                home();
                java.io.File file = new java.io.File(getTargetContext().getFilesDir(), "state.json");
                check("Q02 confirmed launch can still save preferences",
                        state().getLong("launches") == 1 && file.length() <= 4 * 1024 * 1024);
                JSONObject persisted = new JSONObject(new String(java.nio.file.Files.readAllBytes(file.toPath()),
                        java.nio.charset.StandardCharsets.UTF_8)).getJSONObject("preferences");
                JSONObject usage = persisted.getJSONObject("usage");
                long persistedLaunches = 0;
                java.util.Iterator<String> keys = usage.keys();
                while (keys.hasNext()) persistedLaunches += usage.getJSONObject(keys.next()).getLong("count");
                check("Q02 confirmed launch and widget are present in committed storage",
                        persistedLaunches == 1 && persisted.getJSONArray("widgets").getJSONObject(0).getInt("id") == expectedId);
            } else throw new IllegalArgumentException("Unknown test phase");
            result.putString("checks", checks.toString());
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());
            result.putString("checks", checks.toString());
            result.putString("ui", dump(getUiAutomation().getRootInActiveWindow()));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
