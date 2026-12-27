package dev.inkthrum;

import android.content.*;
import android.os.*;
import java.util.*;

final class ProfileAccess {
    private final HomeActivity home;
    private final UserManager users;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private Map<UserHandle,Boolean> snapshot=new HashMap<>();
    private boolean visible;
    private final Runnable tick=()->sync(false);
    private final BroadcastReceiver changes=new BroadcastReceiver(){
        @Override public void onReceive(Context context,Intent intent){if(visible)sync(true);}
    };
    ProfileAccess(HomeActivity home,UserManager users){this.home=home;this.users=users;}
    static boolean available(UserManager users,UserHandle profile){
        try{return !users.isQuietModeEnabled(profile)&&users.isUserUnlocked(profile);}
        catch(SecurityException removed){return false;}
    }
    private Map<UserHandle,Boolean> current(){
        Map<UserHandle,Boolean> state=new HashMap<>();
        for(UserHandle profile:users.getUserProfiles())state.put(profile,available(users,profile));
        return state;
    }
    private void sync(boolean force){
        if(!visible)return;
        Map<UserHandle,Boolean> next=current();boolean changed=!next.equals(snapshot);snapshot=next;
        if(force||changed)home.refresh();
        handler.removeCallbacks(tick);
        // API30 does not deliver a public parent-profile broadcast for every stopped/locked transition.
        if(snapshot.size()>1)handler.postDelayed(tick,2000);
    }
    void start(){
        if(visible)return;
        IntentFilter filter=new IntentFilter();
        filter.addAction(Intent.ACTION_MANAGED_PROFILE_ADDED);
        filter.addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED);
        filter.addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE);
        filter.addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE);
        filter.addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED);
        if(Build.VERSION.SDK_INT>=33)home.registerReceiver(changes,filter,Context.RECEIVER_NOT_EXPORTED);
        else home.registerReceiver(changes,filter);
        visible=true;snapshot=current();
        if(snapshot.size()>1)handler.postDelayed(tick,2000);
    }
    void stop(){if(!visible)return;visible=false;handler.removeCallbacks(tick);home.unregisterReceiver(changes);}
}
