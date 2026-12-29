package dev.inkthrum.tests;

import android.app.*;
import android.content.*;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.lang.reflect.*;

public class CatalogTests extends PreferenceTests {
    private boolean changes;
    @Override public void onCreate(Bundle args){changes="true".equals(args.getString("changes"));super.onCreate(args);}
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(100);node("Draw on the list to find an app");}catch(Exception error){throw new RuntimeException(error);}}
    private JSONArray rows()throws Exception{return (JSONArray)field("rows");}
    private JSONObject row(String label)throws Exception{JSONArray items=rows();for(int i=0;i<items.length();i++)if(items.getJSONObject(i).getString("label").equals(label))return items.getJSONObject(i);return null;}
    private void awaitRow(String label,boolean present)throws Exception{long end=SystemClock.uptimeMillis()+10000;do{if((row(label)!=null)==present)return;SystemClock.sleep(50);}while(SystemClock.uptimeMillis()<end);throw new AssertionError("Catalog change missing: "+label+" "+present);}
    private void awaitVisible(String label,boolean present)throws Exception{long end=SystemClock.uptimeMillis()+10000;do{if((find(getUiAutomation().getRootInActiveWindow(),"Open "+label)!=null)==present)return;SystemClock.sleep(50);}while(SystemClock.uptimeMillis()<end);throw new AssertionError("Visible catalog change missing: "+label+" "+present);}
    private void launchOld(JSONObject old)throws Exception{main(()->{Method m=home.getClass().getDeclaredMethod("launch",JSONObject.class);m.setAccessible(true);m.invoke(home,old);});}
    private void large()throws Exception{
        search("zzzzzzzzzzzzzzzzzz");check("Q01 empty results show useful guidance",rows().length()==0&&((TextView)field("message")).getText().toString().contains("No matching apps"));
        home();tap("All apps");JSONArray items=rows();java.util.Set<String> actual=new java.util.HashSet<>(),expected=new java.util.HashSet<>();int count=0;for(int i=0;i<800;i++)expected.add(String.format(java.util.Locale.ROOT,"dev.inkthrum.catalogfixture/dev.inkthrum.catalogfixture.Item%03d",i));for(int i=0;i<items.length();i++){String component=items.getJSONObject(i).getJSONObject("id").getString("component");if(component.startsWith("dev.inkthrum.catalogfixture/")){count++;actual.add(component);}}
        check("Q01 all 800 installed launcher components enter the native drawer",count==800&&actual.equals(expected));
        ListView list=(ListView)field("list");int visited=0;
        for(int i=0;i<items.length();i++){
            JSONObject item=items.getJSONObject(i);if(!item.getJSONObject("id").getString("component").startsWith("dev.inkthrum.catalogfixture/"))continue;
            final int position=i;main(()->list.setSelection(position));
            long end=SystemClock.uptimeMillis()+2000;boolean visible=false;
            do{SystemClock.sleep(20);waitForIdleSync();View view=list.getChildAt(position-list.getFirstVisiblePosition());Rect area=new Rect();if(view instanceof TextView&&view.getGlobalVisibleRect(area)&&area.height()>0&&((TextView)view).getText().toString().equals(item.getString("label"))&&("Open "+item.getString("label")).contentEquals(view.getContentDescription())){visible=true;break;}}while(SystemClock.uptimeMillis()<end);
            if(!visible)throw new AssertionError("Unreachable drawer row "+item.getString("label"));
            android.view.accessibility.AccessibilityNodeInfo accessible=node("Open "+item.getString("label"));Rect target=new Rect();accessible.getBoundsInScreen(target);int minimum=Math.round(48*getTargetContext().getResources().getDisplayMetrics().density);
            if(!accessible.isVisibleToUser()||!accessible.isEnabled()||(accessible.getActions()&android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)==0||target.height()<minimum||target.width()<minimum)throw new AssertionError("Inaccessible drawer action "+item.getString("label"));visited++;
        }
        check("Q01 every one of 800 rows can be brought onscreen with its accessible launch label",visited==800);
        main(()->list.setSelection(0));SystemClock.sleep(150);int before=list.getFirstVisiblePosition();Rect bounds=new Rect();list.getGlobalVisibleRect(bounds);swipe(bounds.centerX(),bounds.bottom-12,bounds.centerX(),bounds.top+12);SystemClock.sleep(300);
        check("Q01 a native drawer swipe scrolls the large installed catalog",list.getFirstVisiblePosition()>before);
        for(int n:new int[]{0,399,799}){String label=String.format(java.util.Locale.ROOT,"Catalog item %03d",n);search(label);node("Open "+label);check("Q01 exact search ranks installed entry "+n,rows().getJSONObject(0).getString("label").equals(label));home();tap("All apps");JSONArray drawer=rows();int index=-1;for(int i=0;i<drawer.length();i++)if(drawer.getJSONObject(i).getString("label").equals(label))index=i;if(index<0)throw new AssertionError("Missing drawer target");final int target=index;final ListView current=(ListView)field("list");main(()->current.setSelection(target));SystemClock.sleep(100);tap("Open "+label);node("Catalog fixture launched: dev.inkthrum.catalogfixture.Item"+String.format(java.util.Locale.ROOT,"%03d",n));check("Q01 selected drawer entry launches exact component "+n);home();}
        search("zzzzzzzzzzzzzzzzzz");check("Q01 empty search remains usable after large-catalog launches",rows().length()==0);home();tap("All apps");check("Q01 drawer recovery retains the complete installed catalog",rows().length()==items.length());
    }
    private void changes()throws Exception{
        search("Catalog change");check("Q02 absent app initially has no result",row("Catalog change old")==null);
        check("Q02 fixture installs while Home remains open",shell("pm install -r /data/local/tmp/inkthrum-change-old.apk").contains("Success"));awaitRow("Catalog change old",true);node("Open Catalog change old");check("Q02 package-added callback updates visible search");
        JSONObject old=row("Catalog change old");long launches=state().getLong("launches");
        shell("pm disable-user --user 0 dev.inkthrum.changefixture");awaitRow("Catalog change old",false);awaitVisible("Catalog change old",false);check("Q02 disabling app removes its visible result");
        launchOld(old);check("Q02 disabled stale selection fails gracefully without training",state().getLong("launches")==launches&&((TextView)field("message")).getText().toString().contains("unavailable"));
        shell("pm enable --user 0 dev.inkthrum.changefixture");awaitRow("Catalog change old",true);awaitVisible("Catalog change old",true);check("Q02 enabling app restores its result live");
        check("Q02 signed replacement installs while Home remains open",shell("pm install -r /data/local/tmp/inkthrum-change-new.apk").contains("Success"));awaitRow("Catalog change new",true);awaitRow("Catalog change old",false);awaitVisible("Catalog change old",false);node("Open Catalog change new");check("Q02 replacement updates the installed label without stale duplicate");
        JSONObject replaced=row("Catalog change new");check("Q02 removal succeeds while Home remains open",shell("pm uninstall dev.inkthrum.changefixture").contains("Success"));awaitRow("Catalog change new",false);awaitVisible("Catalog change new",false);check("Q02 package removal clears visible results");
        launchOld(replaced);check("Q02 removed stale selection fails gracefully without training",state().getLong("launches")==launches&&((TextView)field("message")).getText().toString().contains("unavailable"));
        search("Clock");tap("Open Clock");check("Q02 unrelated app still launches",java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*com\\.android\\.deskclock/\\.DeskClock").matcher(shell("dumpsys activity activities")).find());
    }
    @Override public void onStart(){Bundle result=new Bundle();try{home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));tap("Skip");if(changes)changes();else large();result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);}catch(Throwable error){result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}}
}
