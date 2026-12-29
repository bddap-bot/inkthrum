package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;

public class AppearanceTests extends PreferenceTests {
    private boolean restore;
    public void onCreate(Bundle args){restore="true".equals(args.getString("restore"));super.onCreate(args);}
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(300);}catch(Exception e){throw new RuntimeException(e);}}
    private void icon(String name)throws Exception {
        settings("Appearance");tap("Icon style");tap(name);
        boolean framed=name.equals("Framed icons");long until=SystemClock.uptimeMillis()+5000;
        while((firstIcon() instanceof LayerDrawable)!=framed && SystemClock.uptimeMillis()<until)SystemClock.sleep(100);
    }
    private Drawable firstIcon()throws Exception {
        View row;long until=SystemClock.uptimeMillis()+5000;
        while((row=((AbsListView)field("list")).getChildAt(0))==null && SystemClock.uptimeMillis()<until)SystemClock.sleep(50);
        return ((TextView)row).getCompoundDrawablesRelative()[0];
    }
    private boolean wallpaperShown()throws Exception {
        boolean[] shown={false};
        main(()->shown[0]=(home.getWindow().getAttributes().flags&WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)!=0 && ((ColorDrawable)((View)field("root")).getBackground()).getAlpha()==0);
        return shown[0];
    }
    private double channel(int value){double n=value/255.0;return n<=0.04045?n/12.92:Math.pow((n+0.055)/1.055,2.4);}
    private double luminance(int color){return .2126*channel((color>>16)&255)+.7152*channel((color>>8)&255)+.0722*channel(color&255);}
    private double contrast(int a,int b){double x=luminance(a),y=luminance(b);return (Math.max(x,y)+.05)/(Math.min(x,y)+.05);}
    private void palette(String name)throws Exception {
        int bg=(Integer)field("background"),fg=(Integer)field("foreground"),accent=(Integer)field("accent");
        check("H18 "+name+" app text contrast at least 4.5",contrast(bg,fg)>=4.5);
        check("H18 "+name+" action text contrast at least 4.5",contrast(bg,accent)>=4.5);
        check("H18 "+name+" message text contrast at least 4.5",contrast(bg,((TextView)field("message")).getCurrentTextColor())>=4.5);
    }
    public void onStart(){Bundle result=new Bundle();try{
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
        if(restore) {
            node("Draw on the list to find an app");
            check("H18 appearance survives force-stop and restart",state().getBoolean("wallpaper")&&state().getBoolean("framed_icons")&&firstIcon() instanceof LayerDrawable);
        }else{
            tap("Skip");settings("Appearance");tap("Show wallpaper");
            long wallpaperDeadline=SystemClock.uptimeMillis()+5000;
            while(!wallpaperShown() && SystemClock.uptimeMillis()<wallpaperDeadline)SystemClock.sleep(50);
            check("H18 system wallpaper enabled behind transparent margin",wallpaperShown());
            check("H18 content panel keeps opaque contrast",((GradientDrawable)((View)field("composition")).getBackground()).getColor().getDefaultColor()==(Integer)field("background"));
            ComponentName wallpaper=null;
            for(String line:shell("cmd package resolve-activity --brief -a android.intent.action.SET_WALLPAPER").split("\\r?\\n")) {
                ComponentName candidate=ComponentName.unflattenFromString(line.trim());
                if(candidate!=null)wallpaper=candidate;
            }
            check("H18 Android has a system wallpaper handler",wallpaper!=null);
            settings("Appearance");tap("Choose system wallpaper");
            java.util.regex.Pattern destination=java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\n]*u0 "+java.util.regex.Pattern.quote(wallpaper.getPackageName())+"/");
            long chooserDeadline=SystemClock.uptimeMillis()+10000;boolean opened=false;
            do {
                opened=destination.matcher(shell("dumpsys activity activities")).find();
                if(opened)break;
                SystemClock.sleep(100);
            } while(SystemClock.uptimeMillis()<chooserDeadline);
            check("H18 wallpaper action opens Android chooser",opened);
            home();icon("Framed icons");check("H18 framed style changes actual row icon; preference="+state().optBoolean("framed_icons")+" field="+field("framedIcons")+" drawable="+firstIcon().getClass().getName(),firstIcon() instanceof LayerDrawable);
            icon("Native icons");check("H18 native style restores actual row icon",!state().getBoolean("framed_icons")&&!(firstIcon() instanceof LayerDrawable));
            icon("Framed icons");palette("light");
            shell("cmd uimode night yes");SystemClock.sleep(700);home();palette("dark");
            check("H18 dark mode applied to native palette",(Integer)field("background")==0xff18201e);
            shell("cmd uimode night no");SystemClock.sleep(700);home();
        }
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable error){try{shell("cmd uimode night no");}catch(Exception ignored){}result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}}
}
