package dev.inkthrum.tests;

import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.*;
import android.widget.*;
import org.json.*;

public class ProfileTests extends PreferenceTests {
    private int workId;
    private long workSerial;
    private UserHandle work;
    private UserManager users;
    @Override public void onCreate(Bundle args){workId=Integer.parseInt(args.getString("profile"));super.onCreate(args);}
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(100);node("Draw on the list to find an app");}catch(Exception error){throw new RuntimeException(error);}}
    private int workRows()throws Exception{JSONArray rows=(JSONArray)field("rows");int count=0;for(int i=0;i<rows.length();i++)if(rows.getJSONObject(i).getJSONObject("id").getLong("profile")==workSerial)count++;return count;}
    private void awaitWork(boolean visible)throws Exception{long end=SystemClock.uptimeMillis()+15000;do{boolean exposed=find(getUiAutomation().getRootInActiveWindow(),"Open Work · Catalog change new")!=null;if(exposed==visible&&(workRows()>0)==visible)return;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<end);throw new AssertionError("Work profile visibility did not become "+visible);}
    private int iconHash(Drawable drawable)throws Exception{final int[] hash={0};main(()->{Bitmap bitmap=Bitmap.createBitmap(128,128,Bitmap.Config.ARGB_8888);Rect old=drawable.copyBounds();drawable.setBounds(0,0,128,128);drawable.draw(new Canvas(bitmap));drawable.setBounds(old);int[] pixels=new int[128*128];bitmap.getPixels(pixels,0,128,0,0,128,128);hash[0]=java.util.Arrays.hashCode(pixels);bitmap.recycle();});return hash[0];}
    @Override public void onStart(){Bundle result=new Bundle();try{
        users=getTargetContext().getSystemService(UserManager.class);if(users.getUserProfiles().size()!=2)throw new AssertionError("Expected one isolated managed profile");for(UserHandle profile:users.getUserProfiles())if(!profile.equals(android.os.Process.myUserHandle()))work=profile;if(work==null)throw new AssertionError("Managed profile missing");workSerial=users.getSerialNumberForUser(work);
        check("Q03 managed profile starts unlocked and active",users.isUserUnlocked(work)&&!users.isQuietModeEnabled(work));
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));tap("Skip");search("Catalog change new");awaitWork(true);node("Open Catalog change new");node("Open Work · Catalog change new");
        check("Q03 duplicate personal and work apps have distinct accessible labels",((JSONArray)field("rows")).length()==2);
        Drawable personal=null,badge=null;AbsListView list=(AbsListView)field("list");
        for(int i=0;i<list.getChildCount();i++){android.view.View child=list.getChildAt(i);if(child instanceof TextView){TextView row=(TextView)child;if("Open Catalog change new".contentEquals(row.getContentDescription()))personal=row.getCompoundDrawablesRelative()[0];if("Open Work · Catalog change new".contentEquals(row.getContentDescription()))badge=row.getCompoundDrawablesRelative()[0];}}
        check("Q03 platform badged work icon differs from the same personal app",personal!=null&&badge!=null&&iconHash(personal)!=iconHash(badge));
        tap("Open Work · Catalog change new");node("Catalog fixture launched: dev.inkthrum.changefixture.Item000");check("Q03 work result launches in the managed user",java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*u"+workId+" dev\\.inkthrum\\.changefixture/").matcher(shell("dumpsys activity activities")).find());
        home();search("Catalog change new");tap("Open Catalog change new");node("Catalog fixture launched: dev.inkthrum.changefixture.Item000");check("Q03 personal duplicate launches in the personal user",java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*u0 dev\\.inkthrum\\.changefixture/").matcher(shell("dumpsys activity activities")).find());home();search("Catalog change new");
        final boolean[] paused={false};main(()->paused[0]=users.requestQuietModeEnabled(true,work));check("Q03 system accepts pausing the managed profile",paused[0]&&users.isQuietModeEnabled(work));awaitWork(false);node("Open Catalog change new");check("Q03 paused work apps disappear live while personal apps remain");
        main(()->paused[0]=users.requestQuietModeEnabled(false,work));check("Q03 system accepts resuming the managed profile",paused[0]&&!users.isQuietModeEnabled(work));awaitWork(true);check("Q03 resumed work apps return live");
        shell("am stop-user -w -f "+workId);check("Q03 stopped managed profile is locked",!users.isUserUnlocked(work));awaitWork(false);node("Open Catalog change new");check("Q03 locked profile removes inaccessible work rows live");
        shell("am start-user -w "+workId);awaitWork(true);check("Q03 unlocked work profile returns live",users.isUserUnlocked(work));
        check("Q03 isolated work profile removal succeeds",shell("pm remove-user "+workId).contains("Success"));awaitWork(false);node("Open Catalog change new");check("Q03 removed profile disappears live without removing personal duplicate");
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}}
}
