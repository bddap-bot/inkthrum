package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.lang.reflect.*;

public class BreadthTests extends PreferenceTests {
    public void onCreate(Bundle args){super.onCreate(args);}
    private JSONObject core(JSONObject request)throws Exception {
        final String[] response={null};main(()->{Method m=home.getClass().getDeclaredMethod("call",String.class);m.setAccessible(true);response[0]=(String)m.invoke(null,request.toString());});return new JSONObject(response[0]);
    }
    private void invoke(String name,Class<?> type,Object arg)throws Exception {main(()->{Method m=home.getClass().getDeclaredMethod(name,type);m.setAccessible(true);m.invoke(home,arg);});}
    @Override protected void home(){
        try {main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));long deadline=SystemClock.uptimeMillis()+5000;
            boolean[] focused={false};
            do { main(()->focused[0]=home.hasWindowFocus()); if(focused[0])break; SystemClock.sleep(50); } while(SystemClock.uptimeMillis()<deadline);
            if(!focused[0])throw new AssertionError("Home did not regain focus");
            getUiAutomation().waitForIdle(200,5000);}
        catch(Exception e){throw new RuntimeException(e);}
    }
    private void tapHeader(String name)throws Exception{android.graphics.Rect r=new android.graphics.Rect();((View)field(name)).getGlobalVisibleRect(r);touch(MotionEvent.ACTION_DOWN,r.centerX(),r.centerY());touch(MotionEvent.ACTION_UP,r.centerX(),r.centerY());waitForIdleSync();SystemClock.sleep(700);}
    public void onStart(){Bundle result=new Bundle();try{
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        waitForIdleSync();if(find(getUiAutomation().getRootInActiveWindow(),"Skip")!=null)tap("Skip");
        home();check("H01 six home suggestions are rendered",((JSONArray)field("rows")).length()==6 && ((AbsListView)field("list")).getChildCount()==6);
        tap("Type an app name");node("Done");
        String installed=shell("pm install -r --user 0 /data/local/tmp/inkthrum-refresh.apk");
        long refreshed=SystemClock.uptimeMillis()+10000;
        while(!field("rows").toString().contains("dev.inkthrum.changefixture") && SystemClock.uptimeMillis()<refreshed)SystemClock.sleep(100);
        check("H01 real catalog install updates native suggestion rows while typing",installed.contains("Success") && field("rows").toString().contains("dev.inkthrum.changefixture"));
        final boolean[] editing={false};
        main(()->{EditText input=(EditText)field("query");editing[0]=input.getVisibility()==View.VISIBLE && input.hasFocus() && input.length()==0;});
        check("H01 catalog refresh retains empty editor and input focus",editing[0]);node("Done");tap("Done");home();
        long before=state().getLong("launches");
        search("Test Orbit");JSONObject target=((JSONArray)field("rows")).getJSONObject(0);
        tap("Open Test Orbit");node("Test Orbit launched");
        check("H05 selected activity launches in personal user",shell("dumpsys activity activities").matches("(?s).*(?:mResumedActivity:|topResumedActivity=)[^\\n]*u0 dev.inkthrum.tests/\\.FixtureActivity.*"));
        home();check("H05 only confirmed platform launch trains ranking",state().getLong("launches")==before+1);
        check("H01 successful launch changes next prediction",((JSONArray)field("rows")).getJSONObject(0).getString("label").equals("Test Orbit"));
        long trained=state().getLong("launches");
        JSONObject unavailable=new JSONObject(target.toString());unavailable.getJSONObject("id").put("component","dev.inkthrum.tests/dev.inkthrum.tests.MissingActivity");
        invoke("launch",JSONObject.class,unavailable);
        check("H05 missing activity fails visibly without training",state().getLong("launches")==trained && ((TextView)field("message")).getText().toString().contains("unavailable"));
        JSONObject missingProfile=new JSONObject(target.toString());missingProfile.getJSONObject("id").put("profile",999999);
        invoke("launch",JSONObject.class,missingProfile);
        check("H05 absent profile cannot launch or train another profile",state().getLong("launches")==trained);
        search("Test Twin");tap("Open Test Twin");node("Second activity launched");
        check("H05 distinct activity in same package preserves exact component",shell("dumpsys activity activities").matches("(?s).*(?:mResumedActivity:|topResumedActivity=)[^\\n]*u0 dev.inkthrum.tests/\\.SecondActivity.*"));home();
        search("Clock");JSONObject clock=((JSONArray)field("rows")).getJSONObject(0);home();
        String order=field("rows").toString();
        // Emulate a new ranking snapshot arriving between native down and cancel.
        main(()->{long t=SystemClock.uptimeMillis();MotionEvent e=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,100,400,0);home.dispatchTouchEvent(e);e.recycle();});
        for(int i=0;i<5;i++)core(new JSONObject().put("action","launched").put("id",clock.getJSONObject("id")).put("now",System.currentTimeMillis()/1000).put("hour",java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)));
        main(()->{Method m=home.getClass().getDeclaredMethod("refresh");m.setAccessible(true);m.invoke(home);});
        check("H01 ranking remains stable while pointer is held",field("rows").toString().equals(order));
        main(()->{long t=SystemClock.uptimeMillis();MotionEvent e=MotionEvent.obtain(t,t,MotionEvent.ACTION_CANCEL,100,400,0);home.dispatchTouchEvent(e);e.recycle();});
        check("H01 deferred refresh applies after pointer cancellation",((JSONArray)field("rows")).getJSONObject(0).getString("label").equals("Clock"));
        check("H01 refreshed Clock is the first native row",((TextView)((AbsListView)field("list")).getChildAt(0)).getText().toString().equals("Clock"));
        main(()->{
            View ink=(View)field("ink");long t=SystemClock.uptimeMillis();
            MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,80,80,0);
            MotionEvent move=MotionEvent.obtain(t,t+30,MotionEvent.ACTION_MOVE,80,180,0);
            MotionEvent up=MotionEvent.obtain(t,t+60,MotionEvent.ACTION_UP,180,180,0);
            ink.dispatchTouchEvent(down);ink.dispatchTouchEvent(move);ink.dispatchTouchEvent(up);down.recycle();move.recycle();up.recycle();
            Method api=home.getClass().getDeclaredMethod("call",String.class);api.setAccessible(true);
            api.invoke(null,"{\"action\":\"refresh_allowed\",\"writing\":true}");
            MotionEvent next=MotionEvent.obtain(t,t+80,MotionEvent.ACTION_DOWN,80,80,0);home.dispatchTouchEvent(next);next.recycle();
            Field commit=ink.getClass().getDeclaredField("commit");commit.setAccessible(true);((Runnable)commit.get(ink)).run();
        });
        check("H01 ink completion preserves a newer held pointer",!core(new JSONObject().put("action","refresh_allowed").put("writing",false)).getBoolean("allowed"));
        main(()->{long t=SystemClock.uptimeMillis();MotionEvent cancel=MotionEvent.obtain(t,t,MotionEvent.ACTION_CANCEL,80,80,0);home.dispatchTouchEvent(cancel);cancel.recycle();});
        home();
        main(()->{
            View ink=(View)field("ink");long t=SystemClock.uptimeMillis();
            MotionEvent down=MotionEvent.obtain(t,t,MotionEvent.ACTION_DOWN,80,80,0),move=MotionEvent.obtain(t,t+30,MotionEvent.ACTION_MOVE,80,180,0),up=MotionEvent.obtain(t,t+60,MotionEvent.ACTION_UP,180,180,0);
            ink.dispatchTouchEvent(down);ink.dispatchTouchEvent(move);ink.dispatchTouchEvent(up);down.recycle();move.recycle();up.recycle();
            Method api=home.getClass().getDeclaredMethod("call",String.class);api.setAccessible(true);api.invoke(null,"{\"action\":\"refresh_allowed\",\"writing\":true}");
            home.onBackPressed();
        });
        check("H01 hardware Back drains canceled ink refresh",!core(new JSONObject().put("action","settled")).getBoolean("refresh"));
        for(String[] pair:new String[][]{{"CAFE","Café"},{"STRASSE","Straße"},{"時計","時計"},{"地图","地图"},{"ditu","Ditu"}}){search(pair[0]);node("Open "+pair[1]);check("H20 native search renders "+pair[1]);}
        search("ditu");node("Open 地图");check("H20 pinyin also finds installed Han label",field("rows").toString().contains("地图"));
        android.content.pm.ResolveInfo clockHandler=getTargetContext().getPackageManager().resolveActivity(new Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS),android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        if(clockHandler==null)throw new AssertionError("No system clock handler");
        home();tapHeader("clock");check("H13 clock opens system clock",java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*"+java.util.regex.Pattern.quote(clockHandler.activityInfo.packageName)+"/").matcher(shell("dumpsys activity activities")).find());home();
        Intent dateIntent=new Intent(Intent.ACTION_VIEW).setDataAndType(android.net.Uri.withAppendedPath(android.provider.CalendarContract.CONTENT_URI,"time/"+System.currentTimeMillis()),"time/epoch");
        android.content.pm.ResolveInfo dateHandler=getTargetContext().getPackageManager().resolveActivity(dateIntent,android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
        if(dateHandler==null)throw new AssertionError("No system calendar handler");
        tapHeader("date");check("H13 date opens system calendar",java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*"+java.util.regex.Pattern.quote(dateHandler.activityInfo.packageName)+"/").matcher(shell("dumpsys activity activities")).find());home();
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable e){result.putString("failure",e.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));result.putString("checks",checks.toString());finish(Activity.RESULT_CANCELED,result);}}
}
