package dev.inkthrum;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;

/** Native AppWidgetHost and system picker/configuration adapter. */
final class WidgetAccess {
    private final HomeActivity home;
    private final AppWidgetHost host;
    private final AppWidgetManager manager;
    private Dialog page;
    private boolean listening;
    // Android may return no Intent at all. Bind each launch (including
    // configuration) to a distinct request code before accepting its result.
    private int nextRequest = 10, activeRequest;
    private LinearLayout content;
    WidgetAccess(HomeActivity home,android.os.Bundle saved){
        this.home=home;host=new AppWidgetHost(home,0x494e);manager=home.getSystemService(AppWidgetManager.class);
        if(saved!=null){
            nextRequest=saved.getInt("next_widget_request",10);
            activeRequest=saved.getInt("widget_request");
        }
        if(saved!=null && saved.containsKey("pending_widget")){
            try{
                JSONObject restored=home.event("widget_restore","pending",new JSONArray(saved.getString("pending_widget")),
                    "owned",new JSONArray(host.getAppWidgetIds()));
                if(restored.has("message"))home.notice(restored.optString("message"));
            }catch(JSONException invalid){home.notice("The pending widget could not be restored. Add it again.");}
        }
        JSONObject state=home.event("widgets");
        if(state.optBoolean("can_reconcile")){
            Set<Integer> retained=new HashSet<>();JSONArray values=state.optJSONArray("widgets");
            if(values!=null)for(int i=0;i<values.length();i++)retained.add(values.optJSONObject(i).optInt("id"));
            retained.add(state.optInt("pending",-1));
            for(int id:host.getAppWidgetIds())if(!retained.contains(id))host.deleteAppWidgetId(id);
        }
    }
    void save(android.os.Bundle out){
        out.putInt("next_widget_request",nextRequest);
        out.putInt("widget_request",activeRequest);
        JSONArray pending=home.event("widgets").optJSONArray("pending_state");
        if(pending!=null)out.putString("pending_widget",pending.toString());
    }
    void start(){if(!listening && activeRequest==0){host.startListening();listening=true;}}
    void stop(){
        if(!listening)return;
        try{host.stopListening();}catch(RuntimeException unavailable){home.notice("Widget updates are temporarily unavailable. App search still works.");}
        finally{listening=false;}
    }
    private int dp(float n){return Math.round(n*home.getResources().getDisplayMetrics().density);}
    private void error(String text){new ChoiceDialog(home).setTitle("Widget action").setMessage(text).setPositiveButton("Close",null).show();}
    void open(){
        if(page!=null)page.dismiss();
        page=new Dialog(home);home.track(page);page.requestWindowFeature(Window.FEATURE_NO_TITLE);
        LinearLayout root=new LinearLayout(home);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(12),dp(12),dp(12),dp(12));
        root.setBackgroundColor(home.background);
        LinearLayout toolbar=new LinearLayout(home);toolbar.setGravity(Gravity.CENTER_VERTICAL);
        toolbar.addView(home.text("Widgets",24),new LinearLayout.LayoutParams(0,-2,1));
        toolbar.addView(home.button("Close widgets",v->page.dismiss()));root.addView(toolbar);
        ScrollView scroll=new ScrollView(home);
        scroll.setScrollbarFadingEnabled(false);
        scroll.setVerticalScrollbarThumbDrawable(new android.graphics.drawable.ColorDrawable(home.accent));
        scroll.setScrollBarSize(dp(2));
        scroll.setPadding(0,0,dp(4),0);
        content=new LinearLayout(home);content.setOrientation(LinearLayout.VERTICAL);scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        page.setContentView(root);page.show();android.graphics.drawable.GradientDrawable shape=new android.graphics.drawable.GradientDrawable();shape.setColor(home.background);shape.setCornerRadius(dp(20));root.setBackground(shape);root.setClipToOutline(true);
        page.getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        page.getWindow().setLayout(Math.min(dp(560),home.getResources().getDisplayMetrics().widthPixels-dp(32)),Math.min(dp(640),home.getResources().getDisplayMetrics().heightPixels-dp(96)));render();
    }
    void abandon(){
        activeRequest=0;
        JSONArray pending=home.event("widgets").optJSONArray("pending_state");
        if(pending!=null){
            JSONObject discard=finish(pending.optInt(0),pending.optBoolean(1),false,false);
            if("discard".equals(discard.optString("widget_effect")))host.deleteAppWidgetId(discard.optInt("id"));
        }
    }
    private JSONObject finish(int id,boolean configuration,boolean accepted,boolean needsConfiguration){
        return home.event("widget_result","id",id,"configuration",configuration,
            "accepted",accepted,"needs_configuration",needsConfiguration);
    }
    private void add(){
        abandon(); // A new explicit choice supersedes any lost external result.
        stop(); // API30 cannot stop an active host with a newly allocated, unbound provider.
        int id=host.allocateAppWidgetId();JSONObject result=home.event("widget_begin","id",id);
        if(!result.has("widget_effect")){host.deleteAppWidgetId(id);start();error(result.optString("message"));return;}
        page.dismiss();handle(result);
    }
    private void handle(JSONObject result){
        int id=result.optInt("id");String effect=result.optString("widget_effect");
        if(effect.equals("pick") || effect.equals("configure")){
            activeRequest=nextRequest++;
            if(nextRequest>65535)nextRequest=10;
            try{
                if(effect.equals("pick"))home.startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_PICK)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id),activeRequest);
                else host.startAppWidgetConfigureActivityForResult(home,id,0,activeRequest,null);
            }catch(RuntimeException unavailable){
                activeRequest=0;
                handle(finish(id,effect.equals("configure"),false,false));
                start();
                error("This widget cannot be opened. Try another widget.");
            }
        }else if(effect.equals("added") || effect.equals("discard")){
            if(effect.equals("discard"))host.deleteAppWidgetId(id);
            open();
        }
        if(result.has("message"))error(result.optString("message"));
    }
    void result(int request,int result,Intent data){
        if(request!=activeRequest || activeRequest==0)return;
        activeRequest=0;
        JSONArray pending=home.event("widgets").optJSONArray("pending_state");
        if(pending==null)return;
        int id=pending.optInt(0);
        // A canceled picker can return INVALID_APPWIDGET_ID. Release the
        // allocated ID, never the one supplied by the external activity.
        boolean matches=data==null || data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)==id;
        AppWidgetProviderInfo info=result==Activity.RESULT_OK && matches ? manager.getAppWidgetInfo(id) : null;
        handle(finish(id,pending.optBoolean(1),info!=null,info!=null&&info.configure!=null));
    }
    private void render(){
        content.removeAllViews();JSONArray widgets=home.event("widgets").optJSONArray("widgets");if(widgets==null)return;
        page.getWindow().setLayout(Math.min(dp(560),home.getResources().getDisplayMetrics().widthPixels-dp(32)),Math.min(dp(widgets.length()==0?360:640),home.getResources().getDisplayMetrics().heightPixels-dp(96)));
        if(widgets.length()==0){
            TextView empty=home.text("A little more at a glance",24);empty.setGravity(Gravity.CENTER);empty.setPadding(dp(24),dp(32),dp(24),dp(16));content.addView(empty);
            TextView help=home.text("A clock, a calendar, your next reminder.\nChoose a widget to make this space yours.",16);help.setGravity(Gravity.CENTER);help.setPadding(dp(24),0,dp(24),dp(32));content.addView(help);
        }
        Button add=home.button("Add widget",v->add());
        android.graphics.drawable.GradientDrawable fill=new android.graphics.drawable.GradientDrawable();fill.setColor(add.getCurrentTextColor());fill.setCornerRadius(dp(24));add.setBackground(fill);add.setTextColor(home.background);
        LinearLayout.LayoutParams addSize=new LinearLayout.LayoutParams(-1,-2);addSize.setMargins(dp(24),0,dp(24),dp(16));content.addView(add,addSize);
        int width=Math.min(dp(560),home.getResources().getDisplayMetrics().widthPixels-dp(32))-dp(28);
        for(int i=0;i<widgets.length();i++){
            JSONObject widget=widgets.optJSONObject(i);int id=widget.optInt("id"),position=i;
            AppWidgetProviderInfo info=manager.getAppWidgetInfo(id);
            LinearLayout card=new LinearLayout(home);card.setOrientation(LinearLayout.VERTICAL);
            Button manage=home.button("Manage widget "+(i+1)+(info==null?" · Unavailable":" · "+info.loadLabel(home.getPackageManager())),v->manage(widget,position,widgets.length()));
            manage.setContentDescription("Manage widget "+(i+1));card.addView(manage);
            if(info==null)card.addView(home.text("Widget provider unavailable. You can remove this widget.",16));
            else{
                AppWidgetHostView view=host.createView(home,id,info);view.setAppWidget(id,info);
                int w=Math.min(width,Math.max(widget.optInt("width")==1?width/2:width,info.minResizeWidth));
                int h=Math.max(dp(widget.optInt("height")),info.minResizeHeight);
                int widthDp=Math.round(w/home.getResources().getDisplayMetrics().density),heightDp=Math.round(h/home.getResources().getDisplayMetrics().density);
                view.updateAppWidgetSize(new android.os.Bundle(),widthDp,heightDp,widthDp,heightDp);
                // Transparent RemoteViews often use white marks intended for wallpaper.
                android.graphics.drawable.GradientDrawable backdrop = new android.graphics.drawable.GradientDrawable();
                backdrop.setCornerRadius(dp(16));
                backdrop.setColor(widget.optBoolean("light_background") ? 0xfff7f4ec : 0xff18201e);
                view.setBackground(backdrop);
                if (widget.optBoolean("high_contrast")) boostContrast(view);
                view.setTag(id);card.addView(view,new LinearLayout.LayoutParams(w,h));
            }
            content.addView(card,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    // Some providers paint pale text into an opaque image. Keep this optional
    // per widget because stretching the highlights also clips photo detail.
    private static void boostContrast(AppWidgetHostView view) {
        android.graphics.Paint paint = new android.graphics.Paint();
        paint.setColorFilter(new android.graphics.ColorMatrixColorFilter(new float[]{
            3,0,0,0,-450,
            0,3,0,0,-450,
            0,0,3,0,-450,
            0,0,0,1,0
        }));
        view.setLayerType(android.view.View.LAYER_TYPE_HARDWARE, paint);
    }
    private void apply(JSONObject change,int remove){
        JSONObject result=home.event("preference","change",change);
        if(result.has("message")){error(result.optString("message"));return;}
        if(remove>0)host.deleteAppWidgetId(remove);render();
    }
    private void manage(JSONObject widget,int position,int count){
        int id=widget.optInt("id");
        boolean light = widget.optBoolean("light_background");
        boolean boosted = widget.optBoolean("high_contrast");
        String contrast = boosted ? "Restore original contrast" : "Boost contrast for pale text";
        String background = light ? "Use dark background" : "Use light background";
        ArrayList<String> choices=new ArrayList<>();choices.add("Resize");choices.add(background);choices.add(contrast);if(position>0)choices.add("Move up");if(position+1<count)choices.add("Move down");choices.add("Remove");
        new ChoiceDialog(home).setTitle("Widget "+(position+1)).setItems(choices.toArray(new String[0]),(d,n)->{
            String choice=choices.get(n);
            if(choice.equals("Resize")){
                JSONArray sizes=home.event("widgets").optJSONArray("sizes");String[] labels=new String[sizes.length()];
                for(int i=0;i<labels.length;i++)labels[i]=sizes.optJSONObject(i).optString("label");
                new ChoiceDialog(home).setTitle("Widget size").setItems(labels,(s,index)->apply(home.object("op","resize_widget","id",id,"size",sizes.optJSONObject(index).optString("id")),0)).setNegativeButton("Cancel",null).show();
            } else if (choice.equals(contrast)) {
                apply(home.object("op","widget_contrast","id",id,"enabled",!boosted),0);
            } else if (choice.equals(background)) {
                apply(home.object("op","widget_background","id",id,"light",!light),0);
            }else if(choice.equals("Remove"))apply(home.object("op","remove_widget","id",id),id);
            else apply(home.object("op","move_widget","id",id,"direction",choice.equals("Move up")?-1:1),0);
        }).setNegativeButton("Cancel",null).show();
    }
}
