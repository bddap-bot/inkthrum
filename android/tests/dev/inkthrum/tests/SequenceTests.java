package dev.inkthrum.tests;

import android.app.Activity;
import android.app.UiAutomation;
import android.content.Intent;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Disposable emulator only. Start with fresh data, Home role and RECORD_AUDIO granted. */
public final class SequenceTests extends PreferenceTests {
    private static final String TALK = "Hold to talk. Speak an app name and release.";
    private static final String TYPE = "Type an app name";
    private int seed, limit, seconds, count, verified;
    private Random random;
    private long start;
    private final StringBuilder replay = new StringBuilder();

    @Override public void onCreate(Bundle args) {
        seed = Integer.parseInt(args.getString("seed", "3107"));
        limit = Integer.parseInt(args.getString("actions", "50"));
        seconds = Integer.parseInt(args.getString("seconds", "600"));
        random = new Random(seed);
        super.onCreate(args);
    }

    private void checkpoint(String status) {
        Bundle b = new Bundle();
        b.putString("walk", seed+" "+count+" "+verified+" "+(SystemClock.elapsedRealtime()-start)
                +" "+status+" "+replay);
        sendStatus(1,b);
        replay.setLength(0);
    }

    private void key(int code) {
        for (int action : new int[]{KeyEvent.ACTION_DOWN,KeyEvent.ACTION_UP}) {
            // Policy intercepts Home, sleep and recents before window delivery.
            getUiAutomation().injectInputEvent(new KeyEvent(SystemClock.uptimeMillis(),SystemClock.uptimeMillis(),action,code,0,0,android.view.KeyCharacterMap.VIRTUAL_KEYBOARD,0,0,android.view.InputDevice.SOURCE_KEYBOARD),true);
        }
    }

    private AccessibilityNodeInfo window() {
        return getUiAutomation().getRootInActiveWindow();
    }

    private boolean has(String name) { return find(window(),name)!=null; }

    private void await(String description, Condition test) throws Exception {
        long until = SystemClock.uptimeMillis()+6000;
        do {
            if (test.holds()) return;
            SystemClock.sleep(60);
        } while (SystemClock.uptimeMillis()<until);
        throw new AssertionError(description);
    }

    private Rect box(AccessibilityNodeInfo node) {
        Rect r = new Rect();
        node.getBoundsInScreen(r);
        return r;
    }

    private void click(Rect r) {
        touch(MotionEvent.ACTION_DOWN,r.centerX(),r.centerY());
        touch(MotionEvent.ACTION_UP,r.centerX(),r.centerY());
    }

