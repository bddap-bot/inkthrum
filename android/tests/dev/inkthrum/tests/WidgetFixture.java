package dev.inkthrum.tests;
import android.appwidget.*;
import android.content.*;
import android.widget.RemoteViews;
public class WidgetFixture extends AppWidgetProvider {
    static void update(Context context,int id,boolean saved){
        RemoteViews views=new RemoteViews(context.getPackageName(),android.R.layout.simple_list_item_1);
        views.setTextViewText(android.R.id.text1,"Configured widget "+id);
        views.setContentDescription(android.R.id.text1,(saved?"Saved":"Unconfigured")+" widget "+id);
        views.setTextColor(android.R.id.text1,android.graphics.Color.BLACK);
        views.setInt(android.R.id.text1,"setBackgroundColor",android.graphics.Color.WHITE);
        AppWidgetManager.getInstance(context).updateAppWidget(id,views);
    }
    @Override public void onUpdate(Context context,AppWidgetManager manager,int[] ids){for(int id:ids)update(context,id,false);}
}
