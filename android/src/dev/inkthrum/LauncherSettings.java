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
        JSONObject current=state();
        android.widget.LinearLayout entries=new android.widget.LinearLayout(home);entries.setOrientation(android.widget.LinearLayout.VERTICAL);
        android.widget.ScrollView scroll=new android.widget.ScrollView(home);scroll.addView(entries);
        android.widget.LinearLayout panel=new android.widget.LinearLayout(home);panel.setOrientation(android.widget.LinearLayout.VERTICAL);panel.setPadding(dp(8),dp(8),dp(8),dp(24));panel.setBackgroundColor(home.background);
        AlertDialog dialog=new ChoiceDialog(home).setView(panel).create();
        android.widget.LinearLayout toolbar=new android.widget.LinearLayout(home);toolbar.setGravity(android.view.Gravity.CENTER_VERTICAL);toolbar.setPadding(dp(16),0,0,0);
        toolbar.addView(home.text("Launcher settings",22),new android.widget.LinearLayout.LayoutParams(0,-2,1));toolbar.addView(home.button("Close",v->dialog.dismiss()));panel.addView(toolbar);
        panel.addView(scroll,new android.widget.LinearLayout.LayoutParams(-1,0,1));
        scroll.setScrollbarFadingEnabled(false);scroll.setScrollBarSize(dp(2));
        scroll.setVerticalScrollbarThumbDrawable(new android.graphics.drawable.ColorDrawable(home.accent));
        section(entries,"Your home");
        if(home.getSystemService(RoleManager.class).isRoleHeld(RoleManager.ROLE_HOME)) row(entries,dialog,"Default home","Inkthrum is your home app · tap to change",Action.CHANGE_HOME);
        else row(entries,dialog,"Set as default home","Use Inkthrum when you press Home",Action.SET_HOME);
        row(entries,dialog,"Appearance",current.optBoolean("wallpaper")?"System wallpaper":"Plain background",Action.APPEARANCE);
        row(entries,dialog,"Favorites",current.optJSONArray("favorites").length()+" of 4 pinned",Action.FAVORITES);
        row(entries,dialog,"Hidden apps",current.optJSONArray("hidden").length()+" hidden",Action.HIDDEN);
        row(entries,dialog,"Widgets","Add and arrange widgets",Action.WIDGETS);
        section(entries,"Search");
        row(entries,dialog,"Web actions",onOff(current,"web_enabled"),Action.WEB);
        row(entries,dialog,"Search provider",current.optString("provider").equals("duck_duck_go")?"DuckDuckGo":current.optString("provider").equals("google")?"Google":"Bing",Action.PROVIDER);
        row(entries,dialog,"Contact search",onOff(current,"contacts_enabled"),Action.CONTACTS);
        section(entries,"Optional features");
        row(entries,dialog,"Location learning",onOff(current,"location_enabled"),Action.LOCATION);
        row(entries,dialog,"Calendar events",onOff(current,"calendar_enabled"),Action.CALENDAR);
        row(entries,dialog,"Media controls",onOff(current,"media_enabled"),Action.MEDIA);
        row(entries,dialog,"Weather",onOff(current,"weather_enabled"),Action.WEATHER);
        section(entries,"Learning");
        row(entries,dialog,"Usage insight",current.optLong("launches")+" confirmed launches",Action.USAGE);
        row(entries,dialog,"Reset learning","Forget launch history",Action.RESET);
        section(entries,"Getting started");
        row(entries,dialog,"Change default home","Choose another launcher",Action.CHANGE_HOME);
        row(entries,dialog,"Input guide","Writing, typing and speaking",Action.GUIDE);
        entries.setBackgroundColor(home.background);dialog.show();
        android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();shape.setColor(home.background);shape.setCornerRadius(dp(20));
        panel.setBackground(shape);panel.setClipToOutline(true);dialog.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        dialog.getWindow().setLayout(Math.min(dp(560),home.getResources().getDisplayMetrics().widthPixels-dp(32)),Math.min(dp(780),home.getResources().getDisplayMetrics().heightPixels-dp(96)));
    }
    private String onOff(JSONObject state,String key){return state.optBoolean(key)?"On":"Off · enable when needed";}
    private enum Action {SET_HOME, CHANGE_HOME, GUIDE, FAVORITES, HIDDEN, WEB, PROVIDER, USAGE, RESET, LOCATION, CONTACTS, CALENDAR, MEDIA, APPEARANCE, WIDGETS, WEATHER}
    private int dp(int value){return Math.round(value*home.getResources().getDisplayMetrics().density);}
    private void section(android.widget.LinearLayout entries,String title){
        android.widget.TextView heading=home.text(title,14);heading.setPadding(dp(16),dp(12),dp(16),dp(8));heading.setBackgroundColor(home.getColor(R.color.wash));heading.setTypeface(android.graphics.Typeface.DEFAULT,android.graphics.Typeface.BOLD);heading.setTextColor(home.accent);heading.setAccessibilityHeading(true);entries.addView(heading);
    }
    private void row(android.widget.LinearLayout entries,AlertDialog dialog,String title,String detail,Action action){
        android.widget.LinearLayout row=new android.widget.LinearLayout(home);row.setOrientation(android.widget.LinearLayout.VERTICAL);row.setPadding(dp(16),dp(12),dp(16),dp(12));row.setMinimumHeight(dp(64));
        android.widget.LinearLayout line=new android.widget.LinearLayout(home);line.setGravity(android.view.Gravity.CENTER_VERTICAL);
        line.addView(home.text(title,17),new android.widget.LinearLayout.LayoutParams(0,-2,1));line.addView(home.text("›",20));row.addView(line);
        android.widget.TextView summary=home.text(detail,14);summary.setTextColor(home.getColor(R.color.secondary));row.addView(summary);row.setBackgroundResource(android.R.drawable.list_selector_background);
        ChoiceDialog.guard(row);row.setFocusable(true);row.setContentDescription(title+". "+detail);
        row.setOnClickListener(v->{dialog.dismiss();choose(action);});entries.addView(row);
    }
    private void choose(Action which){
                switch(which) {
                    case WEATHER:home.weatherAccess.settings();break;
                    case WIDGETS:home.widgetAccess.open();break;
                    case APPEARANCE:appearance();break;
                    case MEDIA:home.mediaAccess.settings();break;
                    case CALENDAR:home.calendarAccess.settings();break;
                    case CONTACTS:home.contactAccess.settings();break;
                    case LOCATION:home.locationContext.settings();break;
                    case SET_HOME:
                        RoleManager roles=home.getSystemService(RoleManager.class);
                        if(roles.isRoleAvailable(RoleManager.ROLE_HOME)) home.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME),2);
                        break;
                    case CHANGE_HOME:home.openSystem(new Intent(Settings.ACTION_HOME_SETTINGS));break;
                    case GUIDE:tutorial(false);break;
                    case FAVORITES:favorites();break;
                    case HIDDEN:hidden();break;
                    case WEB:new ChoiceDialog(home).setTitle("Web actions")
                        .setMessage("An explicit Search web action opens your browser and sends the query to the selected provider. No query is sent while you type or draw.")
                        .setPositiveButton("Enable",(x,y)->apply(home.object("op","web","enabled",true)))
                        .setNegativeButton("Disable",(x,y)->apply(home.object("op","web","enabled",false))).show();break;
                    case PROVIDER:provider();break;
                    case USAGE:JSONObject s=state();new ChoiceDialog(home).setTitle("Usage insight")
                        .setMessage(s.optLong("launches")+" successful launches across "+s.optInt("learned_apps")+" apps. Only launch history changes suggestions; favorite edits do not train them.")
                        .setPositiveButton("Close",null).show();break;
                    case RESET:new ChoiceDialog(home).setTitle("Reset learning?")
                        .setMessage("Remove launch history. Favorites, hidden apps and search choices stay as they are.")
                        .setPositiveButton("Reset",(x,y)->apply(home.object("op","reset_learning"))).setNegativeButton("Cancel",null).show();break;
                }
    }
    private void appearance(){
        JSONObject s=state();
        new ChoiceDialog(home).setTitle("Appearance").setItems(new String[]{"Choose system wallpaper",s.optBoolean("wallpaper")?"Hide wallpaper":"Show wallpaper","Icon style"},(d,n)->{
            if(n==0)home.openSystem(new Intent(Intent.ACTION_SET_WALLPAPER));
            else if(n==1)apply(home.object("op","wallpaper","enabled",!s.optBoolean("wallpaper")));
            else new ChoiceDialog(home).setTitle("Icon style").setSingleChoiceItems(new String[]{"Native icons","Framed icons"},s.optBoolean("framed_icons")?1:0,(dialog,choice)->{apply(home.object("op","framed_icons","enabled",choice==1));dialog.dismiss();}).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Close",null).show();
    }
    void tutorial(boolean first) {
        AlertDialog.Builder dialog=new ChoiceDialog(home).setTitle("Find your next app")
            .setMessage("Draw a large letter over the home list, then pause for results. Add letters to narrow them; swipe left to erase. Slide up or down on icons to scroll.\n\nTap an app to open it. Long press for favorites, hiding and app management.\n\nApps lists everything alphabetically. You can also swipe in from the lower right edge.\n\nHold to talk, say an English app name and release. Or tap Type.")
            .setPositiveButton("Got it",(d,w)->apply(home.object("op","tutorial_seen")));
        if(first) dialog.setNegativeButton("Skip",(d,w)->apply(home.object("op","tutorial_seen"))).setOnCancelListener(d->apply(home.object("op","tutorial_seen")));
        dialog.show();
    }
    void appMenu(JSONObject app) {
        if(app==null || !app.has("id")) return;
        JSONObject options = home.event("favorite_slots","id",app.optJSONObject("id"));
        boolean hidden = options.optBoolean("hidden");
        int pinned = options.optInt("pinned_slot", -1);
        JSONArray slots = options.optJSONArray("slots");
        java.util.ArrayList<String> actions = new java.util.ArrayList<>();
        actions.add(hidden ? "Pin favorite and restore to search" : pinned < 0 ? "Pin favorite" : "Unpin favorite");
        actions.add(hidden ? "Restore to home and search" : pinned >= 0
                ? "Unpin and hide from home and search" : "Hide from home and search");
        actions.add("App information");
        actions.add("Uninstall");
        if (pinned >= 0 && slots != null && slots.length() > 1) actions.add("Swap favorite");
        new ChoiceDialog(home).setTitle(home.appLabel(app))
            .setItems(actions.toArray(new String[0]), (d,w) -> {
                if (w == 0 && pinned >= 0) apply(home.object("op","remove_favorite","slot",pinned));
                else if (w == 0 || w == 4) chooseSlot(app, slots, pinned >= 0);
                else if (w == 1) apply(home.object("op",hidden ? "unhide" : "hide","id",app.optJSONObject("id")));
                else home.manageApp(app,w==3);
            }).setNegativeButton("Cancel",null).show();
    }
    private void chooseSlot(JSONObject app, JSONArray slots, boolean swap) {
        if(slots==null) { home.notice("Favorite choices unavailable. Try again."); return; }
        String[] names=new String[slots.length()];
        for(int i=0;i<names.length;i++) names[i]="Slot "+(slots.optJSONObject(i).optInt("slot")+1)+" · "+home.appLabel(slots.optJSONObject(i));
        ChoiceDialog dialog = new ChoiceDialog(home);
        dialog.setTitle((swap ? "Swap " : "Pin ") + home.appLabel(app) + " · 4 slots");
        if (!swap && slots.length() > 0 && !slots.optJSONObject(slots.length()-1).has("id")) {
            android.widget.TextView order = new android.widget.TextView(home);
            order.setText("Favorites fill in order. Reorder them in Customize.");
            order.setPadding(dp(24), dp(8), dp(24), dp(8));
            dialog.setView(order);
        }
        dialog.setItems(names, (d,n) -> apply(home.object("op","favorite","id",app.optJSONObject("id"),
                "slot",slots.optJSONObject(n).optInt("slot")))).setNegativeButton("Cancel",null).show();
    }

    private void favorites() {
        JSONArray favorites=state().optJSONArray("favorites");
        if(favorites.length()==0) { home.notice("No favorites yet. Long press an app to pin it.");return; }
        String[] names=new String[favorites.length()];for(int i=0;i<names.length;i++) names[i]=(i+1)+" · "+home.appLabel(favorites.optJSONObject(i));
        new ChoiceDialog(home).setTitle("Favorites").setItems(names,(d,slot)->{
            java.util.ArrayList<String> choices=new java.util.ArrayList<>();
            if(slot>0) choices.add("Move left");if(slot+1<favorites.length()) choices.add("Move right");choices.add("Replace");choices.add("Remove");
            new ChoiceDialog(home).setTitle(home.appLabel(favorites.optJSONObject(slot)))
                .setItems(choices.toArray(new String[0]),(x,index)->{
                    String choice=choices.get(index);
                    if(choice.equals("Move left") || choice.equals("Move right")) apply(home.object("op","move_favorite","from",slot,"to",slot+(choice.equals("Move left")?-1:1)));
                    else if(choice.equals("Remove")) apply(home.object("op","remove_favorite","slot",slot));
                    else {
                        JSONArray apps=state().optJSONArray("all_apps");String[] labels=new String[apps.length()];
                        for(int i=0;i<labels.length;i++) labels[i]=home.appLabel(apps.optJSONObject(i));
                        new ChoiceDialog(home).setTitle("Replace favorite").setItems(labels,(a,n)->apply(home.object("op","favorite","id",apps.optJSONObject(n).optJSONObject("id"),"slot",slot))).setNegativeButton("Cancel",null).show();
                    }
                }).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Close",null).show();
    }
    private void hidden() {
        JSONArray apps=state().optJSONArray("hidden");
        if(apps.length()==0) { home.notice("No hidden apps. Long press an app to hide it from home and search. It stays in Apps.");return; }
        String[] labels=new String[apps.length()];for(int i=0;i<labels.length;i++) labels[i]=home.appLabel(apps.optJSONObject(i));
        new ChoiceDialog(home).setTitle("Restore hidden app").setItems(labels,(d,n)->apply(home.object("op","unhide","id",apps.optJSONObject(n).optJSONObject("id")))).setNegativeButton("Close",null).show();
    }
    private void provider() {
        String[] ids={"duck_duck_go","google","bing"};String current=state().optString("provider");int selected=java.util.Arrays.asList(ids).indexOf(current);
        new ChoiceDialog(home).setTitle("Search provider").setSingleChoiceItems(new String[]{"DuckDuckGo","Google","Bing"},selected,(d,n)->{
            apply(home.object("op","provider","provider",ids[n]));d.dismiss();
        }).setNegativeButton("Cancel",null).show();
    }
}
