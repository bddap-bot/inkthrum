package dev.inkthrum.tests;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.os.*;
import android.view.*;
import org.json.*;

public class WidgetTests extends PreferenceTests {
    private boolean restore;
    public void onCreate(Bundle args){restore="true".equals(args.getString("restore"));super.onCreate(args);}
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(300);}catch(Exception e){throw new RuntimeException(e);}}
    private JSONObject widgets()throws Exception{
        final String[] out={null};main(()->{java.lang.reflect.Method m=home.getClass().getDeclaredMethod("call",String.class);m.setAccessible(true);out[0]=(String)m.invoke(null,"{\"action\":\"widgets\"}");});return new JSONObject(out[0]);
    }
    private void add(boolean save)throws Exception{
        tap("Add widget");tapListChoice("Inkthrum widget");
        SystemClock.sleep(300);
        if(find(getUiAutomation().getRootInActiveWindow(),"Create")!=null)tap("Create");
        if(find(getUiAutomation().getRootInActiveWindow(),"Allow")!=null)tap("Allow");
        node("Save widget");
        if(save)tap("Save widget");else tap("Cancel widget");
        node("Add widget");
    }
    private AppWidgetHostView hostView(int id)throws Exception{
        java.lang.reflect.Field access=home.getClass().getDeclaredField("widgetAccess");access.setAccessible(true);Object bridge=access.get(home);
        java.lang.reflect.Field content=bridge.getClass().getDeclaredField("content");content.setAccessible(true);
        return findHost((View)content.get(bridge),id);
    }
    private AppWidgetHostView findHost(View root,int id){if(root instanceof AppWidgetHostView && ((AppWidgetHostView)root).getAppWidgetId()==id)return (AppWidgetHostView)root;if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++){AppWidgetHostView found=findHost(group.getChildAt(i),id);if(found!=null)return found;}}return null;}
    public void onStart(){Bundle result=new Bundle();try{
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
        if(!restore)tap("Skip");else node("Draw on the list to find an app");
        tap("Widgets");
        if(restore){
            JSONArray saved=widgets().getJSONArray("widgets");check("H12 configured widgets survive process death",saved.length()==2);
            int first=saved.getJSONObject(0).getInt("id"),second=saved.getJSONObject(1).getInt("id");
            node("Configured widget "+first);check("H12 restored host view uses saved widget identity",hostView(first)!=null && hostView(second)!=null);
            check("H12 saved size survives restart",saved.getJSONObject(1).getInt("height")==320);
            tap("Manage widget 2");tap("Remove");
            check("H12 removal deletes preference and Android host binding",widgets().getJSONArray("widgets").length()==1 && AppWidgetManager.getInstance(getTargetContext()).getAppWidgetInfo(second)==null);
        }else{
            node("A little more at a glance");check("H12 widget page is reachable through visible native control");
            add(false);check("H12 canceled configuration stores no widget",widgets().getJSONArray("widgets").length()==0);
            add(true);JSONArray saved=widgets().getJSONArray("widgets");int first=saved.getJSONObject(0).getInt("id");
            node("Configured widget "+first);check("H12 standard picker and configuration produce a real host view",hostView(first)!=null);
            add(true);check("H12 another standard widget can be added",widgets().getJSONArray("widgets").length()==2);
            tap("Manage widget 1");tap("Resize");tap("Tall");
            check("H12 resize changes Rust preference and native height",widgets().getJSONArray("widgets").getJSONObject(0).getInt("height")==320 && hostView(first).getLayoutParams().height>=Math.round(320*home.getResources().getDisplayMetrics().density));
            tap("Manage widget 1");tap("Move down");
            check("H12 move changes widget order",widgets().getJSONArray("widgets").getJSONObject(1).getInt("id")==first);
            tap("Close widgets");android.graphics.Rect area=new android.graphics.Rect();((View)field("ink")).getGlobalVisibleRect(area);
            if (home.getWindow().getDecorView().getRootWindowInsets()
                    .getInsets(android.view.WindowInsets.Type.systemGestures()).left > 0) {
                // The lower edge is excluded from Android Back when running under instrumentation.
                node("Widgets").getBoundsInScreen(area);
                swipe(1,area.centerY(),200,area.centerY());
            } else swipe(area.left+4,area.centerY(),area.left+160,area.centerY());
            node("Add widget");check("H12 left edge opens widget page");tap("Close widgets");
        }
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}}
}
