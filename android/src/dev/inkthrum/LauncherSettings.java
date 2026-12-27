package dev.inkthrum;

import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.Intent;
import android.provider.Settings;
import org.json.*;

/** Native dialogs for choices and state supplied by the Rust core. */
final class LauncherSettings {
    private final HomeActivity home;
    LauncherSettings(HomeActivity home) { this.home=home; }
    private JSONObject state() { return home.event("settings"); }
    private void apply(JSONObject change) {
        JSONObject result=home.event("preference","change",change);
        home.applyAppearance();home.refresh();
        if(result.has("message")) home.notice(result.optString("message"));
    }
    void open() {
        new AlertDialog.Builder(home).setTitle("Home settings")
            .setItems(new String[]{"Set as default home","Change default home","Input guide","Favorites","Hidden apps","Web actions","Search provider","Usage insight","Reset learning","Location learning","Contact search","Calendar events","Media controls","Appearance","Widgets","Weather"},(d,which)->{
                switch(which) {
                    case 15:home.weatherAccess.settings();break;
                    case 14:home.widgetAccess.open();break;
                    case 13:appearance();break;
                    case 12:home.mediaAccess.settings();break;
                    case 11:home.calendarAccess.settings();break;
                    case 10:home.contactAccess.settings();break;
                    case 9:home.locationContext.settings();break;
                    case 0:
                        RoleManager roles=home.getSystemService(RoleManager.class);
                        if(roles.isRoleAvailable(RoleManager.ROLE_HOME)) home.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME),2);
                        break;
                    case 1:home.openSystem(new Intent(Settings.ACTION_HOME_SETTINGS));break;
                    case 2:tutorial(false);break;
                    case 3:favorites();break;
                    case 4:hidden();break;
                    case 5:new AlertDialog.Builder(home).setTitle("Web actions")
                        .setMessage("An explicit Search web action opens your browser and sends the query to the selected provider. No query is sent while you type or draw.")
                        .setPositiveButton("Enable",(x,y)->apply(home.object("op","web","enabled",true)))
                        .setNegativeButton("Disable",(x,y)->apply(home.object("op","web","enabled",false))).show();break;
                    case 6:provider();break;
                    case 7:JSONObject s=state();new AlertDialog.Builder(home).setTitle("Usage insight")
                        .setMessage(s.optLong("launches")+" successful launches across "+s.optInt("learned_apps")+" apps. Only launch history changes suggestions; favorite edits do not train them.")
                        .setPositiveButton("Close",null).show();break;
                    case 8:new AlertDialog.Builder(home).setTitle("Reset learning?")
                        .setMessage("Remove launch history. Favorites, hidden apps and search choices stay as they are.")
                        .setPositiveButton("Reset",(x,y)->apply(home.object("op","reset_learning"))).setNegativeButton("Cancel",null).show();break;
                }
            }).setNegativeButton("Close",null).show();
    }
    private void appearance(){
        JSONObject s=state();
        new AlertDialog.Builder(home).setTitle("Appearance").setItems(new String[]{"Choose system wallpaper",s.optBoolean("wallpaper")?"Hide wallpaper":"Show wallpaper","Icon style"},(d,n)->{
            if(n==0)home.openSystem(new Intent(Intent.ACTION_SET_WALLPAPER));
            else if(n==1)apply(home.object("op","wallpaper","enabled",!s.optBoolean("wallpaper")));
            else new AlertDialog.Builder(home).setTitle("Icon style").setSingleChoiceItems(new String[]{"Native icons","Framed icons"},s.optBoolean("framed_icons")?1:0,(dialog,choice)->{apply(home.object("op","framed_icons","enabled",choice==1));dialog.dismiss();}).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Close",null).show();
    }
    void tutorial(boolean first) {
        AlertDialog.Builder dialog=new AlertDialog.Builder(home).setTitle("Find your next app")
            .setMessage("Draw a large letter over the home list, then pause to see results. Add letters to narrow the search; swipe left to erase. Tap an app to open it, or long press for favorites, hiding and app management. Apps opens the alphabetical drawer; its A–Z control jumps to a letter. Swipe in from the right edge to open Apps. Type is always available. Hold to talk, speak an English app name and release.")
            .setPositiveButton("Got it",(d,w)->apply(home.object("op","tutorial_seen")));
        if(first) dialog.setNegativeButton("Skip",(d,w)->apply(home.object("op","tutorial_seen"))).setCancelable(false);
        dialog.show();
    }
    void appMenu(JSONObject app) {
        if(app==null || !app.has("id")) return;
        new AlertDialog.Builder(home).setTitle(app.optString("label"))
            .setItems(new String[]{"Pin favorite","Hide from suggestions","App information","Uninstall"},(d,w)->{
                if(w==0) chooseSlot(app);
                else if(w==1) apply(home.object("op","hide","id",app.optJSONObject("id")));
                else home.manageApp(app,w==3);
            }).setNegativeButton("Cancel",null).show();
    }
    private void chooseSlot(JSONObject app) {
        JSONArray slots=home.event("favorite_slots","id",app.optJSONObject("id")).optJSONArray("slots");
        if(slots==null) { home.notice("Favorite choices unavailable. Try again."); return; }
        String[] names=new String[slots.length()];
        for(int i=0;i<names.length;i++) names[i]="Slot "+(slots.optJSONObject(i).optInt("slot")+1)+" · "+slots.optJSONObject(i).optString("label");
        new AlertDialog.Builder(home).setTitle("Choose favorite slot").setItems(names,(d,n)->apply(home.object("op","favorite","id",app.optJSONObject("id"),"slot",slots.optJSONObject(n).optInt("slot")))).setNegativeButton("Cancel",null).show();
    }

    private void favorites() {
        JSONArray favorites=state().optJSONArray("favorites");
        if(favorites.length()==0) { home.notice("No favorites yet. Long press an app to pin it.");return; }
        String[] names=new String[favorites.length()];for(int i=0;i<names.length;i++) names[i]=(i+1)+" · "+favorites.optJSONObject(i).optString("label");
        new AlertDialog.Builder(home).setTitle("Favorites").setItems(names,(d,slot)->{
            java.util.ArrayList<String> choices=new java.util.ArrayList<>();
            if(slot>0) choices.add("Move left");if(slot+1<favorites.length()) choices.add("Move right");choices.add("Replace");choices.add("Remove");
            new AlertDialog.Builder(home).setTitle(favorites.optJSONObject(slot).optString("label"))
                .setItems(choices.toArray(new String[0]),(x,index)->{
                    String choice=choices.get(index);
                    if(choice.equals("Move left") || choice.equals("Move right")) apply(home.object("op","move_favorite","from",slot,"to",slot+(choice.equals("Move left")?-1:1)));
                    else if(choice.equals("Remove")) apply(home.object("op","remove_favorite","slot",slot));
                    else {
                        JSONArray apps=state().optJSONArray("all_apps");String[] labels=new String[apps.length()];
                        for(int i=0;i<labels.length;i++) labels[i]=apps.optJSONObject(i).optString("label");
                        new AlertDialog.Builder(home).setTitle("Replace favorite").setItems(labels,(a,n)->apply(home.object("op","favorite","id",apps.optJSONObject(n).optJSONObject("id"),"slot",slot))).setNegativeButton("Cancel",null).show();
                    }
                }).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Close",null).show();
    }
    private void hidden() {
        JSONArray apps=state().optJSONArray("hidden");
        if(apps.length()==0) { home.notice("No hidden apps. Long press an app to hide it from suggestions.");return; }
        String[] labels=new String[apps.length()];for(int i=0;i<labels.length;i++) labels[i]=apps.optJSONObject(i).optString("label");
        new AlertDialog.Builder(home).setTitle("Restore hidden app").setItems(labels,(d,n)->apply(home.object("op","unhide","id",apps.optJSONObject(n).optJSONObject("id")))).setNegativeButton("Close",null).show();
    }
    private void provider() {
        String[] ids={"duck_duck_go","google","bing"};String current=state().optString("provider");int selected=java.util.Arrays.asList(ids).indexOf(current);
        new AlertDialog.Builder(home).setTitle("Search provider").setSingleChoiceItems(new String[]{"DuckDuckGo","Google","Bing"},selected,(d,n)->{
            apply(home.object("op","provider","provider",ids[n]));d.dismiss();
        }).setNegativeButton("Cancel",null).show();
    }
}
