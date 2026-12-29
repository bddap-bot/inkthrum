package dev.inkthrum.tests;

import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import org.json.*;

public class StorageTests extends PreferenceTests {
    private String phase;
    @Override public void onCreate(Bundle args){phase=args.getString("phase");super.onCreate(args);}
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(100);node("Draw on the list to find an app");}catch(Exception error){throw new RuntimeException(error);}}
    @Override protected void tap(String label)throws Exception{
        android.graphics.Rect previous=null;long stable=SystemClock.uptimeMillis(),deadline=stable+5000;
        do{android.view.accessibility.AccessibilityNodeInfo target=node(label);android.graphics.Rect bounds=new android.graphics.Rect();target.getBoundsInScreen(bounds);
            if(target.isVisibleToUser()&&!bounds.isEmpty()&&bounds.equals(previous)){if(SystemClock.uptimeMillis()-stable>=300){touch(android.view.MotionEvent.ACTION_DOWN,bounds.centerX(),bounds.centerY());touch(android.view.MotionEvent.ACTION_UP,bounds.centerX(),bounds.centerY());waitForIdleSync();getUiAutomation().waitForIdle(150,5000);return;}}
            else{stable=SystemClock.uptimeMillis();previous=bounds;}SystemClock.sleep(50);
        }while(SystemClock.uptimeMillis()<deadline);throw new AssertionError("Target did not settle: "+label);
    }
    private void awaitNotice(String part)throws Exception{long end=SystemClock.uptimeMillis()+5000;do{TextView text=(TextView)field("message");android.graphics.Rect bounds=new android.graphics.Rect();android.view.accessibility.AccessibilityNodeInfo node=find(getUiAutomation().getRootInActiveWindow(),text.getText().toString());if(text.getText().toString().contains(part)&&text.isShown()&&text.getAlpha()>0&&text.getGlobalVisibleRect(bounds)&&node!=null&&node.isVisibleToUser())return;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<end);throw new AssertionError("Missing visible storage notice "+part);}
    private void settleClock()throws Exception{android.graphics.Rect previous=null;long stable=SystemClock.uptimeMillis(),deadline=stable+5000;
        do{android.graphics.Rect row=new android.graphics.Rect();node("Open Clock").getBoundsInScreen(row);android.view.WindowInsets insets=home.getWindow().getDecorView().getRootWindowInsets();boolean keyboard=insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());
            if(!keyboard&&row.equals(previous)){if(SystemClock.uptimeMillis()-stable>=300)return;}else{stable=SystemClock.uptimeMillis();previous=row;}SystemClock.sleep(50);
        }while(SystemClock.uptimeMillis()<deadline);throw new AssertionError("Clock target did not settle");}
    private void launchClock()throws Exception{search("Clock");settleClock();tap("Open Clock");long end=SystemClock.uptimeMillis()+10000;do{if(java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*com\\.android\\.deskclock/\\.DeskClock").matcher(shell("dumpsys activity activities")).find())return;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<end);throw new AssertionError("Clock did not launch");}
    private void restored()throws Exception{node("Favorite Clock");JSONObject saved=state();check("Q06 "+phase+" restores favorite and confirmed learning",saved.getJSONArray("favorites").length()==1&&fav(0).equals("Clock")&&saved.getLong("launches")==1&&saved.getBoolean("web_enabled")&&saved.getString("provider").equals(phase.equals("upgrade_restart")?"google":"bing"));search("Clock");node("Open Clock");check("Q06 "+phase+" keeps app search usable");}
    @Override public void onStart(){Bundle result=new Bundle();try{
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
        if(phase.equals("seed")){
            tap("Skip");search("Clock");settleClock();longPress("Open Clock");tap("Pin favorite");tap("Slot 1 · Empty");check("Q06 favorite is set through native UI",fav(0).equals("Clock"));
            launchClock();home();check("Q06 a confirmed launch is learned",state().getLong("launches")==1);
            settings("Web actions");tap("Enable");settings("Search provider");tap("Bing");check("Q06 preferences persist before interruption",state().getBoolean("web_enabled")&&state().getString("provider").equals("bing"));
        }else if(phase.equals("restore")||phase.equals("upgrade_restart")){restored();}
        else if(phase.equals("write_failure")){
            restored();settings("Search provider");tap("Google");awaitNotice("Could not save preferences");check("Q06 failed replacement reports unchanged choices",state().getString("provider").equals("bing")&&fav(0).equals("Clock")&&state().getLong("launches")==1);
        }else if(phase.equals("corrupt")||phase.equals("future")){
            tap("Skip");awaitNotice("Could not save preferences");check("Q06 "+phase+" state gives a visible preservation notice");launchClock();check("Q06 "+phase+" state still permits a real app launch");
        }else if(phase.equals("legacy")){
            restored();JSONObject state=state();check("Q06 missing newer fields load with safe defaults",!state.getBoolean("weather_enabled")&&state.getString("weather_unit").equals("celsius")&&!state.getBoolean("contacts_enabled")&&!state.getBoolean("calendar_enabled"));settings("Search provider");tap("Google");check("Q06 migrated state accepts a new confirmed preference",state().getString("provider").equals("google")&&fav(0).equals("Clock")&&state().getLong("launches")==1);
        }else throw new AssertionError("Unknown storage phase");
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}}
}
