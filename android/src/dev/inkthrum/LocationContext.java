package dev.inkthrum;

import android.Manifest;
import android.app.AlertDialog;
import android.content.pm.PackageManager;
import android.location.*;
import android.os.Bundle;
import org.json.JSONObject;

final class LocationContext implements LocationListener {
    private final HomeActivity home;
    private final LocationManager manager;
    private Location latest;
    LocationContext(HomeActivity home) { this.home=home; manager=home.getSystemService(LocationManager.class); }
    private boolean permitted() { return home.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED; }
    void settings() {
        new AlertDialog.Builder(home).setTitle("Location learning")
            .setMessage("Optional: learn apps by nearby area while Home is visible. Locations are rounded to a 0.05° grid before learning; coordinates are not saved or sent. Disable forgets learned areas. Time-based suggestions work without location.")
            .setPositiveButton("Enable",(d,w)->{
                if (!permitted()) home.requestPermissions(new String[]{Manifest.permission.ACCESS_FINE_LOCATION,Manifest.permission.ACCESS_COARSE_LOCATION},3);
                else enable();
            }).setNegativeButton("Disable",(d,w)->{
                JSONObject result=home.event("preference","change",home.object("op","location","enabled",false));
                if(result.has("message")){home.notice(result.optString("message"));return;}
                stop();latest=null;sync();home.refresh();
            }).show();
    }
    void permissionResult() {
        if (permitted()) enable();
        else { sync(true); home.refresh(); }
    }
    private void enable() {
        JSONObject result=home.event("preference","change",home.object("op","location","enabled",true));
        if(result.has("message")) home.notice(result.optString("message"));
        start();home.refresh();
    }
    void start() {
        stop();
        if(permitted() && home.event("settings").optBoolean("location_enabled")) {
            for(String provider:manager.getProviders(true)) {
                try {
                    Location fix=manager.getLastKnownLocation(provider);
                    if(fix!=null && (latest==null || fix.getTime()>latest.getTime())) latest=fix;
                    manager.requestLocationUpdates(provider,60000,100,this);
                } catch(SecurityException | IllegalArgumentException ignored) { }
            }
        }
        sync();
    }
    void sync() { sync(false); }
    private void sync(boolean requested) {
        if(!permitted()) latest=null;
        home.event("location","permission",permitted(),"requested",requested,"fix",latest==null ? JSONObject.NULL : home.object("latitude",latest.getLatitude(),"longitude",latest.getLongitude(),"accuracy",latest.hasAccuracy()?latest.getAccuracy():100000,"time",latest.getTime()/1000),"now",System.currentTimeMillis()/1000);
    }
    void stop() { manager.removeUpdates(this); }
    public void onLocationChanged(Location fix) { latest=fix;sync();home.refresh(); }
    public void onProviderDisabled(String provider) { latest=null;sync();home.refresh(); }
    public void onProviderEnabled(String provider) { start();home.refresh(); }
    public void onStatusChanged(String p,int s,Bundle b) { }
}
