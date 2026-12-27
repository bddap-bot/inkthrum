package dev.inkthrum.tests;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.CalendarContract;
import android.widget.Button;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.TimeZone;
import org.json.JSONObject;

/** Real provider dates, local boundaries and original event-intent timestamps. */
public class CalendarDateTests extends PreferenceTests {
    @Override protected void home() {
        try { main(() -> getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))); SystemClock.sleep(300); }
        catch(Exception error) { throw new RuntimeException(error); }
    }
    private String historyOnly;
    @Override public void onCreate(Bundle args) { historyOnly=args.getString("history",""); super.onCreate(args); }
    private long calendar, originalTime, started;
    private String originalZone;
    private void clock(String zone, long time) throws Exception {
        shell("cmd alarm set-timezone " + zone);
        TimeZone.setDefault(TimeZone.getTimeZone(zone));
        shell("cmd alarm set-time " + time);
        SystemClock.sleep(250);
        // Observe the normal date/time broadcasts; do not invoke the adapter directly.
    }
    private void provider(Task work) throws Exception {
        getUiAutomation().adoptShellPermissionIdentity("android.permission.WRITE_CALENDAR", "android.permission.READ_CALENDAR");
        try { work.run(); } finally { getUiAutomation().dropShellPermissionIdentity(); }
    }
    private long insert(String title, long begin, long end, boolean allDay) {
        ContentValues values = new ContentValues();
        values.put("calendar_id", calendar); values.put("title", title);
        values.put("dtstart", begin); values.put("dtend", end);
        values.put("allDay", allDay ? 1 : 0); values.put("eventTimezone", "UTC");
        return ContentUris.parseId(getTargetContext().getContentResolver().insert(CalendarContract.Events.CONTENT_URI, values));
    }
    private void selected(String title) throws Exception {
        node("Open calendar event " + title);
        check("H14 selected provider event " + title,
            ((Button)field("eventHeader")).getText().toString().startsWith(title + " · "));
    }
    private void scenario(String zone, LocalDate date, int hours) throws Exception {
        ZoneId local = ZoneId.of(zone);
        long start = date.atStartOfDay(local).toInstant().toEpochMilli();
        long end = date.plusDays(1).atStartOfDay(local).toInstant().toEpochMilli();
        long rawStart = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        long rawEnd = date.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        check("H14 fixture local day has " + hours + " hours in " + zone, end-start == hours*3600000L);
        final long[] id = {0};
        provider(() -> {
            getTargetContext().getContentResolver().delete(CalendarContract.Events.CONTENT_URI, "calendar_id=?", new String[]{Long.toString(calendar)});
            id[0] = insert("All-day Plan", rawStart, rawEnd, true);
            insert("Timed Later", date.atTime(12,0).atZone(local).toInstant().toEpochMilli(), date.atTime(13,0).atZone(local).toInstant().toEpochMilli(), false);
            insert("Next Day", end+3600000, end+7200000, false);
        });
        clock(zone, start+300000);
        selected("All-day Plan");
        String text = ((Button)field("eventHeader")).getText().toString();
        String expected = android.text.format.DateUtils.formatDateTime(getTargetContext(),rawStart,
            android.text.format.DateUtils.FORMAT_SHOW_DATE|android.text.format.DateUtils.FORMAT_ABBREV_ALL|android.text.format.DateUtils.FORMAT_UTC);
        check("H14 all-day date and date-only label in " + zone,
            text.equals("All-day Plan · " + expected + " · All day"));
        final Intent[] opened = {null};
        Instrumentation.ActivityMonitor monitor = new Instrumentation.ActivityMonitor() {
            @Override public ActivityResult onStartActivity(Intent intent) {
                opened[0] = new Intent(intent); return new ActivityResult(Activity.RESULT_OK, null);
            }
        };
        addMonitor(monitor);
        try { main(() -> ((Button)field("eventHeader")).performClick()); }
        finally { removeMonitor(monitor); }
        check("H14 calendar intent retains provider UTC timestamps in " + zone,
            opened[0] != null && Intent.ACTION_VIEW.equals(opened[0].getAction())
            && ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI,id[0]).equals(opened[0].getData())
            && opened[0].getLongExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME,-1)==rawStart
            && opened[0].getLongExtra(CalendarContract.EXTRA_EVENT_END_TIME,-1)==rawEnd);
        clock(zone, end-300000); selected("All-day Plan");
        check("H14 all-day event remains visible until local midnight in " + zone);
        clock(zone, end+300000); selected("Next Day");
        check("H14 all-day event expires at local midnight in " + zone);
    }
    private void horizon() throws Exception {
        LocalDate date=LocalDate.of(2027,3,14); ZoneId zone=ZoneId.of("Pacific/Kiritimati");
        long now=date.atStartOfDay(zone).toInstant().toEpochMilli()+300000;
        LocalDate future=date.plusDays(31);
        provider(() -> {
            getTargetContext().getContentResolver().delete(CalendarContract.Events.CONTENT_URI,"calendar_id=?",new String[]{Long.toString(calendar)});
            insert("Horizon Day",future.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),future.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),true);
        });
        clock(zone.getId(),now); selected("Horizon Day");
        check("H14 provider query includes a UTC+14 all-day date at the local31-day horizon");
    }
    private void history(boolean allDay) throws Exception {
        LocalDate date=LocalDate.of(2027,3,14); ZoneId zone=ZoneId.of("Pacific/Kiritimati");
        long now=date.atStartOfDay(zone).toInstant().toEpochMilli()+300000;
        long today=date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli();
        provider(() -> {
            getTargetContext().getContentResolver().delete(CalendarContract.Events.CONTENT_URI,"calendar_id=?",new String[]{Long.toString(calendar)});
            java.util.ArrayList<android.content.ContentProviderOperation> batch=new java.util.ArrayList<>();
            for(int n=0;n<513;n++) {
                ContentValues values=new ContentValues(); values.put("calendar_id",calendar); values.put("title","Expired history");
                values.put("dtstart",allDay?today-86400000:now-3600000+n*1000);
                values.put("dtend",allDay?today:now-3540000+n*1000);
                values.put("allDay",allDay?1:0); values.put("eventTimezone","UTC");
                batch.add(android.content.ContentProviderOperation.newInsert(CalendarContract.Events.CONTENT_URI).withValues(values).build());
            }
            getTargetContext().getContentResolver().applyBatch(CalendarContract.AUTHORITY,batch);
            insert("Upcoming after history",now+3600000,now+7200000,false);
        });
        clock(zone.getId(),now); selected("Upcoming after history");
        check("H14 expired "+(allDay?"all-day":"timed")+" provider rows do not consume the upcoming-event limit");
    }
    @Override public void onStart() {
        Bundle result = new Bundle(); originalTime=System.currentTimeMillis(); started=SystemClock.elapsedRealtime();
        try {
            originalZone=shell("getprop persist.sys.timezone").trim();
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if(find(getUiAutomation().getRootInActiveWindow(),"Skip")!=null)tap("Skip");
            check("H14 date fixture uses English display",getTargetContext().getResources().getConfiguration().getLocales().get(0).getLanguage().equals("en"));
            provider(() -> {
                ContentValues values = new ContentValues();
                values.put("account_name","Date checks"); values.put("account_type",CalendarContract.ACCOUNT_TYPE_LOCAL);
                values.put("name","Date checks"); values.put("calendar_displayName","Date checks");
                values.put("calendar_color",0xff276447); values.put("calendar_access_level",CalendarContract.Calendars.CAL_ACCESS_OWNER);
                values.put("ownerAccount","Date checks"); values.put("visible",1); values.put("sync_events",1);
                Uri uri=CalendarContract.Calendars.CONTENT_URI.buildUpon().appendQueryParameter("caller_is_syncadapter","true").appendQueryParameter("account_name","Date checks").appendQueryParameter("account_type",CalendarContract.ACCOUNT_TYPE_LOCAL).build();
                calendar=ContentUris.parseId(getTargetContext().getContentResolver().insert(uri,values));
            });
            shell("pm grant dev.inkthrum android.permission.READ_CALENDAR");
            settings("Calendar events"); tap("Enable");
            if(historyOnly.isEmpty()) {
                scenario("Pacific/Kiritimati", LocalDate.of(2027,3,14),24);
                scenario("Pacific/Honolulu", LocalDate.of(2027,3,14),24);
                scenario("America/Los_Angeles", LocalDate.of(2027,3,14),23);
                scenario("America/New_York", LocalDate.of(2027,11,7),25);
                horizon(); history(false); history(true);
            } else history(historyOnly.equals("all-day"));
            String saved=new String(java.nio.file.Files.readAllBytes(new java.io.File(getTargetContext().getFilesDir(),"state.json").toPath()),java.nio.charset.StandardCharsets.UTF_8);
            check("H14 all-day titles remain ephemeral",!saved.contains("All-day Plan")&&!saved.contains("Timed Later"));
        } catch(Throwable error) {result.putString("failure",error.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));}
        finally {
            try { if(calendar!=0) provider(() -> getTargetContext().getContentResolver().delete(ContentUris.withAppendedId(CalendarContract.Calendars.CONTENT_URI,calendar),null,null)); }
            catch(Throwable error) {result.putString("provider_cleanup_failure",error.toString());}
            try {if(originalZone!=null){shell("cmd alarm set-timezone " + originalZone);TimeZone.setDefault(TimeZone.getTimeZone(originalZone));}}
            catch(Throwable error) {result.putString("timezone_cleanup_failure",error.toString());}
            try {shell("cmd alarm set-time " + (originalTime+SystemClock.elapsedRealtime()-started));}
            catch(Throwable error) {result.putString("clock_cleanup_failure",error.toString());}
        }
        result.putString("checks",checks.toString());
        finish(result.containsKey("failure")||result.containsKey("provider_cleanup_failure")||result.containsKey("timezone_cleanup_failure")||result.containsKey("clock_cleanup_failure") ? Activity.RESULT_CANCELED : Activity.RESULT_OK,result);
    }
}
