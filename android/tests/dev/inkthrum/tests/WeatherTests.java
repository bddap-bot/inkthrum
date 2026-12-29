package dev.inkthrum.tests;

import android.app.*;
import android.content.*;
import android.location.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.lang.reflect.*;

public class WeatherTests extends PreferenceTests {
    private boolean restore;
    @Override public void onCreate(Bundle args){restore="true".equals(args.getString("restore"));super.onCreate(args);}
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(200);node("Draw on the list to find an app");}catch(Exception e){throw new RuntimeException(e);}}
    private String header()throws Exception{return ((Button)field("weatherHeader")).getText().toString();}
    private Object request()throws Exception {Object access=field("weatherAccess");Field f=access.getClass().getDeclaredField("request");f.setAccessible(true);return f.get(access);}
    private void sync()throws Exception{main(()->{Object access=field("weatherAccess");Method m=access.getClass().getDeclaredMethod("sync");m.setAccessible(true);m.invoke(access);});}
    private void await(String part)throws Exception{long end=SystemClock.uptimeMillis()+25000;do{if(header().contains(part))return;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<end);throw new AssertionError("Weather missing "+part+": "+header());}
    private boolean platformOnline() {
        android.net.ConnectivityManager manager=getTargetContext().getSystemService(android.net.ConnectivityManager.class);
        android.net.NetworkCapabilities capabilities=manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities!=null && capabilities.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET);
    }
    private void awaitOffline() {
        long deadline=SystemClock.uptimeMillis()+15000;
        while(platformOnline() && SystemClock.uptimeMillis()<deadline)SystemClock.sleep(100);
        if(platformOnline())throw new AssertionError("Emulator radios did not disconnect");
    }
    private android.net.ConnectivityManager.NetworkCallback networkCallback()throws Exception {
        Object access=field("weatherAccess");Field callback=access.getClass().getDeclaredField("network");callback.setAccessible(true);
        return (android.net.ConnectivityManager.NetworkCallback)callback.get(access);
    }
    private void callbackCases()throws Exception {
        android.net.ConnectivityManager manager=getTargetContext().getSystemService(android.net.ConnectivityManager.class);
        android.net.Network active=manager.getActiveNetwork();
        if(active==null || !platformOnline())throw new AssertionError("Callback race fixture requires a live synchronous network snapshot");
        android.net.ConnectivityManager.NetworkCallback previous=networkCallback();
        main(()->previous.onLost(active));await("offline");
        check("H15 loss callback clears weather despite a stale online snapshot",request()==null);
        main(()->home.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)));
        long settingsDeadline=SystemClock.uptimeMillis()+10000;boolean settingsVisible=false;
        do {
            android.view.accessibility.AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            settingsVisible=root!=null && "com.android.settings".contentEquals(root.getPackageName());
            if(settingsVisible)break;
            SystemClock.sleep(100);
        } while(SystemClock.uptimeMillis()<settingsDeadline);
        if(!settingsVisible)throw new AssertionError("External Settings did not become visible");
        home();
        long deadline=SystemClock.uptimeMillis()+10000;
        while(header().contains("offline") && SystemClock.uptimeMillis()<deadline)SystemClock.sleep(100);
        main(()->previous.onLost(active));SystemClock.sleep(300);
        check("H15 obsolete foreground callback cannot change the new session",networkCallback()!=previous && !header().contains("offline") && request()==null);
    }
    private JSONObject call(JSONObject command)throws Exception {final String[] result={null};main(()->{Method m=home.getClass().getDeclaredMethod("call",String.class);m.setAccessible(true);result[0]=(String)m.invoke(null,command.toString());});return new JSONObject(result[0]);}
    private JSONObject fix()throws Exception{return new JSONObject().put("latitude",10.1234).put("longitude",20.5678).put("accuracy",10).put("time",System.currentTimeMillis()/1000);}
    private JSONObject begin()throws Exception{return call(new JSONObject().put("action","weather_refresh").put("permission",true).put("online",true).put("fix",fix()).put("now",System.currentTimeMillis()/1000));}
    private void response(long token,String body)throws Exception{call(new JSONObject().put("action","weather_finish").put("token",token).put("body",body).put("failure",JSONObject.NULL).put("now",System.currentTimeMillis()/1000));sync();}
    private static final java.util.concurrent.atomic.AtomicInteger opened=new java.util.concurrent.atomic.AtomicInteger();
    private static volatile FakeConnection transport;
    private static final class FakeConnection extends javax.net.ssl.HttpsURLConnection {
        final java.util.concurrent.CountDownLatch closed=new java.util.concurrent.CountDownLatch(1);
        FakeConnection(java.net.URL url){super(url);opened.incrementAndGet();transport=this;}
        public void connect(){} public boolean usingProxy(){return false;}
        public void disconnect(){closed.countDown();}
        public int getResponseCode(){return 200;}
        public String getCipherSuite(){return "fixture";}
        public java.security.cert.Certificate[] getLocalCertificates(){return null;}
        public java.security.cert.Certificate[] getServerCertificates(){return null;}
        public java.io.InputStream getInputStream(){return new java.io.InputStream(){public int read()throws java.io.IOException {try{closed.await();}catch(InterruptedException error){Thread.currentThread().interrupt();}throw new java.io.IOException("closed fixture");}};}
    }
    private void fetchFake()throws Exception{JSONObject fetch=begin().getJSONObject("fetch").put("url","https://weather.invalid/controlled");main(()->{Object access=field("weatherAccess");Method m=access.getClass().getDeclaredMethod("fetch",JSONObject.class);m.setAccessible(true);m.invoke(access,fetch);});}
    private void cancel()throws Exception{main(()->{Object access=field("weatherAccess");Method m=access.getClass().getDeclaredMethod("cancelWork");m.setAccessible(true);m.invoke(access);});}
    private void awaitOpen(int expected)throws Exception{long end=SystemClock.uptimeMillis()+3000;while(opened.get()<expected&&SystemClock.uptimeMillis()<end)SystemClock.sleep(20);if(opened.get()!=expected)throw new AssertionError("Transport not opened");}
    private void transportCases()throws Exception{
        java.net.URL.setURLStreamHandlerFactory(protocol->protocol.equals("https")?new java.net.URLStreamHandler(){protected java.net.URLConnection openConnection(java.net.URL url){return new FakeConnection(url);}}:null);
        Object access=field("weatherAccess");Field e=access.getClass().getDeclaredField("executor");e.setAccessible(true);java.util.concurrent.ExecutorService executor=(java.util.concurrent.ExecutorService)e.get(access);
        java.util.concurrent.CountDownLatch release=new java.util.concurrent.CountDownLatch(1),started=new java.util.concurrent.CountDownLatch(1);
        java.util.concurrent.Future<?> blocker=executor.submit(()->{started.countDown();try{release.await();}catch(InterruptedException ignored){Thread.currentThread().interrupt();}});
        if(!started.await(3,java.util.concurrent.TimeUnit.SECONDS))throw new AssertionError("Queue fixture did not start");
        try{settings("Weather");fetchFake();cancel();fetchFake();tap("Disable");}finally{release.countDown();}
        blocker.get(3,java.util.concurrent.TimeUnit.SECONDS);executor.submit(()->{}).get(3,java.util.concurrent.TimeUnit.SECONDS);
        check("H15 disabling queued requests prevents every connection from opening",opened.get()==0);
        call(new JSONObject().put("action","preference").put("change",new JSONObject().put("op","weather").put("enabled",true)));sync();
        fetchFake();awaitOpen(1);FakeConnection paused=transport;
        main(()->home.startActivity(new Intent(android.provider.Settings.ACTION_SETTINGS)));SystemClock.sleep(300);
        check("H15 leaving Home disconnects active transport",paused.closed.await(3,java.util.concurrent.TimeUnit.SECONDS));
        home();sync();check("H15 returning Home does not restart canceled transport",opened.get()==1);
        settings("Weather");fetchFake();awaitOpen(2);FakeConnection disabled=transport;tap("Disable");
        check("H15 Disable disconnects active transport",disabled.closed.await(3,java.util.concurrent.TimeUnit.SECONDS));
        call(new JSONObject().put("action","preference").put("change",new JSONObject().put("op","weather").put("enabled",true)));sync();
        long start=SystemClock.elapsedRealtime();fetchFake();awaitOpen(3);FakeConnection slow=transport;await("could not be reached");
        check("H15 overall deadline disconnects a stalled response",slow.closed.getCount()==0&&SystemClock.elapsedRealtime()-start<21000);
    }
    private String saved()throws Exception{return new String(java.nio.file.Files.readAllBytes(new java.io.File(getTargetContext().getFilesDir(),"state.json").toPath()),java.nio.charset.StandardCharsets.UTF_8);}
    public void onStart(){Bundle result=new Bundle();LocationManager locations=null;try{
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
        if(restore){
            await("permission needed");
            check("H15 revoked location after process restart is clearly unavailable",header().contains("unavailable"));
            check("H15 saved units survive restart",state().getString("weather_unit").equals("fahrenheit"));
            check("H15 restart and revocation start no weather request",request()==null);
            settings("Weather");tap("Disable");check("H15 disable persists after restart",!state().getBoolean("weather_enabled"));
            result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);return;
        }
        tap("Skip");await("enable in settings");
        check("H15 disabled weather stays hidden without consent",!state().getBoolean("weather_enabled")&&request()==null&&!((android.view.View)field("weatherHeader")).isShown());
        settings("Weather");String consent=dump(getUiAutomation().getRootInActiveWindow());
        check("H15 consent names service rounded coordinates IP timing and free access",consent.contains("api.open-meteo.com")&&consent.contains("0.1°")&&consent.contains("IP address")&&consent.contains("each tap on Refresh")&&consent.contains("No key or account"));
        tap("Enable");tap("Deny");await("permission needed");check("H15 permission denial is clear and sends no request",request()==null);
        search("Clock");node("Open Clock");check("H15 denial leaves app search useful");home();
        shell("pm grant dev.inkthrum android.permission.ACCESS_FINE_LOCATION");shell("pm grant dev.inkthrum android.permission.ACCESS_COARSE_LOCATION");
        shell("appops set dev.inkthrum android:mock_location allow");
        locations=getTargetContext().getSystemService(LocationManager.class);locations.addTestProvider(LocationManager.GPS_PROVIDER,false,false,false,false,true,true,true,1,1);locations.setTestProviderEnabled(LocationManager.GPS_PROVIDER,true);
        Location location=new Location(LocationManager.GPS_PROVIDER);location.setLatitude(10.1234);location.setLongitude(20.5678);location.setAccuracy(10);location.setTime(System.currentTimeMillis());location.setElapsedRealtimeNanos(SystemClock.elapsedRealtimeNanos());locations.setTestProviderLocation(LocationManager.GPS_PROVIDER,location);
        sync();check("H15 granting location alone does not fetch weather",request()==null);
        callbackCases();
        settings("Weather");tap("Refresh");await("°C");String celsius=header();
        check("H15 explicit refresh obtains live Open-Meteo data over HTTPS",celsius.contains("Open-Meteo")&&!celsius.contains("unavailable"));result.putString("live_celsius",celsius);
        Object fetched=request();check("H15 weather does not enable location learning",!state().getBoolean("location_enabled"));
        settings("Weather");tap("Units");tap("Fahrenheit");await("°F");String fahrenheit=header();
        int c=Integer.parseInt(celsius.substring(0,celsius.indexOf('°'))),f=Integer.parseInt(fahrenheit.substring(0,fahrenheit.indexOf('°')));
        check("H15 Fahrenheit conversion is local and makes no new request",request()==fetched&&Math.abs(f-(c*1.8+32))<=1.5);result.putString("live_fahrenheit",fahrenheit);
        shell("cmd connectivity airplane-mode enable");shell("svc wifi disable");shell("svc data disable");awaitOffline();await("offline");
        check("H15 offline clears the temperature to unavailable",header().contains("unavailable")&&!header().contains("°"));
        settings("Weather");tap("Refresh");check("H15 offline refresh sends no request",request()==fetched);
        shell("cmd connectivity airplane-mode disable");shell("svc wifi enable");shell("svc data enable");long recovery=SystemClock.uptimeMillis()+15000;do{sync();if(!header().contains("offline"))break;SystemClock.sleep(200);}while(SystemClock.uptimeMillis()<recovery);check("H15 network recovers on emulator",!header().contains("offline"));
        check("H15 network recovery does not automatically fetch",request()==fetched);
        long token=begin().getJSONObject("fetch").getLong("token");response(token,"{}");await("invalid or stale");check("H15 malformed transport response becomes visible unavailable state");
        token=begin().getJSONObject("fetch").getLong("token");response(token,"{\"current_units\":{\"temperature_2m\":\"°C\"},\"current\":{\"temperature_2m\":20,\"weather_code\":0,\"time\":1}}");await("invalid or stale");check("H15 stale service response is not displayed as current weather");
        settings("Weather");token=begin().getJSONObject("fetch").getLong("token");tap("Disable");response(token,"{\"current_units\":{\"temperature_2m\":\"°C\"},\"current\":{\"temperature_2m\":20,\"weather_code\":0,\"time\":"+System.currentTimeMillis()/1000+"}}");
        check("H15 disable rejects a delayed response",!state().getBoolean("weather_enabled")&&!((android.view.View)field("weatherHeader")).isShown());
        call(new JSONObject().put("action","preference").put("change",new JSONObject().put("op","weather").put("enabled",true)));sync();
        check("H15 a rejected delayed reading stays absent after re-enable",!header().contains("°"));
        transportCases();
        String saved=saved();check("H15 coordinates and readings are absent from saved state",!saved.contains("latitude")&&!saved.contains("longitude")&&!saved.contains("temperature_2m")&&!saved.contains("10.1234"));
        call(new JSONObject().put("action","preference").put("change",new JSONObject().put("op","weather").put("enabled",true)));
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable error){
        try {Object access=field("weatherAccess");Field visible=access.getClass().getDeclaredField("visible"),registered=access.getClass().getDeclaredField("registered");visible.setAccessible(true);registered.setAccessible(true);result.putString("weather_debug","online="+platformOnline()+" visible="+visible.get(access)+" registered="+registered.get(access));}catch(Exception ignored){}
        result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);
    }finally{try{shell("cmd connectivity airplane-mode disable");shell("svc wifi enable");shell("svc data enable");}catch(Exception ignored){}if(locations!=null)try{locations.removeTestProvider(LocationManager.GPS_PROVIDER);}catch(Exception ignored){}}}
}
