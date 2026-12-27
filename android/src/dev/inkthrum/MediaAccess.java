package dev.inkthrum;
import android.app.AlertDialog;
import android.content.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.*;
import java.util.*;

final class MediaAccess {
    private final HomeActivity home;
    private final LinearLayout panel;
    private final MediaSessionManager manager;
    private final ComponentName listener;
    private final Map<String,MediaController> controllers=new HashMap<>();
    private boolean listening,active;
    private String displayed="";
    private final MediaController.Callback changed=new MediaController.Callback(){
        public void onPlaybackStateChanged(PlaybackState state){sync();}
        public void onMetadataChanged(MediaMetadata metadata){sync();}
        public void onSessionDestroyed(){sync();}
    };
    private final MediaSessionManager.OnActiveSessionsChangedListener sessions=values->sync();
    MediaAccess(HomeActivity home,LinearLayout panel){
        this.home=home;this.panel=panel;manager=home.getSystemService(MediaSessionManager.class);
        listener=new ComponentName(home,MediaListener.class);
    }
    void settings(){
        new AlertDialog.Builder(home).setTitle("Media controls")
            .setMessage("Optional: control active playback above the app list. Android requires notification access to discover other apps' media sessions. Inkthrum uses session titles and transport controls only; it does not read or save notification content.")
            .setPositiveButton("Enable",(d,w)->{
                JSONObject result=home.event("preference","change",home.object("op","media","enabled",true));
                if(result.has("message")){home.notice(result.optString("message"));return;}
                if(!sync())home.openSystem(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
            }).setNegativeButton("Disable",(d,w)->{
                JSONObject result=home.event("preference","change",home.object("op","media","enabled",false));
                if(result.has("message")){home.notice(result.optString("message"));return;}
                sync();
            }).show();
    }
    void start(){active=true;sync();}
    void stop(){
        active=false;if(listening)manager.removeOnActiveSessionsChangedListener(sessions);listening=false;
        for(MediaController c:controllers.values())c.unregisterCallback(changed);controllers.clear();
    }
    private boolean sync(){
        JSONArray entries=new JSONArray();boolean permitted=true;
        for(MediaController c:controllers.values())c.unregisterCallback(changed);controllers.clear();
        if(home.event("settings").optBoolean("media_enabled")){
            try{
                if(active && !listening){manager.addOnActiveSessionsChangedListener(sessions,listener,new Handler(Looper.getMainLooper()));listening=true;}
                for(MediaController c:manager.getActiveSessions(listener)){
                    if(entries.length()>32)break;
                    PlaybackState state=c.getPlaybackState();if(state==null)continue;
                    String id=c.getPackageName()+":"+c.getSessionToken().hashCode();controllers.put(id,c);
                    if(active)c.registerCallback(changed,new Handler(Looper.getMainLooper()));
                    MediaMetadata metadata=c.getMetadata();CharSequence title=metadata==null?null:metadata.getDescription().getTitle();
                    long actions=state.getActions();
                    entries.put(home.object("id",id,"title",title==null?c.getPackageName():title.toString(),
                        "playing",state.getState()==PlaybackState.STATE_PLAYING,"paused",state.getState()==PlaybackState.STATE_PAUSED,
                        "play",(actions&PlaybackState.ACTION_PLAY)!=0,"pause",(actions&PlaybackState.ACTION_PAUSE)!=0,
                        "next",(actions&PlaybackState.ACTION_SKIP_TO_NEXT)!=0,"previous",(actions&PlaybackState.ACTION_SKIP_TO_PREVIOUS)!=0));
                }
            }catch(SecurityException denied){permitted=false;stop();active=true;}
        }
        JSONObject view=home.event("media","permission",permitted,"sessions",entries);
        render(view);return permitted;
    }
    private void render(JSONObject view){
        String next=view.toString();if(next.equals(displayed))return;displayed=next;
        panel.removeAllViews();JSONObject session=view.optJSONObject("session");
        panel.setVisibility(session==null?View.GONE:View.VISIBLE);
        if(session==null)return;
        TextView title=home.text(session.optString("title"),14);title.setMaxLines(2);panel.addView(title);
        LinearLayout controls=new LinearLayout(home);
        String id=session.optString("id");
        add(controls,id,"previous","Previous",session.optBoolean("previous"));
        add(controls,id,session.optBoolean("playing")?"pause":"play",session.optBoolean("playing")?"Pause":"Play",session.optBoolean(session.optBoolean("playing")?"pause":"play"));
        add(controls,id,"next","Next",session.optBoolean("next"));panel.addView(controls);
    }
    private void add(LinearLayout row,String id,String command,String label,boolean enabled){
        Button b=home.button(label,v->{
            sync();JSONObject action=home.event("media_action","id",id,"command",command);
            MediaController c=controllers.get(id);
            if(!action.optBoolean("allowed") || c==null){home.notice(action.optString("message","Playback session ended."));return;}
            try{
                MediaController.TransportControls transport=c.getTransportControls();
                switch(command){case "play":transport.play();break;case "pause":transport.pause();break;case "next":transport.skipToNext();break;case "previous":transport.skipToPrevious();break;default:break;}
            }catch(RuntimeException unavailable){home.notice("Playback session ended.");sync();}
        });
        b.setEnabled(enabled);b.setContentDescription(label+" playback");row.addView(b,new LinearLayout.LayoutParams(0,-2,1));
    }
}
