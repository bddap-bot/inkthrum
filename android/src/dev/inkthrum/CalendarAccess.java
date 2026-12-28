package dev.inkthrum;

import android.Manifest;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.*;
import android.net.Uri;
import android.os.*;
import android.provider.CalendarContract;
import android.text.format.DateUtils;
import android.view.View;
import android.widget.Button;
import org.json.*;

/** Calendar provider, clock notifications and native display formatting. */
final class CalendarAccess {
    private final HomeActivity home;
    private final Button header;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private boolean active, observing;
    private final ContentObserver changed=new ContentObserver(handler) {
        @Override public void onChange(boolean self) { sync(false); }
    };
    private final BroadcastReceiver timeChanged=new BroadcastReceiver() {
        @Override public void onReceive(Context c,Intent i){sync(false);}
    };
    private final Runnable minute=new Runnable(){public void run(){if(active){sync(false);handler.postDelayed(this,60000);}}};
    CalendarAccess(HomeActivity home,Button header) {this.home=home;this.header=header;}
    private boolean permitted(){return home.checkSelfPermission(Manifest.permission.READ_CALENDAR)==PackageManager.PERMISSION_GRANTED;}
    void settings(){
        new AlertDialog.Builder(home).setTitle("Calendar events")
            .setMessage("Optional: show the next event from visible calendars during the next 31 days. Event titles stay in memory and are not saved by Inkthrum. Tap the header to open Calendar.")
            .setPositiveButton("Enable",(d,w)->{if(permitted())enable();else home.requestPermissions(new String[]{Manifest.permission.READ_CALENDAR},5);})
            .setNegativeButton("Disable",(d,w)->{JSONObject result=home.event("preference","change",home.object("op","calendar","enabled",false));
                if(result.has("message")){home.notice(result.optString("message"));return;}
                sync(false);home.refresh();}).show();
    }
    private void enable(){
        JSONObject result=home.event("preference","change",home.object("op","calendar","enabled",true));
        sync(false);home.refresh();if(result.has("message"))home.notice(result.optString("message"));
    }
    void permissionResult(){if(permitted())enable();else{sync(true);home.refresh();}}
    void start(){
        if(active)return;active=true;
        IntentFilter filter=new IntentFilter();filter.addAction(Intent.ACTION_DATE_CHANGED);filter.addAction(Intent.ACTION_TIME_CHANGED);filter.addAction(Intent.ACTION_TIMEZONE_CHANGED);
        home.registerReceiver(timeChanged,filter);
        sync(false);handler.postDelayed(minute,60000);
    }
    void stop(){
        if(!active)return;active=false;
        if(observing)home.getContentResolver().unregisterContentObserver(changed);observing=false;home.unregisterReceiver(timeChanged);handler.removeCallbacks(minute);
    }
    private static long localDateBoundary(long utcDate) {
        return java.time.Instant.ofEpochMilli(utcDate).atZone(java.time.ZoneOffset.UTC)
            .toLocalDate().atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
    private static long utcDateForInstant(long instant) {
        return java.time.Instant.ofEpochMilli(instant).atZone(java.time.ZoneId.systemDefault())
            .toLocalDate().atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli();
    }
    void sync(boolean requested){
        boolean allowed=permitted();JSONArray entries=new JSONArray();String error="";long now=System.currentTimeMillis();
        if(allowed && home.event("settings").optBoolean("calendar_enabled")){
            if(active && !observing)try{home.getContentResolver().registerContentObserver(CalendarContract.CONTENT_URI,true,changed);observing=true;}catch(SecurityException denied){allowed=false;}
            Uri.Builder uri=CalendarContract.Instances.CONTENT_URI.buildUpon();
            // Instances encode all-day dates at UTC midnight. Include the adjacent
            // UTC dates, then let Rust select using converted local date bounds.
            // Exclude expired history before it can consume the snapshot limit.
            ContentUris.appendId(uri,Math.max(0,now-86400000L));ContentUris.appendId(uri,now+32L*86400000);
            try(Cursor c=home.getContentResolver().query(uri.build(),new String[]{CalendarContract.Instances.EVENT_ID,CalendarContract.Instances.TITLE,CalendarContract.Instances.BEGIN,CalendarContract.Instances.END,CalendarContract.Instances.ALL_DAY},
                CalendarContract.Instances.VISIBLE+"=1 AND "+CalendarContract.Instances.SELF_ATTENDEE_STATUS+"!=2 AND (("
                    +CalendarContract.Instances.ALL_DAY+"=0 AND "+CalendarContract.Instances.END+">? AND "+CalendarContract.Instances.BEGIN+"<=?) OR ("
                    +CalendarContract.Instances.ALL_DAY+"!=0 AND "+CalendarContract.Instances.END+">? AND "+CalendarContract.Instances.BEGIN+"<=?))",
                new String[]{Long.toString(now),Long.toString(now+31L*86400000),Long.toString(utcDateForInstant(now)),Long.toString(utcDateForInstant(now+31L*86400000))},null)){
                if(c==null)error="Calendar is unavailable. Try again or open Calendar.";
                else while(entries.length()<=512 && c.moveToNext()) {
                    JSONObject entry=home.object("id",c.getLong(0),"title",c.isNull(1)?"Untitled event":c.getString(1),"start",c.getLong(2),"end",c.getLong(3));
                    if(c.getInt(4)!=0) entry.put("all_day",home.object("start",localDateBoundary(c.getLong(2)),"end",localDateBoundary(c.getLong(3))));
                    entries.put(entry);
                }
            }catch(SecurityException denied){allowed=false;}
             catch(JSONException | RuntimeException unavailable){error="Calendar is unavailable. Try again or open Calendar.";}
        }
        JSONObject view=home.event("calendar","permission",allowed,"requested",requested,"entries",entries,"error",error,"now",now);
        if(!view.has("enabled"))
            view=home.event("calendar","permission",allowed,"requested",requested,"entries",new JSONArray(),
                "error","Calendar could not be refreshed safely. Open Calendar.","now",now);
        header.setVisibility(view.optBoolean("enabled")?View.VISIBLE:View.GONE);
        JSONObject event=view.optJSONObject("event");
        if(event==null){
            header.setContentDescription("Calendar events");
            header.setText(view.optString("message","No upcoming events"));
            header.setOnClickListener(v->settings());
        }else{
            long id=event.optLong("id"),start=event.optLong("start");
            boolean allDay=event.optJSONObject("all_day")!=null;
            int flags=DateUtils.FORMAT_SHOW_DATE|DateUtils.FORMAT_ABBREV_ALL|(allDay?DateUtils.FORMAT_UTC:DateUtils.FORMAT_SHOW_TIME);
            header.setText(event.optString("title")+" · "+DateUtils.formatDateTime(home,start,flags)+(allDay?" · All day":""));
            header.setContentDescription("Open calendar event "+event.optString("title"));
            header.setOnClickListener(v->{
                sync(false);
                JSONObject action=home.event("calendar_action","id",id,"start",start,"now",System.currentTimeMillis());
                if(!action.has("event")){home.notice(action.optString("message"));return;}
                JSONObject item=action.optJSONObject("event");
                home.openSystem(new Intent(Intent.ACTION_VIEW,ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI,item.optLong("id")))
                    .putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,item.optLong("start")).putExtra(CalendarContract.EXTRA_EVENT_END_TIME,item.optLong("end")));
            });
        }
    }
}
