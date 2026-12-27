package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.lang.reflect.*;

public class FeatureTests extends Instrumentation {
    private Activity home;
    private final JSONArray checks = new JSONArray();
    private Throwable failure;
    public void onCreate(Bundle args) { super.onCreate(args); start(); }
    public void onStart() {
        Bundle result = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();
            runOnMainSync(() -> { try { speechCases(); } catch (Throwable e) { failure = e; } });
            if (failure != null) throw new AssertionError(failure);
            result.putString("checks", checks.toString()); finish(Activity.RESULT_OK, result);
        } catch (Throwable e) { result.putString("failure", e.toString()); result.putString("checks", checks.toString()); finish(Activity.RESULT_CANCELED, result); }
    }
    private Object field(String name) throws Exception { Field f=home.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(home); }
    private Object invoke(String name) throws Exception { Method m=home.getClass().getDeclaredMethod(name);m.setAccessible(true);return m.invoke(home); }
    private JSONObject core(String json) throws Exception { Method m=home.getClass().getDeclaredMethod("call",String.class);m.setAccessible(true);return new JSONObject((String)m.invoke(null,json)); }
    private void show(JSONObject response) throws Exception { Method m=home.getClass().getDeclaredMethod("show",JSONObject.class);m.setAccessible(true);m.invoke(home,response); }
    private void check(String name, boolean passed) throws Exception { if(!passed) throw new AssertionError(name); checks.put(new JSONObject().put("case",name).put("passed",true)); }
    private boolean stopped(Object recording) throws Exception {
        synchronized (recording) {
            Field f=recording.getClass().getDeclaredField("recorder");f.setAccessible(true);
            android.media.AudioRecord recorder=(android.media.AudioRecord)f.get(recording);
            return recorder==null || recorder.getState()==android.media.AudioRecord.STATE_UNINITIALIZED || recorder.getRecordingState()==android.media.AudioRecord.RECORDSTATE_STOPPED;
        }
    }
    private void speechCases() throws Exception {
        // Inject ASR hypotheses at the decoder boundary, then assert rendered native rows.
        JSONObject started=core("{\"action\":\"press\",\"permission\":true,\"on_device\":true}");
        core("{\"action\":\"release\"}");
        show(core(new JSONObject().put("action","speech").put("session",started.getLong("session")).put("alternatives",new JSONArray().put("open settigns")).toString()));
        JSONArray rows=(JSONArray)field("rows");
        check("P03 misheard-only hypothesis renders Settings first", rows.length()>0 && rows.getJSONObject(0).getString("label").equals("Settings"));
        started=core("{\"action\":\"press\",\"permission\":true,\"on_device\":true}");
        show(core(new JSONObject().put("action","speech").put("session",started.getLong("session")).put("alternatives",new JSONArray().put("nonsense").put("settings")).toString()));
        check("P03 multiple hypotheses preserve intended Settings", ((JSONArray)field("rows")).getJSONObject(0).getString("label").equals("Settings"));
        started=core("{\"action\":\"press\",\"permission\":true,\"on_device\":true}");
        show(core(new JSONObject().put("action","speech").put("session",started.getLong("session")).put("alternatives",new JSONArray().put("zzzzzzzzzz")).toString()));
        check("P03 no-match message and empty native adapter", ((JSONArray)field("rows")).length()==0 && ((TextView)field("message")).getText().toString().contains("No speech match"));
        started=core("{\"action\":\"press\",\"permission\":true,\"on_device\":true}");
        core("{\"action\":\"release\"}");
        show(core("{\"action\":\"search\",\"query\":\"Clock\"}"));
        show(core(new JSONObject().put("action","speech").put("session",started.getLong("session")).put("alternatives",new JSONArray().put("Settings")).toString()));
        check("P04 delayed result cannot replace newer visible query", ((EditText)field("query")).getText().toString().equals("Clock") && ((JSONArray)field("rows")).getJSONObject(0).getString("label").equals("Clock"));
        invoke("home");
        started=core("{\"action\":\"press\",\"permission\":true,\"on_device\":true}");
        core("{\"action\":\"release\"}");
        View surface=(View)field("ink");
        long t=SystemClock.uptimeMillis();
        MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,80,80,0);
        MotionEvent move=MotionEvent.obtain(t,t+50,MotionEvent.ACTION_MOVE,80,180,0);
        surface.dispatchTouchEvent(down);surface.dispatchTouchEvent(move);down.recycle();move.recycle();
        JSONObject stale=core(new JSONObject().put("action","speech").put("session",started.getLong("session")).put("alternatives",new JSONArray().put("Settings")).toString());
        check("P04 handwriting in progress invalidates delayed speech", !stale.has("apps"));
        invoke("home");
        show(core("{\"action\":\"press\",\"permission\":true,\"on_device\":true}"));
        check("P01 press creates recording adapter", field("speech")!=null);
        Object recording = field("speech");
        ((Runnable)field("speechTimeout")).run();
        check("P04 timeout stops actual AudioRecord", stopped(recording));
        check("P04 timeout closes microphone and shows recovery", field("speech")==null && ((TextView)field("message")).getText().toString().contains("timed out"));
        show(core("{\"action\":\"press\",\"permission\":true,\"on_device\":true}"));
        recording = field("speech");
        show(core("{\"action\":\"cancel\"}"));
        check("P04 cancellation stops actual AudioRecord", stopped(recording));
        check("P04 cancellation closes microphone", field("speech")==null);
        show(core("{\"action\":\"press\",\"permission\":true,\"on_device\":true}"));
        recording = field("speech");
        callActivityOnPause(home);
        check("P04 interruption stops actual AudioRecord", stopped(recording));
        check("P04 interruption closes microphone",field("speech")==null);
        callActivityOnResume(home);
    }
}
