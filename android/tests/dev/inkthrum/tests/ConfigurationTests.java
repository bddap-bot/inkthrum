package dev.inkthrum.tests;

import android.app.*;
import android.content.*;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.lang.reflect.*;
import java.nio.file.Files;
import org.json.*;

/** Actual Activity recreation with accepted ink and decoder-boundary speech input. */
public class ConfigurationTests extends PreferenceTests {
    private String phase;
    @Override public void onCreate(Bundle args){phase=args.getString("phase");super.onCreate(args);}
    private JSONObject core(JSONObject request)throws Exception {
        final String[] response={null};main(()->{Method call=home.getClass().getDeclaredMethod("call",String.class);call.setAccessible(true);response[0]=(String)call.invoke(null,request.toString());});
        return new JSONObject(response[0]);
    }
    private JSONObject core(String action)throws Exception{return core(new JSONObject().put("action",action));}
    private void show(JSONObject response)throws Exception {main(()->{Method show=home.getClass().getDeclaredMethod("show",JSONObject.class);show.setAccessible(true);show.invoke(home,response);});}
    private String query()throws Exception{return ((EditText)field("query")).getText().toString();}
    private String letters()throws Exception {
        JSONArray result=new JSONArray();LinearLayout row=(LinearLayout)field("letters");
        for(int i=0;i<row.getChildCount();i++)result.put(((TextView)row.getChildAt(i)).getText().toString());
        return result.toString();
    }
    private String rows()throws Exception{return field("rows").toString();}
    private boolean visible(String description,String text)throws Exception {
        android.view.accessibility.AccessibilityNodeInfo view=node(description);
        Rect bounds=new Rect();view.getBoundsInScreen(bounds);
        return view.isVisibleToUser() && view.isEnabled() && !bounds.isEmpty() && text.contentEquals(view.getText());
    }
    private boolean visibleFirstResult()throws Exception {
        String label=((JSONArray)field("rows")).getJSONObject(0).getString("label");
        return visible("Open "+label,label);
    }
    private boolean visibleCorrection()throws Exception {
        TextView choice=(TextView)((LinearLayout)field("letters")).getChildAt(0);
        return visible(choice.getContentDescription().toString(),choice.getText().toString());
    }
    private void recreate(boolean night)throws Exception {
        Activity previous=home;
        if(night)shell("cmd uimode night yes");
        else main(()->previous.setRequestedOrientation(ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE));
        long end=SystemClock.uptimeMillis()+15000;
        while(SystemClock.uptimeMillis()<end){
            if(home!=previous && previous.isDestroyed() && !home.isDestroyed()){
                Configuration config=home.getResources().getConfiguration();
                if(night?(config.uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES:config.orientation==Configuration.ORIENTATION_LANDSCAPE)break;
            }
            SystemClock.sleep(50);
        }
        waitForIdleSync();SystemClock.sleep(300);
        Configuration config=home.getResources().getConfiguration();
        check("Q02 "+phase+" "+(night?"night mode":"rotation")+" actually recreates the Activity",home!=previous && previous.isDestroyed()
            && (night?(config.uiMode&Configuration.UI_MODE_NIGHT_MASK)==Configuration.UI_MODE_NIGHT_YES:config.orientation==Configuration.ORIENTATION_LANDSCAPE));
    }
    private void drawL()throws Exception {
        Rect area=new Rect();((View)field("ink")).getGlobalVisibleRect(area);
        float x=area.left+area.width()*.3f,y=area.top+20,len=Math.min(area.width()*.35f,area.height()*.6f);
        touch(MotionEvent.ACTION_DOWN,x,y);touch(MotionEvent.ACTION_MOVE,x,y+len);
        touch(MotionEvent.ACTION_MOVE,x+len,y+len);touch(MotionEvent.ACTION_UP,x+len,y+len);
        SystemClock.sleep(900);waitForIdleSync();
    }
    private JSONObject speech()throws Exception {
        JSONObject started=core(new JSONObject().put("action","press").put("permission",true).put("on_device",true));
        core("release");
        JSONObject result=core(new JSONObject().put("action","speech").put("session",started.getLong("session"))
            .put("alternatives",new JSONArray().put("open settigns")));
        show(result);return result;
    }
    private boolean stopped(Object capture)throws Exception {
        synchronized(capture){
            Field member=capture.getClass().getDeclaredField("recorder");member.setAccessible(true);
            android.media.AudioRecord recorder=(android.media.AudioRecord)member.get(capture);
            return recorder==null || recorder.getState()==android.media.AudioRecord.STATE_UNINITIALIZED
                || recorder.getRecordingState()==android.media.AudioRecord.RECORDSTATE_STOPPED;
        }
    }
    @Override public void onStart(){Bundle result=new Bundle();try{
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        if(phase.equals("cold")){
            check("Q02 cold process starts without accepted speech or ink",query().isEmpty() && letters().equals("[]")
                && ((TextView)field("message")).getText().toString().contains("Suggested apps"));
            check("Q02 cold process retains confirmed preferences",state().getBoolean("tutorial_seen"));
        }else{
            tap("Skip");
            if(phase.equals("ink")){
                drawL();String expectedQuery=query(),expectedLetters=letters(),expectedRows=rows();
                check("Q02 ink control has a letter and correction choices",expectedQuery.length()==1 && !expectedLetters.equals("[]") && ((JSONArray)field("rows")).length()>0);
                for(boolean night:new boolean[]{false,true}){
                    recreate(night);
                    check("Q02 "+(night?"night mode":"rotation")+" preserves ink alternatives and ordered results",expectedQuery.equals(query()) && expectedLetters.equals(letters()) && expectedRows.equals(rows())
                        && visibleFirstResult() && visibleCorrection());
                }
                String description=((LinearLayout)field("letters")).getChildAt(0).getContentDescription().toString();tap(description);
                check("Q02 retained ink correction remains selectable",query().equalsIgnoreCase(description.substring(description.length()-1)) && letters().equals("[]"));
            }else if(phase.equals("speech")){
                speech();String expected=rows(),message=((TextView)field("message")).getText().toString();
                check("Q02 accepted speech control has Settings first",((JSONArray)field("rows")).getJSONObject(0).getString("label").equals("Settings"));
                for(boolean night:new boolean[]{false,true}){
                    recreate(night);
                    check("Q02 "+(night?"night mode":"rotation")+" preserves accepted speech results",expected.equals(rows()) && query().isEmpty()
                        && message.equals(((TextView)field("message")).getText().toString()) && visibleFirstResult());
                }
                Bundle saved=new Bundle();main(()->callActivityOnSaveInstanceState(home,saved));
                String stored=new String(Files.readAllBytes(new java.io.File(getTargetContext().getFilesDir(),"state.json").toPath()),java.nio.charset.StandardCharsets.UTF_8);
                check("Q02 speech hypotheses are absent from saved state",!saved.toString().contains("settigns") && !stored.contains("settigns") && saved.getString("query","").isEmpty());
                String component=((JSONArray)field("rows")).getJSONObject(0).getJSONObject("id").getString("component");
                ComponentName selected=ComponentName.unflattenFromString(component);
                result.putString("selected_component",component);
                tap("Open Settings");String dump="";long deadline=SystemClock.uptimeMillis()+10000;
                java.util.regex.Pattern target=java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*u0 (?:"
                    +java.util.regex.Pattern.quote(selected.flattenToString())+"|"+java.util.regex.Pattern.quote(selected.flattenToShortString())+")[ }]");
                do{dump=shell("dumpsys activity activities");if(target.matcher(dump).find())break;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<deadline);
                result.putString("selected_activity",dump);
                check("Q02 retained speech launches the exact selected component",target.matcher(dump).find());
            }else if(phase.equals("cancel")){
                JSONObject started=core(new JSONObject().put("action","press").put("permission",true).put("on_device",true));show(started);
                Object capture=field("speech");
                check("Q02 recording control opens the emulator AudioRecord",capture!=null && !stopped(capture));
                recreate(false);
                check("Q02 rotation closes recording without retaining the adapter",stopped(capture) && field("speech")==null);
                JSONObject late=core(new JSONObject().put("action","speech").put("session",started.getLong("session"))
                    .put("alternatives",new JSONArray().put("Settings")));
                check("Q02 rotation rejects the canceled recording callback",!late.has("apps"));
                JSONObject next=core(new JSONObject().put("action","press").put("permission",true).put("on_device",true));
                check("Q02 another recording can start after rotation",next.optString("effect").equals("start"));show(core("cancel"));
            }else throw new IllegalArgumentException("Unknown phase");
        }
        result.putInt("pid",android.os.Process.myPid());
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));}
        result.putString("checks",checks.toString());finish(result.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
}
