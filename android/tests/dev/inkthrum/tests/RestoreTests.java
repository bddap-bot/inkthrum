package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.os.*;
import android.widget.*;
import org.json.*;

public class RestoreTests extends PreferenceTests {
    private boolean awaitResumed(String componentPattern)throws Exception {
        java.util.regex.Pattern expected=java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*"+componentPattern);
        long deadline=SystemClock.uptimeMillis()+10000;
        do {
            if(expected.matcher(shell("dumpsys activity activities")).find())return true;
            SystemClock.sleep(100);
        } while(SystemClock.uptimeMillis()<deadline);
        return false;
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            JSONObject restored=state();
            check("H09 favorites retain order after process restart",fav(0).equals("Files") && fav(1).equals("Contacts") && ((LinearLayout)field("favoriteDock")).getChildCount()==2);
            check("H10 hidden choice survives process restart",restored.getJSONArray("hidden").length()==1 && restored.getJSONArray("hidden").getJSONObject(0).getString("label").equals("Test Orbit"));
            check("H17 provider, web choice and reset survive process restart",restored.getString("provider").equals("bing") && !restored.getBoolean("web_enabled") && restored.getLong("launches")==0);
            check("H19 skipped tutorial stays dismissed after process restart",restored.getBoolean("tutorial_seen"));
            search("Test Orbit");check("H10 hidden app remains absent from search after restart",((JSONArray)field("rows")).length()==0);
            settings("Hidden apps");tap("Test Orbit");search("Test Orbit");node("Open Test Orbit");check("H10 persisted hiding is recoverable through UI");
            settings("Search provider");check("H17 persisted provider is selected in native settings",node("Bing").isChecked());tap("Cancel");
            home();shell("cmd package set-home-activity com.android.launcher3/.Launcher");
            tap("Launcher settings");tap("Set as default home");tap("Inkthrum");tap("Set as default");
            home();check("H19 system home-role chooser and Home return to Inkthrum",awaitResumed("dev\\.inkthrum/\\.HomeActivity"));
            settings("Change default home");tap("Quickstep");home();
            check("H19 another launcher can be selected and Home returns there",awaitResumed("com\\.android\\.launcher3/"));
            result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("failure",e.toString());try{result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));}catch(Exception ignored){}result.putString("checks",checks.toString());finish(Activity.RESULT_CANCELED,result);}
    }
}
