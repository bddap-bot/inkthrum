package dev.inkthrum.tests;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.TextView;
import org.json.JSONObject;

/** Failed native opt-out actions must explicitly say the saved choice is unchanged. */
public class OptOutTests extends PreferenceTests {
    private String feature, title;
    private boolean restore;
    @Override public void onCreate(Bundle args) {
        feature = args.getString("feature");
        title = feature.equals("location") ? "Location learning" : feature.equals("contacts") ? "Contact search"
                : feature.equals("calendar") ? "Calendar events" : "Media controls";
        restore = "true".equals(args.getString("restore"));
        super.onCreate(args);
    }
    private JSONObject persisted() throws Exception {
        java.io.File file = new java.io.File(getTargetContext().getFilesDir(), "state.json");
        if (file.length() > 4 * 1024 * 1024) throw new AssertionError("State exceeds bound");
        return new JSONObject(new String(java.nio.file.Files.readAllBytes(file.toPath()),
                java.nio.charset.StandardCharsets.UTF_8)).getJSONObject("preferences");
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        java.io.File blocker = new java.io.File(getTargetContext().getFilesDir(), "state.json.tmp");
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (restore) {
                check("Q06 " + feature + " successful opt-out survives process restart", !state().getBoolean(feature + "_enabled"));
                check("Q06 " + feature + " disabled consent remains committed", !persisted().getBoolean(feature + "_enabled"));
            } else {
                tap("Skip"); settings(title); tap("Enable");
                check("Q06 " + feature + " is enabled through native settings", state().getBoolean(feature + "_enabled"));
                if (!blocker.mkdir()) throw new AssertionError("Could not block temporary save path");
                settings(title); tap("Disable");
                check("Q06 " + feature + " failed opt-out keeps prior effective consent", state().getBoolean(feature + "_enabled"));
                long end = SystemClock.uptimeMillis() + 5000;
                boolean visible = false;
                do {
                    TextView notice = (TextView) field("message");
                    String text = notice.getText().toString();
                    android.graphics.Rect bounds = new android.graphics.Rect();
                    visible = text.contains("Could not save preferences. Existing choices are unchanged.")
                            && notice.isShown() && notice.getGlobalVisibleRect(bounds)
                            && find(getUiAutomation().getRootInActiveWindow(), text) != null;
                    if (visible) break;
                    SystemClock.sleep(100);
                } while (SystemClock.uptimeMillis() < end);
                result.putString("notice", ((TextView)field("message")).getText().toString());
                check("Q06 " + feature + " failed opt-out visibly explains unchanged choice", visible);
                check("Q06 " + feature + " failed opt-out preserves committed consent", persisted().getBoolean(feature + "_enabled"));
                if (!blocker.delete()) throw new AssertionError("Could not unblock temporary save path");
                settings(title); tap("Disable");
                check("Q06 " + feature + " retry disables effective consent", !state().getBoolean(feature + "_enabled"));
                check("Q06 " + feature + " retry commits disabled consent", !persisted().getBoolean(feature + "_enabled"));
            }
            result.putString("checks", checks.toString()); finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());result.putString("checks", checks.toString());finish(Activity.RESULT_CANCELED, result);
        } finally { if (blocker.isDirectory()) blocker.delete(); }
    }
}
