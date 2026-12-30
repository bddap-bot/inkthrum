package dev.inkthrum.tests;

import android.app.*;
import android.content.*;
import android.graphics.Rect;
import android.os.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.lang.reflect.Method;

public class HandwritingTests extends PreferenceTests {
    @Override protected void home() {
        try {
            main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            SystemClock.sleep(150);
            node("Draw on the list to find an app");
        } catch(Exception error) { throw new RuntimeException(error); }
    }
    private void draw(JSONArray strokes)throws Exception {
        Rect area=new Rect();((View)field("ink")).getGlobalVisibleRect(area);
        double minX=Double.POSITIVE_INFINITY,minY=minX,maxX=-minX,maxY=-minX;
        for(int s=0;s<strokes.length();s++)for(int p=0;p<strokes.getJSONArray(s).length();p++){
            JSONObject q=strokes.getJSONArray(s).getJSONObject(p);double x=q.getDouble("x"),y=q.getDouble("y");minX=Math.min(minX,x);minY=Math.min(minY,y);maxX=Math.max(maxX,x);maxY=Math.max(maxY,y);
        }
        float density=getTargetContext().getResources().getDisplayMetrics().density;
        double span=Math.min(160*density,Math.min(area.width()-80*density,area.height()-24*density));
        double scale=span/Math.max(maxX-minX,maxY-minY);
        for(int s=0;s<strokes.length();s++){
            JSONArray points=strokes.getJSONArray(s);
            if(points.length()==0)continue;
            float[] xs=new float[points.length()],ys=new float[points.length()];
            for(int p=0;p<points.length();p++){
                JSONObject q=points.getJSONObject(p);
                xs[p]=(float)(area.left+40*density+(q.getDouble("x")-minX)*scale);
                ys[p]=(float)(area.top+12*density+(q.getDouble("y")-minY)*scale);
            }
            long down=SystemClock.uptimeMillis();
            MotionEvent first=MotionEvent.obtain(down,down,MotionEvent.ACTION_DOWN,xs[0],ys[0],0);first.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            if(!getUiAutomation().injectInputEvent(first,true))throw new AssertionError("Recorded down rejected");first.recycle();
            for(int begin=1;begin<points.length();begin+=16){
                long now=SystemClock.uptimeMillis();MotionEvent move=MotionEvent.obtain(down,now,MotionEvent.ACTION_MOVE,xs[begin],ys[begin],0);
                for(int p=begin+1;p<Math.min(begin+16,points.length());p++)move.addBatch(now,xs[p],ys[p],1,1,0);
                move.setSource(InputDevice.SOURCE_TOUCHSCREEN);if(!getUiAutomation().injectInputEvent(move,true))throw new AssertionError("Recorded move rejected");move.recycle();SystemClock.sleep(8);
            }
            int last=points.length()-1;MotionEvent up=MotionEvent.obtain(down,SystemClock.uptimeMillis(),MotionEvent.ACTION_UP,xs[last],ys[last],0);up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            if(!getUiAutomation().injectInputEvent(up,true))throw new AssertionError("Recorded up rejected");up.recycle();SystemClock.sleep(30);
        }
        SystemClock.sleep(850);waitForIdleSync();
    }
    private String alternatives(LinearLayout views)throws Exception {
        JSONArray values=new JSONArray();
        for(int i=0;i<views.getChildCount();i++){
            TextView view=(TextView)views.getChildAt(i);
            values.put(new JSONObject().put("text",view.getText().toString()).put("description",String.valueOf(view.getContentDescription())));
        }
        return values.toString();
    }
    public void onStart() {
        Bundle result=new Bundle();JSONArray observations=new JSONArray();
        try {
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();tap("Skip");
            JSONArray samples=new JSONArray(shell("cat /data/local/tmp/inkthrum-heldout.json"));
            check("H03 native replay has 40 preselected held-out uppercase/lowercase samples",samples.length()==40);
            for(int n=0;n<samples.length();n++){
                home();JSONObject sample=samples.getJSONObject(n);draw(sample.getJSONArray("strokes"));
                String query=((EditText)field("query")).getText().toString();
                check("H03 recorded sample "+sample.getString("id")+" appends exactly one letter",query.length()==1);
                JSONArray rows=(JSONArray)field("rows");LinearLayout alternatives=(LinearLayout)field("letters");
                int count=alternatives.getChildCount();String before=rows.toString(),beforeAlternatives=alternatives(alternatives);
                main(()->{Method refresh=home.getClass().getDeclaredMethod("refresh");refresh.setAccessible(true);refresh.invoke(home);});
                check("H03 recorded sample "+sample.getString("id")+" keeps alternatives and rows on refresh",beforeAlternatives.equals(alternatives(alternatives))&&before.equals(field("rows").toString()));
                AbsListView list=(AbsListView)field("list");Rect listRect=new Rect();list.getGlobalVisibleRect(listRect);int fullyVisible=0;
                for(int i=0;i<list.getChildCount();i++){View row=list.getChildAt(i);int[] at=new int[2];row.getLocationOnScreen(at);if(at[1]>=listRect.top&&at[1]+row.getHeight()<=listRect.bottom)fullyVisible++;}
                observations.put(new JSONObject().put("id",sample.getString("id")).put("label",sample.getString("label")).put("query",query).put("correct_top1",query.equalsIgnoreCase(sample.getString("label"))).put("rows",rows.length()).put("fully_visible_rows",fullyVisible));
                TextView prompt=(TextView)field("writingPrompt");
                check("H03 query shows continuation guidance for "+sample.getString("id"),prompt.isShown() && prompt.getText().toString().equals(
                        count > 0 && rows.length() > 0 ? "Other readings included · swipe left to erase" : "Draw to add · swipe left to erase"));
                if(n==0){
                    check("H03 correction is visibly offered",count>0);
                    String description=alternatives.getChildAt(0).getContentDescription().toString();tap(description);
                    check("H03 explicit correction changes the final letter",((EditText)field("query")).getText().toString().equalsIgnoreCase(description.substring(description.length()-1)));
                }
            }
            home();Rect area=new Rect();((View)field("ink")).getGlobalVisibleRect(area);
            touch(MotionEvent.ACTION_DOWN,area.centerX(),area.bottom-8);touch(MotionEvent.ACTION_UP,area.centerX(),area.bottom-8);SystemClock.sleep(600);
            check("H03 a tap never appends a letter",((EditText)field("query")).length()==0);
            swipe(area.centerX(),area.top+8,area.centerX(),area.bottom-8);SystemClock.sleep(850);
            LinearLayout choices=(LinearLayout)field("letters");
            check("A stem has a correction",choices.getChildCount()>0);
            for(View start:new View[]{choices.getChildAt(0),(View)field("inkQuery"),(View)field("ink")}){
                Rect bounds=new Rect();start.getGlobalVisibleRect(bounds);
                int before=((EditText)field("query")).length();
                swipe(bounds.centerX(),bounds.centerY(),bounds.centerX(),area.bottom-8);SystemClock.sleep(850);
                check("Drawing adds regardless of start height "+before,((EditText)field("query")).length()==before+1);
            }
            result.putString("checks",checks.toString());result.putString("observations",observations.toString());finish(Activity.RESULT_OK,result);
        }catch(Throwable error){result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("observations",observations.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}
    }
}
