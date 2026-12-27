package dev.inkthrum.tests;

import android.app.Activity;
import android.appwidget.*;
import android.content.*;
import android.os.*;
import android.view.View;
import android.view.ViewGroup;
import org.json.*;
import java.lang.reflect.*;

/** Real work provider and post-picker configuration; the picker is bypassed explicitly. */
public class ManagedWidgetTests extends PreferenceTests {
    private int workId;
    private UserHandle work;
    private Object access;
    private AppWidgetHost host;
    private AppWidgetManager manager;
    @Override public void onCreate(Bundle args){workId=Integer.parseInt(args.getString("profile"));super.onCreate(args);}
    private Object member(Object object,String name)throws Exception {Field f=object.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(object);}
    private JSONObject request(JSONObject value)throws Exception {
        final String[] response={null};main(()->{Method m=home.getClass().getDeclaredMethod("call",String.class);m.setAccessible(true);response[0]=(String)m.invoke(null,value.toString());});return new JSONObject(response[0]);
    }
    private JSONObject widgets()throws Exception{return request(new JSONObject().put("action","widgets"));}
    private int begin()throws Exception {
        final int[] id={-1};main(()->{Method stop=access.getClass().getDeclaredMethod("stop");stop.setAccessible(true);stop.invoke(access);id[0]=host.allocateAppWidgetId();});
        JSONObject result=request(new JSONObject().put("action","widget_begin").put("id",id[0]));
        if(!"pick".equals(result.optString("widget_effect")))throw new AssertionError("Widget add was not admitted");
        getUiAutomation().adoptShellPermissionIdentity("android.permission.BIND_APPWIDGET");
        try {if(!manager.bindAppWidgetIdIfAllowed(id[0],work,new ComponentName("dev.inkthrum.tests","dev.inkthrum.tests.WidgetFixture"),null))throw new AssertionError("Work widget bind rejected");}
        finally {getUiAutomation().dropShellPermissionIdentity();}
        AppWidgetProviderInfo provider=manager.getAppWidgetInfo(id[0]);
        if(provider==null || !work.equals(provider.getProfile()))throw new AssertionError("Widget bound to wrong profile");
        main(()->{Method receive=access.getClass().getDeclaredMethod("result",int.class,int.class,Intent.class);receive.setAccessible(true);
            receive.invoke(access,10,Activity.RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id[0]));});
        node("Save widget");return id[0];
    }
    private boolean workConfiguration()throws Exception {
        return java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*u"+workId+" dev\\.inkthrum\\.tests/\\.WidgetConfig")
            .matcher(shell("dumpsys activity activities")).find();
    }
    private AppWidgetHostView findHost(View root,int id){
        if(root instanceof AppWidgetHostView && ((AppWidgetHostView)root).getAppWidgetId()==id)return (AppWidgetHostView)root;
        if(root instanceof ViewGroup)for(int i=0;i<((ViewGroup)root).getChildCount();i++){AppWidgetHostView found=findHost(((ViewGroup)root).getChildAt(i),id);if(found!=null)return found;}
        return null;
    }
    @Override public void onStart(){Bundle result=new Bundle();try{
        UserManager users=getTargetContext().getSystemService(UserManager.class);
        for(UserHandle profile:users.getUserProfiles())if(!profile.equals(android.os.Process.myUserHandle()))work=profile;
        if(work==null || users.getUserProfiles().size()!=2)throw new AssertionError("Expected one managed profile");
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));tap("Skip");
        access=field("widgetAccess");host=(AppWidgetHost)member(access,"host");manager=AppWidgetManager.getInstance(getTargetContext());
        check("H12 allowed work widget is exposed by Android",manager.getInstalledProvidersForProfile(work).stream().anyMatch(p->p.provider.equals(new ComponentName("dev.inkthrum.tests","dev.inkthrum.tests.WidgetFixture"))));
        int canceled=begin();result.putString("configuration_activity",shell("dumpsys activity activities"));
        check("H12 work widget configuration opens in its provider user",workConfiguration());
        tap("Cancel widget");node("Add widget");
        check("H12 canceled work widget removes pending state and native binding",widgets().getJSONArray("widgets").length()==0 && widgets().isNull("pending") && manager.getAppWidgetInfo(canceled)==null);
        tap("Close widgets");int saved=begin();check("H12 repeated work configuration retains its provider user",workConfiguration());
        tap("Save widget");node("Configured widget "+saved);node("Add widget");
        JSONArray values=widgets().getJSONArray("widgets");
        AppWidgetHostView view=findHost((View)member(access,"content"),saved);
        check("H12 accepted work widget commits the exact host identity",values.length()==1 && values.getJSONObject(0).getInt("id")==saved && widgets().isNull("pending"));
        android.widget.TextView text=view==null?null:view.findViewById(android.R.id.text1);
        android.view.accessibility.AccessibilityNodeInfo rendered=node("Saved widget "+saved);
        android.graphics.Rect bounds=new android.graphics.Rect(),hostBounds=new android.graphics.Rect();
        if(view!=null && text!=null)result.putString("render_observation",new JSONObject()
            .put("host_visible",view.getGlobalVisibleRect(hostBounds)).put("host_bounds",hostBounds.toShortString())
            .put("text_visible",text.getGlobalVisibleRect(bounds)).put("text_bounds",bounds.toShortString())
            .put("shown",text.isShown()).put("focused",view.hasWindowFocus())
            .put("text",text.getText()).put("description",text.getContentDescription())
            .put("profile_matches",work.equals(view.getAppWidgetInfo().getProfile())).toString());
        check("H12 work RemoteViews render in the personal host",view!=null && work.equals(view.getAppWidgetInfo().getProfile())
            && view.getGlobalVisibleRect(hostBounds) && !hostBounds.isEmpty()
            && text!=null && text.isShown() && ("Configured widget "+saved).contentEquals(text.getText())
            && rendered.isVisibleToUser() && ("Configured widget "+saved).contentEquals(rendered.getText())
            && ("Saved widget "+saved).contentEquals(text.getContentDescription())
            && text.getGlobalVisibleRect(bounds) && !bounds.isEmpty() && hostBounds.contains(bounds));
        tap("Manage widget 1");tap("Remove");
        check("H12 work widget removal deletes preference and binding",widgets().getJSONArray("widgets").length()==0 && manager.getAppWidgetInfo(saved)==null);
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));}
        result.putString("checks",checks.toString());finish(result.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
}
