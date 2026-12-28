package dev.inkthrum.tests;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.EditText;
import android.graphics.Rect;
import org.json.JSONObject;
import java.lang.reflect.Method;

public class DesignTests extends PreferenceTests {
    private JSONObject core(JSONObject request)throws Exception{
        final String[] value={null};main(()->{Method method=home.getClass().getDeclaredMethod("call",String.class);method.setAccessible(true);value[0]=(String)method.invoke(null,request.toString());});return new JSONObject(value[0]);
    }
    private JSONObject core(String action)throws Exception{return core(new JSONObject().put("action",action));}
    private void show(JSONObject value)throws Exception{main(()->{Method method=home.getClass().getDeclaredMethod("show",JSONObject.class);method.setAccessible(true);method.invoke(home,value);});}
    @Override public void onStart(){
        Bundle result=new Bundle();
        try{
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if(find(getUiAutomation().getRootInActiveWindow(),"Skip")!=null)tap("Skip");
            check("P06 disabled weather occupies no space",((View)field("weatherHeader")).getVisibility()==View.GONE);
            check("P06 idle home has no redundant heading",!((View)field("message")).isShown());
            Rect list=new Rect(),talk=new Rect();((View)field("list")).getGlobalVisibleRect(list);node("Hold to talk. Speak an app name and release.").getBoundsInScreen(talk);
            check("P06 hold-to-talk sits below app results",list.width()>0 && list.height()>0 && talk.width()>0 && talk.height()>0 && talk.top>=list.bottom);
            JSONObject press=core(new JSONObject().put("action","press").put("permission",true).put("on_device",true));core("release");
            show(core(new JSONObject().put("action","speech").put("session",press.getLong("session")).put("alternatives",new org.json.JSONArray().put("open clock"))));
            TextView heard=(TextView)field("inkQuery");Rect heardBounds=new Rect();
            check("P06 speech displays what was heard",heard.isShown() && heard.getGlobalVisibleRect(heardBounds) && heardBounds.height()>=heard.getHeight() && heard.getText().toString().equals("open clock") && node(heard.getText().toString()).isVisibleToUser());
            check("P06 speech has a visible Home action",((View)field("homeButton")).isShown());
            android.os.SystemClock.sleep(1000);getUiAutomation().waitForIdle(300,5000);
            shell("screencap -p "+getTargetContext().getExternalFilesDir(null)+"/design-speech.png");
            tap("Home suggestions");check("P06 Home leaves speech results",!((View)field("queryBar")).isShown());
            tap("Type an app name");main(()->((EditText)field("query")).setText("clock"));
            check("P06 typing hides the voice bar",!((View)field("voiceBar")).isShown());
            node("Open Clock");tap("Done");
            checkEventually("P06 closing keyboard restores hold-to-talk",()->((View)field("voiceBar")).isShown());
            press=core(new JSONObject().put("action","press").put("permission",true).put("on_device",true));core("release");
            show(core(new JSONObject().put("action","speech").put("session",press.getLong("session")).put("alternatives",new org.json.JSONArray().put("open clock"))));
            tap("Edit");check("P06 speech editing preserves the recognized phrase",((EditText)field("query")).getText().toString().equals("open clock"));
            result.putString("checks",checks.toString());finish(-1,result);
        }catch(Throwable error){result.putString("checks",checks.toString());result.putString("failure",error.toString());finish(0,result);}
    }
}
