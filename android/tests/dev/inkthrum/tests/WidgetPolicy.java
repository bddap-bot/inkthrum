package dev.inkthrum.tests;

import android.app.Activity;
import android.app.admin.DevicePolicyManager;
import android.content.ComponentName;
import android.os.Bundle;
import android.widget.TextView;

public class WidgetPolicy extends Activity {
    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        DevicePolicyManager manager=getSystemService(DevicePolicyManager.class);
        ComponentName admin=new ComponentName(this,WidgetAdmin.class);
        if(!manager.isProfileOwnerApp(getPackageName()))throw new IllegalStateException("Expected isolated profile owner");
        manager.addCrossProfileWidgetProvider(admin,getPackageName());
        manager.setProfileEnabled(admin);
        if(!manager.getCrossProfileWidgetProviders(admin).contains(getPackageName()))throw new IllegalStateException("Widget sharing not enabled");
        TextView view=new TextView(this);view.setText("Widget sharing enabled");setContentView(view);
    }
}
