package dev.inkthrum;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.location.*;
import android.net.*;
import android.os.*;
import android.widget.Button;
import org.json.*;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import javax.net.ssl.HttpsURLConnection;

final class WeatherAccess {
    private final HomeActivity home;
    private final Button header;
    private final LocationManager locations;
    private final ConnectivityManager connectivity;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService executor=Executors.newSingleThreadExecutor();
    private volatile boolean visible;
    private final Object admission=new Object();
    private volatile long generation;
    private HttpsURLConnection connection;
    private Runnable deadline;
    private Future<?> request;
    private CancellationSignal locationRequest;
    private boolean registered,refreshAfterPermission;
    private final Runnable tick=new Runnable(){public void run(){if(visible){sync();handler.postDelayed(this,60000);}}};
    private ConnectivityManager.NetworkCallback network;
    WeatherAccess(HomeActivity home,Button header){this.home=home;this.header=header;locations=home.getSystemService(LocationManager.class);connectivity=home.getSystemService(ConnectivityManager.class);header.setOnClickListener(v->{if(home.event("settings").optBoolean("weather_enabled"))refresh();else settings();});header.setOnLongClickListener(v->{settings();return true;});}
    private long now(){return System.currentTimeMillis()/1000;}
    private boolean permitted(){return home.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED;}
    private boolean online(){NetworkCapabilities capabilities=connectivity.getNetworkCapabilities(connectivity.getActiveNetwork());return capabilities!=null&&capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET);}
    private void render(JSONObject result){JSONObject weather=result.optJSONObject("weather");if(weather==null)return;header.setVisibility(weather.optBoolean("enabled")?android.view.View.VISIBLE:android.view.View.GONE);header.setText(weather.optString("text"));header.setEnabled(!weather.optBoolean("loading"));header.setContentDescription(weather.optString("text")+(weather.optBoolean("enabled")?". Refresh weather":". Weather settings"));}
    void sync(){boolean permission=permitted(),connected=online();if(!permission||!connected||!home.event("settings").optBoolean("weather_enabled"))cancelWork();render(home.event("weather_state","permission",permission,"online",connected,"now",now()));}
    private void networkChanged(long token,boolean connected){
        JSONObject result=home.event("weather_network","token",token,"permission",permitted(),"online",connected,"now",now());
        if(result.optBoolean("cancel_transport"))cancelWork();
        render(result);
    }
    void settings(){
        JSONObject preferences=home.event("settings");boolean enabled=preferences.optBoolean("weather_enabled");
        new AlertDialog.Builder(home).setTitle("Weather").setMessage(preferences.optString("weather_consent"))
            .setPositiveButton(enabled?"Refresh":"Enable",(d,w)->{
                if(!enabled){JSONObject changed=home.event("preference","change",home.object("op","weather","enabled",true));if(!changed.optBoolean("weather_enabled")){home.notice(changed.optString("message"));return;}}
                if(!permitted()){refreshAfterPermission=true;home.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},6);}else refresh();
            }).setNegativeButton(enabled?"Disable":"Cancel",(d,w)->{if(enabled){JSONObject changed=home.event("preference","change",home.object("op","weather","enabled",false));cancelWork();sync();if(changed.has("message"))home.notice(changed.optString("message"));}})
            .setNeutralButton("Units",(d,w)->new AlertDialog.Builder(home).setTitle("Temperature units").setSingleChoiceItems(new String[]{"Celsius","Fahrenheit"},preferences.optString("weather_unit").equals("fahrenheit")?1:0,(dialog,choice)->{JSONObject changed=home.event("preference","change",home.object("op","weather_unit","unit",choice==0?"celsius":"fahrenheit"));if(changed.has("message"))home.notice(changed.optString("message"));sync();dialog.dismiss();}).setNegativeButton("Cancel",null).show()).show();
    }
    void permissionResult(){if(!permitted()){refreshAfterPermission=false;sync();}else if(visible){refreshAfterPermission=false;refresh();}}
    void start(){
        visible=true;
        if(!registered){
            final long token=home.event("weather_watch_start").optLong("token");
            network=new ConnectivityManager.NetworkCallback(){
                // Callback arguments are ordered; synchronous network queries
                // here can still describe the network that was just lost.
                public void onLost(Network n){networkChanged(token,false);}
                public void onCapabilitiesChanged(Network n,NetworkCapabilities c){networkChanged(token,c.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET));}
            };
            connectivity.registerDefaultNetworkCallback(network,handler);registered=true;
        }
        handler.removeCallbacks(tick);handler.postDelayed(tick,60000);sync();
        if(refreshAfterPermission&&permitted()){refreshAfterPermission=false;refresh();}
    }
    void stop(){if(!visible)return;visible=false;handler.removeCallbacks(tick);home.event("weather_watch_stop");if(registered){connectivity.unregisterNetworkCallback(network);registered=false;network=null;}cancelWork();}
    void close(){stop();executor.shutdownNow();}
    private void cancelTransport(){
        synchronized(admission){generation++;if(request!=null)request.cancel(true);if(connection!=null){connection.disconnect();connection=null;}}
        if(deadline!=null){handler.removeCallbacks(deadline);deadline=null;}
    }
    private void cancelWork(){if(locationRequest!=null){locationRequest.cancel();locationRequest=null;}cancelTransport();home.event("weather_cancel","now",now());}
    private JSONObject fix(Location location){return location==null?null:home.object("latitude",location.getLatitude(),"longitude",location.getLongitude(),"accuracy",location.hasAccuracy()?location.getAccuracy():100000,"time",location.getTime()/1000);}
    private JSONObject submit(Location location){JSONObject result=home.event("weather_refresh","permission",permitted(),"online",online(),"fix",location==null?JSONObject.NULL:fix(location),"now",now());render(result);JSONObject fetch=result.optJSONObject("fetch");if(fetch!=null)fetch(fetch);return result;}
    private void refresh(){
        if(!visible)return;
        Location latest=null;
        if(permitted()&&home.event("settings").optBoolean("weather_enabled"))for(String provider:locations.getProviders(true)){
            try{Location location=locations.getLastKnownLocation(provider);if(location!=null&&(latest==null||location.getTime()>latest.getTime()))latest=location;}catch(SecurityException|IllegalArgumentException ignored){}
        }
        JSONObject result=submit(latest);
        if(!result.optBoolean("location_needed"))return;
        if(locationRequest!=null)locationRequest.cancel();
        final CancellationSignal signal=new CancellationSignal();locationRequest=signal;
        try{
            String provider=locations.isProviderEnabled(LocationManager.NETWORK_PROVIDER)?LocationManager.NETWORK_PROVIDER:LocationManager.GPS_PROVIDER;
            locations.getCurrentLocation(provider,signal,home.getMainExecutor(),location->{if(visible&&locationRequest==signal){locationRequest=null;submit(location);}});
            handler.postDelayed(()->{if(locationRequest==signal){signal.cancel();locationRequest=null;if(visible)submit(null);}},15000);
        }catch(SecurityException|IllegalArgumentException error){locationRequest=null;submit(null);}
    }
    private void fetch(JSONObject fetch){
        cancelTransport();
        final long token=fetch.optLong("token"),epoch=generation;final String url=fetch.optString("url");
        deadline=()->{if(epoch==generation){cancelTransport();if(visible)render(home.event("weather_finish","token",token,"body",JSONObject.NULL,"failure","transport","now",now()));}};
        handler.postDelayed(deadline,16000);
        request=executor.submit(()->{
            String body=null,failure=null;HttpsURLConnection active=null;
            try{
                synchronized(admission){
                    if(epoch!=generation||!visible||Thread.currentThread().isInterrupted())return;
                    active=(HttpsURLConnection)new URL(url).openConnection();connection=active;
                    active.setConnectTimeout(8000);active.setReadTimeout(8000);active.setInstanceFollowRedirects(false);
                    active.setRequestProperty("User-Agent","Inkthrum/0.1 (+https://github.com/bddap-bot/inkthrum)");
                }
                if(epoch!=generation||Thread.currentThread().isInterrupted())return;
                if(active.getResponseCode()!=200)throw new IOException("Weather service status");
                try(InputStream input=active.getInputStream();ByteArrayOutputStream bytes=new ByteArrayOutputStream()){
                    byte[] buffer=new byte[4096];int n;while((n=input.read(buffer))!=-1){if(epoch!=generation||Thread.currentThread().isInterrupted())return;if(bytes.size()+n>65536)throw new IOException("Weather response too large");bytes.write(buffer,0,n);}
                    body=new String(bytes.toByteArray(),StandardCharsets.UTF_8);
                }
            }catch(IOException|RuntimeException error){failure=online()?"transport":"offline";}
            finally{if(active!=null)active.disconnect();synchronized(admission){if(connection==active)connection=null;}}
            final String response=body,problem=failure;
            handler.post(()->{if(visible&&epoch==generation){if(deadline!=null){handler.removeCallbacks(deadline);deadline=null;}render(home.event("weather_finish","token",token,"body",response==null?JSONObject.NULL:response,"failure",problem==null?JSONObject.NULL:problem,"now",now()));}});
        });
    }
}
