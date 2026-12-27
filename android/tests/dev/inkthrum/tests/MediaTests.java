package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.media.MediaMetadata;
import android.media.session.*;
import android.os.*;
import android.view.View;
import org.json.*;

public class MediaTests extends PreferenceTests {
    private MediaSession session;
    private int pauses,plays,nexts,previous;
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(300);}catch(Exception e){throw new RuntimeException(e);}}
    private void playback(int state){session.setPlaybackState(new PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS).setState(state,0,1).build());}
    private void title(String value){session.setMetadata(new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,value).build());}
    public void onStart(){Bundle result=new Bundle();try{
        shell("cmd notification disallow_listener dev.inkthrum/dev.inkthrum.MediaListener");
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();tap("Skip");
        settings("Media controls");tap("Enable");SystemClock.sleep(500);
        check("H16 explicit media opt-in opens Android notification-access settings",shell("dumpsys activity activities").matches("(?s).*(?:mResumedActivity:|topResumedActivity=)[^\n]*com.android.settings/.*"));
        shell("cmd notification allow_listener dev.inkthrum/dev.inkthrum.MediaListener");home();
        check("H16 no playback leaves header hidden",((View)field("mediaHeader")).getVisibility()==View.GONE);
        main(()->{
            session=new MediaSession(getTargetContext(),"silent-ui-fixture");
            session.setCallback(new MediaSession.Callback(){
                public void onPause(){pauses++;playback(PlaybackState.STATE_PAUSED);}
                public void onPlay(){plays++;playback(PlaybackState.STATE_PLAYING);}
                public void onSkipToNext(){nexts++;title("Next playback");}
                public void onSkipToPrevious(){previous++;title("Previous playback");}
            },new Handler(Looper.getMainLooper()));
            title("Sample playback");playback(PlaybackState.STATE_PLAYING);session.setActive(true);
        });
        node("Pause playback");node("Sample playback");check("H16 active Android session appears with native controls");
        tap("Pause playback");node("Play playback");check("H16 Pause reaches actual session callback",pauses==1);
        tap("Play playback");node("Pause playback");check("H16 Play reaches actual session callback",plays==1);
        tap("Next playback");node("Next playback");check("H16 Next reaches actual session callback",nexts==1);
        tap("Previous playback");node("Previous playback");check("H16 Previous reaches actual session callback",previous==1);
        main(()->{session.setActive(false);session.release();session=null;});
        long until=SystemClock.uptimeMillis()+5000;
        while(((View)field("mediaHeader")).getVisibility()!=View.GONE && SystemClock.uptimeMillis()<until)SystemClock.sleep(100);
        check("H16 released session removes controls safely",((View)field("mediaHeader")).getVisibility()==View.GONE);
        search("Clock");node("Open Clock");check("H16 app search remains usable after playback ends");
        settings("Media controls");tap("Disable");check("H16 media opt-in can be disabled",!state().getBoolean("media_enabled"));
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable error){if(session!=null)session.release();result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}}
}
