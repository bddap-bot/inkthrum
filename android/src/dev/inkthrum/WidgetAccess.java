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
    private LinearLayout content;
    WidgetAccess(HomeActivity home,android.os.Bundle saved){
        this.home=home;host=new AppWidgetHost(home,0x494e);manager=home.getSystemService(AppWidgetManager.class);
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
        JSONArray pending=home.event("widgets").optJSONArray("pending_state");
        if(pending!=null)out.putString("pending_widget",pending.toString());
    }
    void start(){if(!listening){host.startListening();listening=true;}}
    void stop(){
        if(!listening)return;
        try{host.stopListening();}catch(RuntimeException unavailable){home.notice("Widget updates are temporarily unavailable. App search still works.");}
        finally{listening=false;}
    }
    private int dp(float n){return Math.round(n*home.getResources().getDisplayMetrics().density);}
    private void error(String text){new AlertDialog.Builder(home).setTitle("Widget action").setMessage(text).setPositiveButton("Close",null).show();}
    void open(){
        if(page!=null)page.dismiss();
        page=new Dialog(home);page.setTitle("Widgets");
        LinearLayout root=new LinearLayout(home);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(12),dp(12),dp(12),dp(12));
        root.addView(home.button("Add widget",v->add()));
        ScrollView scroll=new ScrollView(home);content=new LinearLayout(home);content.setOrientation(LinearLayout.VERTICAL);scroll.addView(content);
        root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));root.addView(home.button("Close widgets",v->page.dismiss()));
        page.setContentView(root);page.show();page.getWindow().setLayout(-1,-1);render();
    }
    private void add(){
        stop(); // API30 cannot stop an active host with a newly allocated, unbound provider.
        int id=host.allocateAppWidgetId();JSONObject result=home.event("widget_begin","id",id);
        if(!result.has("widget_effect")){host.deleteAppWidgetId(id);start();error(result.optString("message"));return;}
        page.dismiss();handle(result);
    }
    private void handle(JSONObject result){
        int id=result.optInt("id");String effect=result.optString("widget_effect");
        if(effect.equals("pick") || effect.equals("configure")){
            try{
                if(effect.equals("pick"))home.startActivityForResult(new Intent(AppWidgetManager.ACTION_APPWIDGET_PICK)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id),10);
                else host.startAppWidgetConfigureActivityForResult(home,id,0,11,null);
            }catch(RuntimeException unavailable){
                handle(home.event("widget_result","id",id,"configuration",effect.equals("configure"),"accepted",false,"needs_configuration",false));
                error("This widget cannot be opened. Try another widget.");
            }
        }else if(effect.equals("added") || effect.equals("discard")){
            if(effect.equals("discard"))host.deleteAppWidgetId(id);
            open();
        }
        if(result.has("message"))error(result.optString("message"));
    }
    void result(int request,int result,Intent data){
        int pending=home.event("widgets").optInt("pending",-1);
        int id=data==null?pending:data.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,pending);
        AppWidgetProviderInfo info=id>0?manager.getAppWidgetInfo(id):null;
        handle(home.event("widget_result","id",id,"configuration",request==11,"accepted",result==Activity.RESULT_OK&&info!=null,
            "needs_configuration",info!=null&&info.configure!=null));
    }
    private void render(){
        content.removeAllViews();JSONArray widgets=home.event("widgets").optJSONArray("widgets");if(widgets==null)return;
        if(widgets.length()==0)content.addView(home.text("No widgets yet. Choose Add widget.",16));
        int width=home.getResources().getDisplayMetrics().widthPixels-dp(24);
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
                view.setTag(id);card.addView(view,new LinearLayout.LayoutParams(w,h));
            }
            content.addView(card,new LinearLayout.LayoutParams(-1,-2));
        }
    }
    private void apply(JSONObject change,int remove){
        JSONObject result=home.event("preference","change",change);
        if(result.has("message")){error(result.optString("message"));return;}
        if(remove>0)host.deleteAppWidgetId(remove);render();
    }
    private void manage(JSONObject widget,int position,int count){
        int id=widget.optInt("id");
        ArrayList<String> choices=new ArrayList<>();choices.add("Resize");if(position>0)choices.add("Move up");if(position+1<count)choices.add("Move down");choices.add("Remove");
        new AlertDialog.Builder(home).setTitle("Widget "+(position+1)).setItems(choices.toArray(new String[0]),(d,n)->{
            String choice=choices.get(n);
            if(choice.equals("Resize")){
                JSONArray sizes=home.event("widgets").optJSONArray("sizes");String[] labels=new String[sizes.length()];
                for(int i=0;i<labels.length;i++)labels[i]=sizes.optJSONObject(i).optString("label");
                new AlertDialog.Builder(home).setTitle("Widget size").setItems(labels,(s,index)->apply(home.object("op","resize_widget","id",id,"size",sizes.optJSONObject(index).optString("id")),0)).setNegativeButton("Cancel",null).show();
            }else if(choice.equals("Remove"))apply(home.object("op","remove_widget","id",id),id);
            else apply(home.object("op","move_widget","id",id,"direction",choice.equals("Move up")?-1:1),0);
        }).setNegativeButton("Cancel",null).show();
    }
}
