package dev.inkthrum.tests;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityNodeInfo;
import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;

/** English phone with fresh data, default home role and READ_CONTACTS granted. */
public class LegibilityTests extends ContactTests {
    private boolean paper, extra;
    private File dir;
    @Override public void onCreate(Bundle args) {
        extra = "yes".equals(args.getString("extra"));
        paper = "yes".equals(args.getString("paper"));
        super.onCreate(args);
    }

    private void labels(PrintWriter out, AccessibilityNodeInfo n) {
        if (n == null) return;
        if (n.isVisibleToUser() && n.getText() != null) {
            Rect r = new Rect();
            n.getBoundsInScreen(r);
            out.println(r.flattenToString()+" "+n.getText().toString().replace('\n',' '));
        }
        for (int i=0; i<n.getChildCount(); i++) labels(out,n.getChild(i));
    }

    private void shot(String name) throws Exception {
        waitForIdleSync();
        getUiAutomation().waitForIdle(250,5000);
        SystemClock.sleep(350);
        try (PrintWriter out = new PrintWriter(new File(dir,name+".txt"));
             FileOutputStream png = new FileOutputStream(new File(dir,name+".png"))) {
            labels(out,getUiAutomation().getRootInActiveWindow());
            Bitmap image = getUiAutomation().takeScreenshot();
            image.compress(Bitmap.CompressFormat.PNG,100,png);
            image.recycle();
        }
        check(name);
    }

    private void choices() throws Exception {
        tap("Launcher settings");shot("customize");
        tap("Appearance");shot("appearance");tap("Icon style");shot("icons");tap("Cancel");
        String[] rows = {"Web actions","Search provider","Contact search","Location learning",
                         "Calendar events","Media controls","Weather","Usage insight","Reset learning","Input guide"};
        for (String name : rows) {
            home();tap("Launcher settings");node("Your home");
            tapListChoice(name);
            shot(name.replace(' ','-'));
            if (name.equals("Weather")) { tap("Units");shot("units"); }
            if (name.equals("Input guide")) tap("Got it");
            else if (name.equals("Usage insight")) tap("Close");
            else if (name.equals("Contact search")) tap("Enable");
            else shell("input keyevent BACK");
        }
        home();tap("Launcher settings");
        swipe(370,950,370,250);SystemClock.sleep(1000);shot("settings-middle");
        swipe(370,950,370,250);SystemClock.sleep(1000);shot("settings-end");
        tap("Close");
    }

    private void apps() throws Exception {
        home();tap("All apps");shot("drawer");tap("Jump to a letter");shot("alphabet");tap("Cancel");
        home();tap("Type an app name");shot("type");
        search("zzzzzzz");shot("empty");
        search("Clock");shot("results");longPress("Open Clock");shot("app-menu");
        tap("Pin favorite");shot("pin");tap("Slot 1 · Empty");
        pin("Files",2);home();shot("dock");
        longPress("Favorite Clock");shot("pinned-menu");tap("Swap favorite");shot("swap");tap("Cancel");
        settings("Favorites");shot("favorites");tap("1 · Clock");shot("edit-favorite");
        tap("Replace");shot("replace");tap("Cancel");
        search("Contacts");longPress("Open Contacts");tap("Hide from home and search");
        settings("Hidden apps");shot("hidden");tap("Contacts");
    }

    private void widgets() throws Exception {
        home();tap("Widgets");shot("widgets-empty");
        tap("Add widget");tapListChoice("Analog clock");node("Manage widget 1");shot("widgets");
        tap("Manage widget 1");shot("manage");tap("Resize");shot("resize");tap("Cancel");
        tap("Manage widget 1");tap("Use light background");
        tap("Manage widget 1");tap("Use dark background");
        tap("Manage widget 1");tap("Remove");tap("Close widgets");
    }

    private android.widget.ScrollView findScroll(android.view.View view) {
        if (view instanceof android.widget.ScrollView && (view.canScrollVertically(1) || view.canScrollVertically(-1))) return (android.widget.ScrollView)view;
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group=(android.view.ViewGroup)view;
            for (int i=0;i<group.getChildCount();i++) {
                android.widget.ScrollView found=findScroll(group.getChildAt(i));
                if (found!=null) return found;
            }
        }
        return null;
    }

    private void more() throws Exception {
        tap("Launcher settings");
        node("Your home");
        for (int i=0;i<5;i++) {
            final int offset = 600 * i;
            main(() -> {
                java.util.Set<?> dialogs=(java.util.Set<?>)field("dialogs");
                android.app.Dialog current=(android.app.Dialog)dialogs.iterator().next();
                android.widget.ScrollView scroll=findScroll(current.getWindow().getDecorView());
                scroll.scrollTo(0,offset);
            });
            shot("scroll-"+i);
        }
        check("last setting visible",node("Writing, typing and speaking").isVisibleToUser());
        tap("Close");
        Rect button=new Rect();
        node("Hold to talk. Speak an app name and release.").getBoundsInScreen(button);
        touch(android.view.MotionEvent.ACTION_DOWN,button.centerX(),button.centerY());
        shot("listening");
        touch(android.view.MotionEvent.ACTION_UP,button.centerX(),button.centerY());
        shot("decoding");
        home();
        settings("Web actions");tap("Enable");search("Clock");shot("web-result");
        settings("Calendar events");tap("Enable");
        settings("Weather");tap("Enable");
        home();shot("headers");
        settings("Media controls");tap("Enable");
        android.media.session.MediaSession session =
            new android.media.session.MediaSession(getTargetContext(),"silent-visual-test");
        try {
            session.setPlaybackState(new android.media.session.PlaybackState.Builder()
                    .setActions(android.media.session.PlaybackState.ACTION_PAUSE
                            | android.media.session.PlaybackState.ACTION_SKIP_TO_PREVIOUS
                            | android.media.session.PlaybackState.ACTION_SKIP_TO_NEXT)
                    .setState(android.media.session.PlaybackState.STATE_PLAYING,0,1).build());
            session.setMetadata(new android.media.MediaMetadata.Builder().putString(
                    android.media.MediaMetadata.METADATA_KEY_TITLE,"Sample playback").build());
            session.setActive(true);
            node("Pause playback");shot("media");
        } finally {session.release();}
        main(()->{
            Object widgets=field("widgetAccess");
            java.lang.reflect.Method show=widgets.getClass().getDeclaredMethod("error",String.class);
            show.setAccessible(true);
            show.invoke(widgets,"This widget cannot be opened. Try another widget.");
        });
        shot("widget-error");
    }

    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            dir = new File(getTargetContext().getFilesDir(),"screens");
            dir.mkdirs();
            fixture();
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            node("Skip");shot("guide");tap("Skip");
            if (paper) { settings("Appearance");tap("Show wallpaper"); }
            home();
            if (extra) { more();finish(Activity.RESULT_OK,result);return; }
            shot("home");
            swipe(395,355,390,745);SystemClock.sleep(1400);shot("ink");home();
            widgets();
            choices();
            home();tap("Find contact");shot("contacts");
            Bundle text=new Bundle();
            text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"Friend");
            node("Contact name").performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,text);
            node("Café Friend · 5550100");shot("contact-list");tap("Café Friend · 5550100");
            shot("contact-actions");tap("Cancel");home();
            apps();
            finish(Activity.RESULT_OK,result);
        } catch (Throwable error) {
            result.putString("failure",error.toString());
            result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));
            finish(Activity.RESULT_CANCELED,result);
        }
    }
}
