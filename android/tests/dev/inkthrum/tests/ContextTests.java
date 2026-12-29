package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.location.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.lang.reflect.*;

public class ContextTests extends PreferenceTests {
    private boolean restore;
    @Override public void onCreate(Bundle args) { restore="true".equals(args.getString("restore")); super.onCreate(args); }
    private String saved() throws Exception {return new String(java.nio.file.Files.readAllBytes(new java.io.File(getTargetContext().getFilesDir(),"state.json").toPath()), java.nio.charset.StandardCharsets.UTF_8);}

    private void awaitForeground(String packageName)throws Exception {
        long deadline=SystemClock.uptimeMillis()+10000;
        do {
            android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            boolean[] ready={false};
            main(()->ready[0]=!packageName.equals("dev.inkthrum") || home.hasWindowFocus());
            if(ready[0] && root!=null && packageName.contentEquals(root.getPackageName())) {
                getUiAutomation().waitForIdle(200,5000);return;
            }
            SystemClock.sleep(50);
        } while(SystemClock.uptimeMillis()<deadline);
        throw new AssertionError("Foreground transition did not complete: "+packageName);
    }
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));awaitForeground("dev.inkthrum");}catch(Exception e){throw new RuntimeException(e);}}
    private String first()throws Exception {return ((TextView)((AbsListView)field("list")).getChildAt(0)).getText().toString();}
    private void location(double latitude)throws Exception {
        LocationManager manager=getTargetContext().getSystemService(LocationManager.class);
        Location fix=new Location(LocationManager.GPS_PROVIDER);fix.setLatitude(latitude);fix.setLongitude(20);fix.setAccuracy(10);fix.setTime(System.currentTimeMillis());fix.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());
        manager.setTestProviderLocation(LocationManager.GPS_PROVIDER,fix);
        // Re-enter Home to read the newest system fix without waiting for the 60-second listener interval.
        main(()->getTargetContext().startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
        awaitForeground("com.android.settings");home();waitForIdleSync();
    }
    public void onStart(){Bundle result=new Bundle();LocationManager manager=null;long originalTime=System.currentTimeMillis(), started=SystemClock.elapsedRealtime();try{
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
        if(restore) {
            node("Draw on the list to find an app");
            JSONObject preferences=new JSONObject(saved()).getJSONObject("preferences");
            check("H02 revocation restart disables location learning",!preferences.getBoolean("location_enabled"));
            JSONObject usage=preferences.getJSONObject("usage");java.util.Iterator<String> keys=usage.keys();while(keys.hasNext()){String key=keys.next();check("H02 revocation clears saved areas for "+key,usage.getJSONObject(key).getJSONObject("areas").length()==0);}
            check("H02 revocation retains useful native suggestions",((AbsListView)field("list")).getChildCount()==6);
            result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);return;
        }
        tap("Skip");
        settings("Location learning");tap("Enable");tap("Deny");
        node("Suggested apps · Location denied. Time-based suggestions, typing and handwriting still work. Enable location in Android app settings to try again.");
        check("H02 denied location explains time-based fallback",((TextView)field("message")).getText().toString().contains("Location denied"));
        home();check("H02 location denial leaves six native app suggestions",((AbsListView)field("list")).getChildCount()==6);
        shell("pm grant dev.inkthrum android.permission.ACCESS_FINE_LOCATION");shell("pm grant dev.inkthrum android.permission.ACCESS_COARSE_LOCATION");
        shell("appops set dev.inkthrum android:mock_location allow");
        manager=getTargetContext().getSystemService(LocationManager.class);manager.addTestProvider(LocationManager.GPS_PROVIDER,false,false,false,false,true,true,true,1,1);manager.setTestProviderEnabled(LocationManager.GPS_PROVIDER,true);
        settings("Reset learning");tap("Reset");settings("Location learning");tap("Enable");
        check("H02 location learning requires explicit opt-in",state().getBoolean("location_enabled"));
        location(10);search("Test Orbit");tap("Open Test Orbit");node("Test Orbit launched");home();
        location(20);search("Test Twin");tap("Open Test Twin");node("Second activity launched");home();
        location(10);check("H02 system location on return Home ranks area A launch first",first().equals("Test Orbit"));
        location(20);check("H02 system location on return Home ranks area B launch first",first().equals("Test Twin"));
        settings("Location learning");tap("Disable");check("H02 disable forgets opt-in",!state().getBoolean("location_enabled"));
        String saved=saved();check("H02 disable clears persisted learned areas",!saved.contains("200:400")&&!saved.contains("400:400"));
        settings("Reset learning");tap("Reset");
        long day=(System.currentTimeMillis()/86400000)*86400000;
        shell("cmd alarm set-time "+(day+8*3600000));
        search("Test Orbit");tap("Open Test Orbit");node("Test Orbit launched");home();
        shell("cmd alarm set-time "+(day+20*3600000));
        search("Test Twin");tap("Open Test Twin");node("Second activity launched");home();
        shell("cmd alarm set-time "+(day+8*3600000));home();check("H02 morning system time renders morning launch",first().equals("Test Orbit"));
        shell("cmd alarm set-time "+(day+20*3600000));home();check("H02 evening system time renders evening launch",first().equals("Test Twin"));
        shell("cmd alarm set-time "+(originalTime+SystemClock.elapsedRealtime()-started));
        settings("Location learning");tap("Enable");location(10);search("Test Orbit");tap("Open Test Orbit");node("Test Orbit launched");home();
        check("H02 confirmed launch persists coarse area only",saved().contains("200:400"));
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);
    }finally{try{shell("cmd alarm set-time "+(originalTime+SystemClock.elapsedRealtime()-started));}catch(Exception ignored){}if(manager!=null)try{manager.removeTestProvider(LocationManager.GPS_PROVIDER);}catch(Exception ignored){}}}
}
