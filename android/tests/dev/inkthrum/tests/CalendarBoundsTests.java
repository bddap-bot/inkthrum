package dev.inkthrum.tests;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.CalendarContract;
import android.widget.Button;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.json.*;

/** Real provider transport rejection while the previous event click is already queued. */
public class CalendarBoundsTests extends PreferenceTests {
    private static final String ACCOUNT="Boundary calendar";
    private boolean cleanupOnly;
    private long calendar,begin;
    @Override public void onCreate(Bundle args){cleanupOnly="true".equals(args.getString("cleanup"));super.onCreate(args);}
    private void permissions(){getUiAutomation().adoptShellPermissionIdentity("android.permission.WRITE_CALENDAR","android.permission.READ_CALENDAR");}
    private Uri calendars(){return CalendarContract.Calendars.CONTENT_URI.buildUpon().appendQueryParameter("caller_is_syncadapter","true").appendQueryParameter("account_name",ACCOUNT).appendQueryParameter("account_type",CalendarContract.ACCOUNT_TYPE_LOCAL).build();}
    private void cleanup()throws Exception{
        permissions();try{
            getTargetContext().getContentResolver().delete(calendars(),"account_name=? AND account_type=?",new String[]{ACCOUNT,CalendarContract.ACCOUNT_TYPE_LOCAL});
            try(Cursor c=getTargetContext().getContentResolver().query(calendars(),new String[]{"_id"},"account_name=? AND account_type=?",new String[]{ACCOUNT,CalendarContract.ACCOUNT_TYPE_LOCAL},null)){
                if(c==null || c.getCount()!=0)throw new AssertionError("Calendar fixture cleanup failed");
            }
        }finally{getUiAutomation().dropShellPermissionIdentity();}
    }
    private ContentValues event(String title,long start){
        ContentValues values=new ContentValues();values.put("calendar_id",calendar);values.put("title",title);values.put("dtstart",start);values.put("dtend",start+3600000);values.put("eventTimezone","UTC");return values;
    }
    private long insert(String title,long start){Uri inserted=getTargetContext().getContentResolver().insert(CalendarContract.Events.CONTENT_URI,event(title,start));if(inserted==null)throw new IllegalStateException("Calendar provider rejected fixture insert");return ContentUris.parseId(inserted);}
    private void setup()throws Exception{
        permissions();try{
            ContentValues values=new ContentValues();values.put("account_name",ACCOUNT);values.put("account_type",CalendarContract.ACCOUNT_TYPE_LOCAL);values.put("name",ACCOUNT);values.put("calendar_displayName",ACCOUNT);values.put("calendar_color",0xff276447);values.put("calendar_access_level",CalendarContract.Calendars.CAL_ACCESS_OWNER);values.put("ownerAccount",ACCOUNT);values.put("visible",1);values.put("sync_events",1);
            calendar=ContentUris.parseId(getTargetContext().getContentResolver().insert(calendars(),values));
            begin=System.currentTimeMillis()+60000;insert("Boundary event",begin);
        }finally{getUiAutomation().dropShellPermissionIdentity();}
    }
    private JSONObject call(JSONObject request)throws Exception{
        final String[] out={null};main(()->{java.lang.reflect.Method m=home.getClass().getDeclaredMethod("call",String.class);m.setAccessible(true);out[0]=(String)m.invoke(null,request.toString());});return new JSONObject(out[0]);
    }
    private JSONArray snapshot()throws Exception{
        long now=System.currentTimeMillis();Uri.Builder uri=CalendarContract.Instances.CONTENT_URI.buildUpon();ContentUris.appendId(uri,now);ContentUris.appendId(uri,now+31L*86400000);
        JSONArray entries=new JSONArray();
        try(Cursor c=getTargetContext().getContentResolver().query(uri.build(),new String[]{"event_id","title","begin","end"},"visible=1 AND selfAttendeeStatus!=2 AND end>?",new String[]{Long.toString(now)},null)){
            if(c==null)throw new AssertionError("Calendar provider unavailable");while(c.moveToNext())entries.put(new JSONObject().put("id",c.getLong(0)).put("title",c.getString(1)).put("start",c.getLong(2)).put("end",c.getLong(3)));
        }return entries;
    }
    @Override public void onStart(){Bundle result=new Bundle();try{
        if(!cleanupOnly){
            cleanup();setup();home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));tap("Skip");
            shell("pm grant dev.inkthrum android.permission.READ_CALENDAR");settings("Calendar events");tap("Enable");node("Open calendar event Boundary event");
            JSONArray old=snapshot();long id=0;for(int i=0;i<old.length();i++)if(old.getJSONObject(i).getString("title").equals("Boundary event"))id=old.getJSONObject(i).getLong("id");
            if(id<=0)throw new AssertionError("Missing original provider identity");final long selected=id;
            check("H14 boundary control caches a real provider event",call(new JSONObject().put("action","calendar_action").put("id",selected).put("start",begin).put("now",System.currentTimeMillis())).has("event"));
            final Intent[] opened={null};Instrumentation.ActivityMonitor monitor=new Instrumentation.ActivityMonitor(){@Override public ActivityResult onStartActivity(Intent intent){opened[0]=new Intent(intent);return new ActivityResult(Activity.RESULT_OK,null);}};
            permissions();addMonitor(monitor);try{
                main(()->{
                    // Keep provider notifications behind this already queued native click.
                    // The header is still visible; no hidden View is clicked.
                    getTargetContext().getContentResolver().delete(CalendarContract.Events.CONTENT_URI,"calendar_id=?",new String[]{Long.toString(calendar)});
                    String title=new String(new char[34000]).replace('\0','x');
                    for(int row=0;row<32;row++)insert("Overflow "+row+" "+title,begin+3600000);
                    JSONArray entries=snapshot();JSONObject request=new JSONObject().put("action","calendar").put("permission",true).put("requested",false).put("entries",entries).put("error","").put("now",System.currentTimeMillis());
                    int bytes=request.toString().getBytes(StandardCharsets.UTF_8).length;result.putInt("provider_request_bytes",bytes);result.putInt("provider_rows",entries.length());
                    check("H14 provider control exceeds the JNI request bound",bytes>1024*1024 && entries.length()<=512);
                    check("H14 deleted event is absent from the provider",!entries.toString().contains("Boundary event"));
                    Button header=(Button)field("eventHeader");check("H14 stale header click begins on the visible previous event",header.isShown() && "Open calendar event Boundary event".contentEquals(header.getContentDescription()));
                    if(!header.performClick())throw new AssertionError("Header did not accept click");
                });
            }finally{removeMonitor(monitor);getUiAutomation().dropShellPermissionIdentity();}
            result.putString("stale_intent",opened[0]==null?"none":opened[0].toUri(0));
            JSONObject action=call(new JSONObject().put("action","calendar_action").put("id",selected).put("start",begin).put("now",System.currentTimeMillis()));result.putString("action_after_rejection",action.toString());
            check("H14 rejected refresh invalidates the cached event action",!action.has("event"));
            check("H14 rejected refresh blocks the previous calendar intent",opened[0]==null);
            check("H14 rejected refresh preserves explicit calendar consent",state().getBoolean("calendar_enabled"));
            Button header=(Button)field("eventHeader");
            check("H14 rejected refresh gives visible recovery guidance",header.isShown() && header.getText().toString().contains("Calendar could not be refreshed safely. Open Calendar."));
            permissions();try{getTargetContext().getContentResolver().delete(CalendarContract.Events.CONTENT_URI,"calendar_id=?",new String[]{Long.toString(calendar)});insert("Recovered event",begin);}finally{getUiAutomation().dropShellPermissionIdentity();}
            node("Open calendar event Recovered event");check("H14 valid provider refresh restores a current event",((Button)field("eventHeader")).isShown());
            String saved=new String(Files.readAllBytes(new java.io.File(getTargetContext().getFilesDir(),"state.json").toPath()),StandardCharsets.UTF_8);
            check("H14 boundary event content is never persisted",!saved.contains("Boundary event") && !saved.contains("Recovered event") && !saved.contains("Overflow"));
            search("Clock");node("Open Clock");check("H14 app search remains usable after calendar rejection");
        }
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));}
    finally{try{cleanup();result.putBoolean("fixture_cleanup_verified",true);}catch(Throwable error){result.putString("cleanup_failure",error.toString());}}
        result.putString("checks",checks.toString());finish(result.containsKey("failure")||result.containsKey("cleanup_failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
}
