package dev.inkthrum.tests;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import org.json.JSONObject;

/** Fresh data, default Home. Collect independent failures before failing the run. */
public final class ReturnTests extends PreferenceTests {
    private int failures;

    private boolean visible(String label) {
        return find(getUiAutomation().getRootInActiveWindow(), label) != null;
    }

    private void expect(String name, boolean ok) throws Exception {
        checks.put(new JSONObject().put("case", name).put("passed", ok));
        if (!ok) failures++;
    }

    private void favorites() throws Exception {
        search("Clock");
        longPress("Open Clock");
        tap("Pin favorite");
        expect("First slot chooser states capacity", visible("Pin Clock · 4 slots"));
        expect("Pin explains why only the next slot is empty",
                visible("Favorites fill in order. Reorder them in Customize."));
        tap("Slot 1 · Empty");
        home();
        node("Favorite Clock");
        android.widget.LinearLayout dock = (android.widget.LinearLayout) field("favoriteDock");
        android.widget.Button first = (android.widget.Button) dock.getChildAt(0);
        android.graphics.drawable.RippleDrawable ripple =
                (android.graphics.drawable.RippleDrawable) first.getBackground();
        android.graphics.drawable.GradientDrawable shape =
                (android.graphics.drawable.GradientDrawable) ripple.getDrawable(0);
        expect("Favorite is a distinct filled button with a readable label",
                shape.getColor().getDefaultColor() != (Integer)field("background") &&
                first.getTextSize() >= android.util.TypedValue.applyDimension(
                        android.util.TypedValue.COMPLEX_UNIT_SP, 14, first.getResources().getDisplayMetrics()) - 0.5f);
        tap("Favorite Clock");
        SystemClock.sleep(800);
        expect("Pinned Clock launches", shell("dumpsys activity activities").matches("(?s).*mResumedActivity:[^\n]*com.android.deskclock.*"));
        home();
        search("Clock");
        node("Open Clock");
        expect("No duplicate Clock in search", !visible("Favorite Clock"));
        longPress("Open Clock");
        tap("Unpin and hide from home and search");
        home();
        tap("All apps");
        tap("Jump to a letter");
        tap("C");
        longPress("Open Clock · Hidden from home and search");
        expect("Pin explains restoration", visible("Pin favorite and restore to search"));
        tap("Cancel");
    }

    private void widgets() throws Exception {
        home();
        tap("Widgets");
        home();
        SystemClock.sleep(500);
        expect("Home closes Widgets", visible("Widgets") && !visible("Add widget"));
        if (!visible("Add widget")) tap("Widgets");
        longPress("Add widget");
        node("Choose widget");
        shell("input keyevent BACK");
        SystemClock.sleep(800);
        expect("Picker Back leaves Add available", visible("Add widget") && !visible("Widget action"));
        if (visible("Widget action")) tap("Close");
        if (!visible("Add widget")) tap("Widgets");
        tap("Add widget");
        SystemClock.sleep(800);
        expect("Retry reaches system picker", visible("Choose widget"));
        if (!visible("Choose widget")) return;
        home();
        SystemClock.sleep(600);
        expect("Home abandons picker", visible("Widgets") && !visible("Add widget"));
        if (visible("Add widget")) tap("Close widgets");
        // A canceled or duplicate callback can carry a missing or invalid widget ID.
        main(() -> {
            java.lang.reflect.Method method = home.getClass().getDeclaredMethod(
                    "onActivityResult", int.class, int.class, Intent.class);
            method.setAccessible(true);
            method.invoke(home, 10, Activity.RESULT_CANCELED,
                    new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1));
        });
        SystemClock.sleep(400);
        expect("Late result leaves Home alone", visible("Widgets") && !visible("Widget action"));
    }

    @Override public void onStart() {
        Bundle out = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            tap("Skip");
            favorites();
            widgets();
            if (failures != 0) throw new AssertionError(failures + " failed checks");
        } catch (Throwable error) {
            out.putString("failure", error.toString());
            out.putString("ui", dump(getUiAutomation().getRootInActiveWindow()));
        }
        out.putString("checks", checks.toString());
        finish(out.containsKey("failure") ? Activity.RESULT_CANCELED : Activity.RESULT_OK, out);
    }
}
