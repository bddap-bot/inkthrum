package dev.inkthrum.tests;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import android.widget.*;
import org.json.*;

public class PermissionTests extends PreferenceTests {
    private boolean revoked;
    private String layout="";
    @Override public void onCreate(Bundle args){revoked="true".equals(args.getString("revoked"));super.onCreate(args);}
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(100);node("Draw on the list to find an app");}catch(Exception error){throw new RuntimeException(error);}}
    private boolean notice(String part)throws Exception{TextView text=(TextView)field("message");android.graphics.Rect bounds=new android.graphics.Rect();android.view.accessibility.AccessibilityNodeInfo node=find(getUiAutomation().getRootInActiveWindow(),text.getText().toString());return text.getText().toString().contains(part)&&text.isShown()&&text.getAlpha()>0&&text.getGlobalVisibleRect(bounds)&&bounds.height()>0&&node!=null&&node.isVisibleToUser();}
    private void awaitNotice(String part)throws Exception{long end=SystemClock.uptimeMillis()+5000;while(!notice(part)&&SystemClock.uptimeMillis()<end)SystemClock.sleep(100);if(!notice(part))throw new AssertionError("Missing permission notice "+part);}
    private void useful(String name)throws Exception{
        search("Clock");android.graphics.Rect previous=null;long stable=SystemClock.uptimeMillis(),deadline=stable+5000;boolean settled=false;
        do{android.view.accessibility.AccessibilityNodeInfo target=node("Open Clock");android.graphics.Rect row=new android.graphics.Rect();target.getBoundsInScreen(row);android.view.WindowInsets insets=home.getWindow().getDecorView().getRootWindowInsets();boolean keyboard=insets!=null&&insets.isVisible(android.view.WindowInsets.Type.ime());
            if(!keyboard&&row.equals(previous)){if(SystemClock.uptimeMillis()-stable>=300){settled=true;break;}}else{stable=SystemClock.uptimeMillis();previous=row;}
            SystemClock.sleep(50);
        }while(SystemClock.uptimeMillis()<deadline);
        if(!settled)throw new AssertionError("Clock target did not settle after closing keyboard");
        android.graphics.Rect row=new android.graphics.Rect(),viewport=new android.graphics.Rect();node("Open Clock").getBoundsInScreen(row);android.view.View list=(android.view.View)field("list");list.getGlobalVisibleRect(viewport);layout="row="+row+" list="+viewport+" listHeight="+list.getHeight()+" messageHeight="+((TextView)field("message")).getHeight();
        tap("Open Clock");long end=SystemClock.uptimeMillis()+10000;boolean launched=false;
        do{launched=java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*com\\.android\\.deskclock/\\.DeskClock").matcher(shell("dumpsys activity activities")).find();if(launched)break;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<end);
        check(name,launched);home();
    }
    private void microphone()throws Exception{longPress("Hold to talk. Speak an app name and release.");tap("Deny");awaitNotice("Microphone denied");}
    @Override public void onStart(){Bundle result=new Bundle();try{
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
        if(revoked){
            JSONObject state=state();
            check("Q05 revoked contacts give guidance and disable contact access",notice("Contacts denied")&&!state.getBoolean("contacts_enabled"));useful("Q05 apps launch after contacts revocation");
            check("Q05 revoked calendar gives guidance and hides the event header",notice("Calendar denied")&&!state.getBoolean("calendar_enabled")&&((Button)field("eventHeader")).getVisibility()==android.view.View.GONE);useful("Q05 apps launch after calendar revocation");
            check("Q05 revoked location gives guidance and disables place learning",notice("Location denied")&&!state.getBoolean("location_enabled"));useful("Q05 apps launch after location revocation");
            microphone();check("Q05 revoked microphone gives guidance without opening a recorder",notice("Microphone denied")&&field("speech")==null&&getTargetContext().checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_DENIED);useful("Q05 apps launch after microphone revocation");
        }else{
            tap("Skip");microphone();check("Q05 microphone denial is clear and opens no recorder",notice("Microphone denied")&&field("speech")==null);useful("Q05 apps launch after microphone denial");
            settings("Contact search");tap("Enable");tap("Deny");awaitNotice("Contacts denied");check("Q05 contacts denial is clear",notice("Contacts denied"));useful("Q05 apps launch after contacts denial");
            settings("Calendar events");tap("Enable");tap("Deny");awaitNotice("Calendar denied");check("Q05 calendar denial is clear",notice("Calendar denied"));useful("Q05 apps launch after calendar denial");
            settings("Location learning");tap("Enable");tap("Deny");awaitNotice("Location denied");check("Q05 location denial is clear",notice("Location denied"));useful("Q05 apps launch after location denial");
            for(String permission:new String[]{Manifest.permission.RECORD_AUDIO,Manifest.permission.READ_CONTACTS,Manifest.permission.READ_CALENDAR,Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION})shell("pm grant dev.inkthrum "+permission);
            check("Q05 all four permission families can be granted",getTargetContext().checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED&&getTargetContext().checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED&&getTargetContext().checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED&&getTargetContext().checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED&&getTargetContext().checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED);
            settings("Contact search");tap("Enable");settings("Calendar events");tap("Enable");settings("Location learning");tap("Enable");JSONObject state=state();
            check("Q05 optional provider choices are enabled before external revocation",state.getBoolean("contacts_enabled")&&state.getBoolean("calendar_enabled")&&state.getBoolean("location_enabled"));
        }
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("layout",layout);result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}}
}
