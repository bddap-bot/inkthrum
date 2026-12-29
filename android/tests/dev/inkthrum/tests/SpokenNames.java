package dev.inkthrum.tests;

import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.view.View;
import android.widget.AbsListView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Exercise the actual button and report only rows visible before scrolling. */
public final class SpokenNames extends PreferenceTests {
    private String[] holds;

    @Override public void onCreate(Bundle args) {
        holds = args.getString("holds").split(",");
        super.onCreate(args);
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (find(getUiAutomation().getRootInActiveWindow(), "Skip") != null) tap("Skip");
            for (int i = 0; i < holds.length; i++) {
                Rect bounds = new Rect();
                node("Hold to talk. Speak an app name and release.").getBoundsInScreen(bounds);
                touch(MotionEvent.ACTION_DOWN, bounds.centerX(), bounds.centerY());
                checkEventually("Recording started", () -> field("speech") != null);
                Bundle ready = new Bundle();
                ready.putInt("play", i);
                sendStatus(1, ready);
                SystemClock.sleep(Integer.parseInt(holds[i]));
                touch(MotionEvent.ACTION_UP, bounds.centerX(), bounds.centerY());
                checkEventually("Recording decoded", () -> field("speech") == null);
                JSONObject report = new JSONObject();
                main(() -> {
                    JSONArray shown = new JSONArray();
                    AbsListView list = (AbsListView)field("list");
                    for (int j = 0; j < list.getChildCount(); j++) {
                        View row = list.getChildAt(j);
                        if (row instanceof TextView && row.isShown() && row.getGlobalVisibleRect(new Rect()))
                            shown.put(((TextView)row).getText().toString());
                    }
                    report.put("heard", field("heardPhrase")).put("shown", shown)
                            .put("message", ((TextView)field("message")).getText());
                });
                Bundle response = new Bundle();
                response.putString("trial", report.toString());
                sendStatus(2, response);
            }
            finish(android.app.Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());
            finish(android.app.Activity.RESULT_CANCELED, result);
        }
    }
}
