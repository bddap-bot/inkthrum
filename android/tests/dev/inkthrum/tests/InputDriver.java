package dev.inkthrum.tests;
import android.app.*;
import android.os.*;
import android.view.*;

/** Inject a complete timed stroke without restarting the launcher process. */
public class InputDriver extends Instrumentation {
    private String points;
    @Override public void onCreate(Bundle args) { super.onCreate(args);points=args.getString("points","");start(); }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            String[] vertices=points.split(":");if(vertices.length<2 || vertices.length>100)throw new IllegalArgumentException();
            getUiAutomation();long down=SystemClock.uptimeMillis();
            for(int i=0;i<vertices.length;i++) {
                String[] xy=vertices[i].split(",");float x=Float.parseFloat(xy[0]),y=Float.parseFloat(xy[1]);
                if(!Float.isFinite(x)||!Float.isFinite(y)||x<0||y<0)throw new IllegalArgumentException();
                int action=i==0?MotionEvent.ACTION_DOWN:i==vertices.length-1?MotionEvent.ACTION_UP:MotionEvent.ACTION_MOVE;
                MotionEvent event=MotionEvent.obtain(down,SystemClock.uptimeMillis(),action,x,y,0);event.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                if(!getUiAutomation().injectInputEvent(event,true))throw new IllegalStateException("Input rejected");event.recycle();SystemClock.sleep(40);
            }
            finish(Activity.RESULT_OK,result);
        }catch(Exception error){result.putString("failure",error.toString());finish(Activity.RESULT_CANCELED,result);}
    }
}
