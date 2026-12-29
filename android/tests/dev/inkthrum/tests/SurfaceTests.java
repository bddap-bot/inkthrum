package dev.inkthrum.tests;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.os.SystemClock;

/** Compare settled Home pixels after real settings taps with a newly created Home.
 * API 30, 720x1280, 320 dpi, English, three-button navigation, animations off.
 * Grant contacts, location, calendar and notification access, disable networking.
 */
public class SurfaceTests extends PreferenceTests {
    private Bitmap capture() throws Exception {
        node("Launcher settings");
        waitForIdleSync();
        SystemClock.sleep(600);
        return getUiAutomation().takeScreenshot();
    }

    private void compare(String key, String value) throws Exception {
        String label = key + "=" + value;
        checkEventually(label + " dialog dismissed", () -> home.hasWindowFocus());
        check(label + " applied", value.equals(state().getString(key)));
        Bitmap live = capture();
        Activity previous = home;
        main(previous::recreate);
        checkEventually(label + " new window", () -> home != previous && home.hasWindowFocus());
        Bitmap fresh = capture();
        check(label + " retained", value.equals(state().getString(key)));
        int different = 0;
        int[] a = new int[720], b = new int[720];
        for (int y = 48; y < 1184; y++) {
            live.getPixels(a, 0, 720, 0, y, 720, 1);
            fresh.getPixels(b, 0, 720, 0, y, 720, 1);
            for (int x = 0; x < 720; x++) {
                // The clock may cross a minute. Include the margin above the clock.
                if (x >= 40 && x < 216 && y >= 84 && y < 185) continue;
                if (a[x] != b[x]) different++;
            }
        }
        live.recycle();
        fresh.recycle();
        check(label + " changed pixels " + different, different == 0);
    }

    private void toggle(String key, String title, boolean enabled) throws Exception {
        settings(title);
        if (key.equals("wallpaper")) tap(enabled ? "Show wallpaper" : "Hide wallpaper");
        else if (key.equals("framed_icons")) {
            tap("Icon style");
            tap(enabled ? "Framed icons" : "Native icons");
        } else tap(enabled ? "Enable" : "Disable");
        compare(key, Boolean.toString(enabled));
    }

    private void cycle(String key, String title) throws Exception {
        if (state().getBoolean(key)) toggle(key, title, false);
        toggle(key, title, true);
        toggle(key, title, false);
        toggle(key, title, true);
    }

    public void onStart() {
        Bundle result = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (!state().getBoolean("tutorial_seen")) tap("Skip");
            cycle("wallpaper", "Appearance");
            for (boolean paper : new boolean[]{true, false}) {
                if (!paper) toggle("wallpaper", "Appearance", false);
                cycle("framed_icons", "Appearance");
                cycle("web_enabled", "Web actions");
                for (String provider : new String[]{"Google","Bing","DuckDuckGo","Google"}) {
                    settings("Search provider");
                    tap(provider);
                    compare("provider", provider.equals("DuckDuckGo") ? "duck_duck_go" : provider.toLowerCase(java.util.Locale.ROOT));
                }
                cycle("contacts_enabled", "Contact search");
                cycle("location_enabled", "Location learning");
                cycle("calendar_enabled", "Calendar events");
                cycle("media_enabled", "Media controls");
                cycle("weather_enabled", "Weather");
                for (String unit : new String[]{"Fahrenheit","Celsius","Fahrenheit"}) {
                    settings("Weather");
                    tap("Units");
                    tap(unit);
                    compare("weather_unit", unit.toLowerCase(java.util.Locale.ROOT));
                }
            }
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());
            result.putString("ui", dump(getUiAutomation().getRootInActiveWindow()));
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
