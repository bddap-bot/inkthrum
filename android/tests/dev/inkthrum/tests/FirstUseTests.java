package dev.inkthrum.tests;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.MotionEvent;
import android.widget.AbsListView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Run after clearing the application, with Inkthrum set as Home. */
public final class FirstUseTests extends PreferenceTests {
    private static final String TALK = "Hold to talk. Speak an app name and release.";
    private final JSONArray failures = new JSONArray();

    private void expect(String description, boolean ok) throws Exception {
        if (!ok) failures.put(description);
        checks.put(new JSONObject().put("case", description).put("passed", ok));
    }

    private String message() throws Exception {
        return ((TextView)field("message")).getText().toString();
    }

    private boolean visible(String label) {
        return find(getUiAutomation().getRootInActiveWindow(), label) != null;
    }

    private void denial() throws Exception {
        tap(TALK);
        tap("Deny");
        checkEventually("Denial explains fallback", () -> message().contains("Microphone denied"));
        Rect button = new Rect();
        node(TALK).getBoundsInScreen(button);
        touch(MotionEvent.ACTION_DOWN, button.centerX(), button.centerY());
        SystemClock.sleep(500);
        String retry = message();
        touch(MotionEvent.ACTION_UP, button.centerX(), button.centerY());
        expect("Retry shows one microphone notice", retry.contains("Microphone") &&
                retry.indexOf("Microphone") == retry.lastIndexOf("Microphone"));
        tap("Deny");
        SystemClock.sleep(900);
        expect("Permanent denial points to settings without suggesting another hold",
                message().contains("app settings") && !message().contains("Hold to talk again"));
        home();
        expect("The microphone denial does not follow the user home", !message().contains("Microphone"));
    }

    private void discoverability() throws Exception {
        home();
        expect("Distinct launcher preferences label", ((TextView)field("settingsButton")).getText().toString().equals("Customize"));
        expect("The writing hint distinguishes the list from controls", visible("Draw on the list to find an app"));
        settings("Hidden apps");
        expect("Empty hidden list explains search too", message().contains("search"));
        pin("Clock", 1);
        home();
        expect("Home fills six suggestions without repeating a favorite",
                ((JSONArray)field("rows")).length() == 6 && !field("rows").toString().contains("Clock"));
        longPress("Favorite Clock");
        boolean unpin = visible("Unpin favorite");
        expect("Favorite menu offers unpin instead of pin", unpin && !visible("Pin favorite"));
        if (unpin) {
            tap("Unpin favorite");
            checkEventually("Unpin restores Clock to suggestions", () -> field("rows").toString().contains("Clock"));
            check("Unpin removes the exact dock entry", state().getJSONArray("favorites").length() == 0);
            pin("Clock", 1);
            home();
            longPress("Favorite Clock");
        }
        expect("Hide explains removal from home and search", visible("Hide from home and search"));
        tap(visible("Hide from home and search") ? "Hide from home and search" : "Hide from suggestions");
        home();
        tap("All apps");
        tap("Jump to a letter");
        tap("C");
        node("Open Café");
        String marker = "Open Clock · Hidden from home and search";
        boolean marked = visible(marker);
        expect("Hidden Clock marked visually and accessibly", marked && "Hidden · Clock".contentEquals(node(marker).getText()));
        longPress(marked ? marker : "Open Clock");
        expect("A hidden drawer entry offers restore", visible("Restore to home and search"));
        tap("Restore to home and search");
        home();
        tap("All apps");
        tap("Jump to a letter");
        tap("C");
        node("Open Clock");
        expect("Restore clears the marker", visible("Open Clock") && !visible(marker));
    }

    private void overflow(boolean speech) throws Exception {
        home();
        tap("All apps");
        JSONArray apps = (JSONArray)field("rows");
        home();
        // Hold the result set constant so this also exercises small catalogs.
        main(() -> {
            java.lang.reflect.Method show = home.getClass().getDeclaredMethod("show", JSONObject.class);
            show.setAccessible(true);
            JSONObject result = new JSONObject().put("apps", apps).put("query", speech ? "" : "a");
            if (speech) result.put("heard", "clock");
            show.invoke(home, result);
        });
        SystemClock.sleep(400);
        AbsListView list = (AbsListView)field("list");
        Rect bounds = new Rect();
        main(() -> list.getGlobalVisibleRect(bounds));
        check("Test data overflows the visible list", list.canScrollVertically(1));
        int x = speech ? bounds.centerX() : bounds.left + Math.round(28 * home.getResources().getDisplayMetrics().density);
        swipe(x, bounds.bottom - 24, x, bounds.top + 24);
        SystemClock.sleep(950);
        expect(speech ? "Swipe through speech matches" : "Swipe along icons to see more matches",
                list.getFirstVisiblePosition() > 0 && (Boolean)field("showingSpeech") == speech &&
                ((TextView)field("query")).getText().toString().equals(speech ? "" : "a"));
    }

    private void dragAcross(String label) throws Exception {
        Rect row = new Rect();
        node(label).getBoundsInScreen(row);
        swipe(row.left + row.width()/4, row.centerY(), row.right - row.width()/4, row.centerY());
        SystemClock.sleep(600);
    }

    private void choices() throws Exception {
        home();
        tap("Launcher settings");
        dragAcross("Appearance");
        expect("Sideways drag in settings selects nothing", visible("Your home"));
        sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK);
        home();
        longPress("Open Clock");
        dragAcross("Pin favorite");
        expect("Sideways drag in the app menu selects nothing", visible("App information"));
        tap("Cancel");
        home();
        tap("All apps");
        tap("Jump to a letter");
        dragAcross("C");
        expect("Sideways drag in the index selects nothing", visible("Cancel"));
        if (visible("Cancel")) tap("Cancel");
    }

    private void location() throws Exception {
        settings("Location learning");
        tap("Enable");
        tap("Deny");
        checkEventually("Location denial explains fallback", () -> message().contains("Location denied"));
        home();
        SystemClock.sleep(550);
        expect("Home restores six rows after location denial", ((AbsListView)field("list")).getChildCount() == 6);
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            tap("Skip");
            denial();
            choices();
            overflow(false);
            overflow(true);
            location();
            discoverability();
            result.putString("checks", checks.toString());
            if (failures.length() > 0) throw new AssertionError(failures.toString());
            finish(Activity.RESULT_OK, result);
        } catch (Throwable e) {
            result.putString("failure", e.toString());
            result.putString("checks", checks.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
