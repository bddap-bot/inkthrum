package dev.inkthrum.tests;
import android.app.*;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.os.*;
import android.widget.*;
public class WidgetConfig extends Activity {
    public void onCreate(Bundle state){
        super.onCreate(state);setResult(RESULT_CANCELED);
        int id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,-1);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        getWindow().setDecorFitsSystemWindows(false);
        root.setOnApplyWindowInsetsListener((view,insets)->{
            android.graphics.Insets bars=insets.getInsets(android.view.WindowInsets.Type.systemBars());
            view.setPadding(bars.left,bars.top,bars.right,bars.bottom);return insets;
        });
        TextView title=new TextView(this);title.setText("Configure test widget");root.addView(title);
        Button save=new Button(this);save.setText("Save widget");save.setOnClickListener(v->{WidgetFixture.update(this,id,true);setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));finish();});root.addView(save);
        Button cancel=new Button(this);cancel.setText("Cancel widget");cancel.setOnClickListener(v->{setResult(RESULT_CANCELED);finish();});root.addView(cancel);
        setContentView(root);
    }
}