    private void press(String name) throws Exception {
        await(name,()->{
            AccessibilityNodeInfo target=find(window(),name);
            if (target!=null && !target.isVisibleToUser()) {
                target.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_SHOW_ON_SCREEN.getId());
                return false;
            }
            return target!=null && target.isVisibleToUser() && target.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        });
    }

    private void cleanHome() throws Exception {
        key(KeyEvent.KEYCODE_HOME);
        SystemClock.sleep(220);
        await("Home did not reset",()->home.hasWindowFocus() && has("Widgets") &&
                !(Boolean)field("allApps") && !(Boolean)field("showingSpeech") &&
                ((TextView)field("query")).length()==0 && field("speech")==null);
        TextView message=(TextView)field("message");
        if (message.isShown() && message.length()>0)
            throw new AssertionError("Unexpected Home notice "+message.getText());
    }

    private void verify() throws Exception {
        cleanHome();
        press(TYPE);
        await("editor focus",()->((View)field("query")).hasFocus());
        Bundle input=new Bundle();
        input.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"c");
        await("editable query",()->{
            AccessibilityNodeInfo editor=find(window(),TYPE);
            return editor!=null && editor.isEditable() && editor.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,input);
        });
        await("letter",()->"c".contentEquals(((TextView)field("query")).getText()));
        cleanHome();
        press("Widgets");
        press("Add widget");
        await("system picker",()->has("Choose widget"));
        SystemClock.sleep(500); // Android can still drop Back during the app switch.
        key(KeyEvent.KEYCODE_BACK);
        await("picker cancellation",()->has("Add widget"));
        cleanHome();
        Rect talk=box(node(TALK));
        touch(MotionEvent.ACTION_DOWN,talk.centerX(),talk.centerY());
        try {
            await("recording",()->field("speech")!=null && (Long)field("activeSpeechSession")!=0);
        } finally {
            touch(MotionEvent.ACTION_CANCEL,talk.centerX(),talk.centerY());
        }
        cleanHome();
        verified=count;
        checkpoint("ok");
    }

    private void targets(AccessibilityNodeInfo n, List<AccessibilityNodeInfo> choices) {
        if (n==null) return;
        if (n.isEnabled() && n.isVisibleToUser() && (n.isClickable() || n.isLongClickable())
                && !box(n).isEmpty()) choices.add(n);
        for (int i=0;i<n.getChildCount();i++) targets(n.getChild(i),choices);
    }

    private void stroke(int x,int y,int dx,int dy,boolean bend) {
        touch(0,x,y);
        for (int i=1;i<=5;i++) {
            touch(2,x+dx*i/5,y+dy*i/5+(bend?Math.min(i,5-i)*45:0));
            SystemClock.sleep(10);
        }
        touch(1,x+dx,y+dy);
    }

    private void step() throws Exception {
        int roll=random.nextInt(1000);
        AccessibilityNodeInfo root=window();
        String pkg=root==null?"":String.valueOf(root.getPackageName());
        String tree=dump(root);
        if (tree.contains("isn't responding") || tree.contains("keeps stopping") ||
                tree.contains("Widget action") || tree.contains("temporarily unavailable") ||
                tree.contains("could not start") || tree.contains("timed out"))
            throw new AssertionError("Unexpected error "+tree);
        if (roll<10) {
            replay.append(" sleep/wake");
            key(KeyEvent.KEYCODE_SLEEP);
            SystemClock.sleep(450);
            key(KeyEvent.KEYCODE_WAKEUP);
            shell("wm dismiss-keyguard");
            SystemClock.sleep(400);
        } else if (roll<30) {
            replay.append(" rotate");
            getUiAutomation().setRotation(home.getResources().getConfiguration().orientation==1
                    ? UiAutomation.ROTATION_FREEZE_90 : UiAutomation.ROTATION_FREEZE_0);
            SystemClock.sleep(450);
        } else if (roll<45) {
            replay.append(" recents/return");
            key(KeyEvent.KEYCODE_APP_SWITCH);
            SystemClock.sleep(500);
            key(KeyEvent.KEYCODE_BACK);
            SystemClock.sleep(250);
        } else if (roll<125 || root==null) {
            replay.append(" Home");
            key(KeyEvent.KEYCODE_HOME);
            SystemClock.sleep(175);
        } else if (roll<225 || !"dev.inkthrum".equals(pkg)) {
            boolean external=!"dev.inkthrum".equals(pkg);
            boolean picker=tree.contains("Choose widget");
            boolean leave=external && !picker && random.nextBoolean();
            replay.append(leave?" HomeFrom:": " Back:").append(picker?"picker":pkg);
            key(leave?KeyEvent.KEYCODE_HOME:KeyEvent.KEYCODE_BACK);
            if (external) SystemClock.sleep(225);
        } else if (roll<480) {
            Rect r=box(root);
            int w=r.width(), h=r.height(), x=r.centerX(), y=r.centerY();
            int which=random.nextInt(8);
            replay.append(" swipe").append(which);
            switch (which) {
                case 0: case 1: case 2: case 3:
                    boolean left=which%2==0;
                    stroke(left?r.left+1:r.right-2,which<2?y:r.bottom-h/5,(left?1:-1)*w/3,0,false);
                    break;
                case 4: case 5: stroke(x,y,0,(which==4?1:-1)*h/3,false); break;
                case 6: stroke(x+w/4,y,-w/2,0,false); break;
                default: stroke(x-w/5,y-h/8,w/3,h/6,true);
            }
        } else if (roll<605 && ((View)field("query")).hasFocus() && home.hasWindowFocus()) {
            int code=KeyEvent.KEYCODE_A+random.nextInt(26);
            replay.append(" key").append(code);
            key(code);
        } else {
            List<AccessibilityNodeInfo> choices=new ArrayList<>();
            targets(root,choices);
            if (choices.size()>1 && random.nextInt(5)!=0) {
                // Exercise local controls more often than launching other apps.
                List<AccessibilityNodeInfo> local=new ArrayList<>();
                for (AccessibilityNodeInfo option:choices) {
                    String description=String.valueOf(option.getContentDescription());
                    if (!description.startsWith("Open ") && (option.getText()!=null || option.getContentDescription()!=null))
                        local.add(option);
                }
                if (!local.isEmpty()) choices=local;
            }
            if (choices.isEmpty()) {
                replay.append(" Back");
                key(KeyEvent.KEYCODE_BACK);
                return;
            }
            AccessibilityNodeInfo target=choices.get(random.nextInt(choices.size()));
            String label=target.getContentDescription()!=null?target.getContentDescription().toString():
                    String.valueOf(target.getText());
            Rect r=box(target);
            boolean hold=roll>930 || (target.isLongClickable() && random.nextInt(4)==0);
            replay.append(hold?" hold[":" tap[").append(label).append("]");
            if (hold) {
                touch(0,r.centerX(),r.centerY());
                SystemClock.sleep(610);
                if (random.nextBoolean()) touch(2,r.centerX()+85,r.centerY());
                touch(1,r.centerX(),r.centerY());
            } else if (TALK.equals(label) || random.nextInt(4)==0) click(r);
            else if (!target.performAction(AccessibilityNodeInfo.ACTION_CLICK))
                throw new IllegalStateException("Stale target");
            // Let external activities acquire focus before sending another event.
            if (label.startsWith("Default home")) SystemClock.sleep(1400);
            if ("android.widget.TextClock".contentEquals(target.getClassName()) ||
                    label.startsWith("Open ") || label.startsWith("Favorite ")) SystemClock.sleep(650);
        }
    }

    private void menuMove() throws Exception {
        getUiAutomation().setRotation(UiAutomation.ROTATION_FREEZE_90);
        SystemClock.sleep(1200);
        cleanHome();
        Rect area=box(node("Open Café"));
        int x=area.centerX(),y=area.centerY();
        for (int n=0;n<limit;n++) {
            SystemClock.sleep(500);
            int delay=1000+n%5*45;
            replay.append(" hold/move@").append(delay);
            touch(0,x,y);
            SystemClock.sleep(delay);
            if (!home.hasWindowFocus())
                throw new AssertionError("Focus transferred before the last MOVE");
            touch(2,x+75,y);
            touch(1,x+75,y);
            await("menu on lift",()->has("App information"));
            count++;
            checkpoint("delivered");
            cleanHome();
        }
        verified=count;
    }

    @Override public void onStart() {
        Bundle result=new Bundle();
        start=SystemClock.elapsedRealtime();
        try {
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            tap("Skip");
            if (seed < 0) {
                pin("Clock", 1);
                pin("Files", 2);
                cleanHome();
                longPress("Favorite Clock");
                tap("Swap favorite");
                cleanHome();
                await("dock restored", () -> has("Favorite Clock") && has("Favorite Files"));
            }
            if (seed==0) menuMove();
            else verify();
            while(count<limit && SystemClock.elapsedRealtime()-start<seconds*1000L) {
                int offset = replay.length();
                try {
                    step();
                } catch (IllegalStateException rejected) {
                    if (!"Android rejected injected touch".equals(rejected.getMessage()) &&
                            !"Stale target".equals(rejected.getMessage())) throw rejected;
                    replay.append("(rejected)");
                    SystemClock.sleep(250);
                    continue;
                }
                count++;
                android.util.Log.i("SequenceWalk",count+replay.substring(offset));
                SystemClock.sleep(55);
                if (count%50==0) verify();
            }
            if (verified<count) verify();
            result.putInt("verified",verified);
        } catch (Throwable error) {
            checkpoint("failed");
            result.putString("failure",android.util.Log.getStackTraceString(error));
            result.putString("ui",dump(window()));
        } finally {
            getUiAutomation().setRotation(UiAutomation.ROTATION_FREEZE_0);
        }
        finish(result.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
}
