package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.CalendarContract;
import android.widget.*;
import org.json.*;

public class CalendarTests extends PreferenceTests {
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(300);}catch(Exception e){throw new RuntimeException(e);}}
    private long calendar;
    private long originalTime,started;
    private void createCalendar(long day)throws Exception{
        getUiAutomation().adoptShellPermissionIdentity("android.permission.WRITE_CALENDAR","android.permission.READ_CALENDAR");
        try {
            ContentValues c=new ContentValues();
            c.put("account_name","Synthetic");c.put("account_type",CalendarContract.ACCOUNT_TYPE_LOCAL);
            c.put("name","Synthetic");c.put("calendar_displayName","Synthetic");c.put("calendar_color",0xff276447);
            c.put("calendar_access_level",CalendarContract.Calendars.CAL_ACCESS_OWNER);c.put("ownerAccount","Synthetic");
            c.put("visible",1);c.put("sync_events",1);
            Uri uri=CalendarContract.Calendars.CONTENT_URI.buildUpon().appendQueryParameter("caller_is_syncadapter","true").appendQueryParameter("account_name","Synthetic").appendQueryParameter("account_type",CalendarContract.ACCOUNT_TYPE_LOCAL).build();
            getTargetContext().getContentResolver().delete(uri,"account_name=?",new String[]{"Synthetic"});
            calendar=ContentUris.parseId(getTargetContext().getContentResolver().insert(uri,c));
            event("Night Plan",day+86400000+60000);event("Next Plan",day+2*86400000+60000);
        } finally {getUiAutomation().dropShellPermissionIdentity();}
    }
    private void event(String name,long time){
        ContentValues e=new ContentValues();e.put("calendar_id",calendar);e.put("title",name);e.put("dtstart",time);e.put("dtend",time+60000);e.put("eventTimezone","UTC");
        getTargetContext().getContentResolver().insert(CalendarContract.Events.CONTENT_URI,e);
    }
    public void onStart(){
        Bundle result=new Bundle();originalTime=System.currentTimeMillis();started=SystemClock.elapsedRealtime();
        try {
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();tap("Skip");
            java.util.Calendar local=java.util.Calendar.getInstance();local.set(java.util.Calendar.HOUR_OF_DAY,0);local.set(java.util.Calendar.MINUTE,0);local.set(java.util.Calendar.SECOND,0);local.set(java.util.Calendar.MILLISECOND,0);long day=local.getTimeInMillis();createCalendar(day);
            shell("cmd alarm set-time "+(day+86400000-120000));
            settings("Calendar events");tap("Enable");tap("Deny");
            node("Suggested apps · Calendar denied. App search and the calendar shortcut still work. Enable access in Android app settings and opt in again to show events.");
            check("H14 denial is explained and preserves app suggestions",((JSONArray)field("rows")).length()==6);
            shell("pm grant dev.inkthrum android.permission.READ_CALENDAR");
            settings("Calendar events");tap("Enable");
            node("Open calendar event Night Plan");
            check("H14 authorized next provider event displays in the header",state().getBoolean("calendar_enabled"));
            android.content.pm.ResolveInfo destination=getTargetContext().getPackageManager().resolveActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("content://com.android.calendar/events/1")),android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            check("H14 external event handler is available",destination!=null);
            String expectedPackage=destination.activityInfo.packageName;
            tap("Open calendar event Night Plan");
            if(expectedPackage.equals("android")) {
                node("Just once");
                if(find(getUiAutomation().getRootInActiveWindow(),"Open with Etar")==null) {
                    try {tap("Etar");}
                    catch(AssertionError changed) {
                        // Android can replace the generic chooser with its
                        // remembered selection while the target is settling.
                        if(find(getUiAutomation().getRootInActiveWindow(),"Open with Etar")==null)throw changed;
                    }
                }
                tap("Just once");
                expectedPackage="ws.xsoh.etar";
            }
            node("Night Plan");
            check("H14 header opens system calendar event",java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\n]*"+java.util.regex.Pattern.quote(expectedPackage)+"/").matcher(shell("dumpsys activity activities")).find());
            home();shell("cmd alarm set-time "+(day+86400000+180000));
            node("Open calendar event Next Plan");check("H14 header updates after date/time change and event expiry");
            getUiAutomation().adoptShellPermissionIdentity("android.permission.WRITE_CALENDAR","android.permission.READ_CALENDAR");
            try{getTargetContext().getContentResolver().delete(CalendarContract.Events.CONTENT_URI,"calendar_id=?",new String[]{Long.toString(calendar)});}finally{getUiAutomation().dropShellPermissionIdentity();}
            node("No upcoming events");check("H14 provider deletion removes stale event and shows empty state");
            settings("Calendar events");tap("Disable");check("H14 calendar header can be disabled",((Button)field("eventHeader")).getVisibility()==android.view.View.GONE && !state().getBoolean("calendar_enabled"));
            String saved=new String(java.nio.file.Files.readAllBytes(new java.io.File(getTargetContext().getFilesDir(),"state.json").toPath()),java.nio.charset.StandardCharsets.UTF_8);
            check("H14 event titles never enter saved preferences",!saved.contains("Night Plan")&&!saved.contains("Next Plan"));
            shell("cmd alarm set-time "+(originalTime+SystemClock.elapsedRealtime()-started));
            result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
        }catch(Throwable error){
            try{shell("cmd alarm set-time "+(originalTime+SystemClock.elapsedRealtime()-started));}catch(Exception ignored){}
            result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);
        }
    }
}
