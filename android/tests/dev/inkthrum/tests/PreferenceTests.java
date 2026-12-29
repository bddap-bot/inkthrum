package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.os.*;
import android.graphics.Rect;
import android.view.*;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.*;
import org.json.*;
import java.lang.reflect.*;
import java.io.*;

public class PreferenceTests extends Instrumentation {
    protected volatile Activity home;
    private boolean managementOnly;
    private long gestureDownTime;
    protected final JSONArray checks=new JSONArray();
    interface Task { void run() throws Exception; }
    interface Condition { boolean holds() throws Exception; }
    protected void checkEventually(String name,Condition condition)throws Exception{
        long deadline=SystemClock.uptimeMillis()+20000;
        final boolean[] passed={false};
        do { main(()->passed[0]=condition.holds());if(passed[0])break;SystemClock.sleep(50); } while(SystemClock.uptimeMillis()<deadline);
        check(name,passed[0]);
    }
    protected void main(Task task) throws Exception { final Throwable[] error={null};runOnMainSync(()->{try{task.run();}catch(Throwable e){error[0]=e;}});if(error[0]!=null)throw new Exception(error[0]);waitForIdleSync(); }
    @Override public void callActivityOnResume(Activity activity) {
        super.callActivityOnResume(activity);
        if(activity.getClass().getName().equals("dev.inkthrum.HomeActivity")) home=activity;
    }
    @Override public Activity startActivitySync(Intent intent) {
        ComponentName component=intent.getComponent();
        if(component==null || !component.getClassName().equals("dev.inkthrum.HomeActivity"))
            return super.startActivitySync(intent);
        // A default singleTask Home may resume before this request. The framework
        // waiter expects a new Activity and then waits forever on that reuse path.
        runOnMainSync(()->getTargetContext().startActivity(intent));
        long deadline=SystemClock.uptimeMillis()+10000;
        do {
            final Activity[] ready={null};
            runOnMainSync(()->{if(home!=null && !home.isDestroyed() && home.getWindow().getDecorView().isShown())ready[0]=home;});
            AccessibilityNodeInfo root=getUiAutomation().getRootInActiveWindow();
            if(ready[0]!=null && root!=null && "dev.inkthrum".contentEquals(root.getPackageName()))return ready[0];
            SystemClock.sleep(50);
        } while(SystemClock.uptimeMillis()<deadline);
        throw new IllegalStateException("Home did not become visible within ten seconds");
    }
    public void onCreate(Bundle args) { super.onCreate(args);managementOnly=args.getString("management","false").equals("true");start(); }
    public void onStart() {
        Bundle result=new Bundle();
        try {
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if(!managementOnly) {
            tap("Skip");for(int i=0;i<50&&!state().getBoolean("tutorial_seen");i++)SystemClock.sleep(100);check("H19 first-run input tutorial is skippable",state().getBoolean("tutorial_seen"));
            int unit=Math.round(home.getResources().getDisplayMetrics().density);Rect prompt=new Rect();node("Draw on the list to find an app").getBoundsInScreen(prompt);
            swipe(prompt.centerX(),prompt.centerY(),prompt.centerX(),prompt.centerY()-150*unit);
            checkEventually("H12 a letter can start on the writing prompt",()->((EditText)field("query")).length()==1);
            swipe(prompt.right-40*unit,prompt.centerY(),prompt.left+40*unit,prompt.centerY());
            checkEventually("H12 erasing can start on the writing prompt",()->((EditText)field("query")).length()==0);
            touch(MotionEvent.ACTION_DOWN,prompt.centerX(),prompt.centerY());touch(MotionEvent.ACTION_UP,prompt.centerX(),prompt.centerY());SystemClock.sleep(1500);
            check("H12 a tap on the writing prompt writes nothing",((EditText)field("query")).length()==0);
            float px=prompt.centerX(),py=prompt.centerY()-300;
            touch(MotionEvent.ACTION_DOWN,px,py);touches(MotionEvent.ACTION_POINTER_DOWN|1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT,px,py,px+100,py);
            touches(MotionEvent.ACTION_POINTER_UP|1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT,px,py,px+100,py);
            for(int i=1;i<8;i++)touch(MotionEvent.ACTION_MOVE,px,py+i*30);touch(MotionEvent.ACTION_UP,px,py+210);SystemClock.sleep(1500);
            check("H12 a touch joined by a second finger writes nothing",((EditText)field("query")).length()==0);
            Rect across=new Rect();node("Open Café").getBoundsInScreen(across);float ay=across.centerY(),ax=across.left+100;
            touch(MotionEvent.ACTION_DOWN,ax,ay);touches(MotionEvent.ACTION_POINTER_DOWN|1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT,ax,ay,ax+100,ay);
            for(int i=1;i<8;i++)touches(MotionEvent.ACTION_MOVE,ax+i*30,ay,ax+100+i*30,ay);
            touches(MotionEvent.ACTION_POINTER_UP|1<<MotionEvent.ACTION_POINTER_INDEX_SHIFT,ax+210,ay,ax+310,ay);touch(MotionEvent.ACTION_UP,ax+210,ay);SystemClock.sleep(1500);
            check("H12 a two-finger swipe over a row opens nothing",state().getLong("launches")==0 && home.hasWindowFocus());
            Rect held=new Rect();node("Open Café").getBoundsInScreen(held);
            touch(MotionEvent.ACTION_DOWN,held.centerX(),held.centerY());long until=SystemClock.uptimeMillis()+10000;while(home.hasWindowFocus()&&SystemClock.uptimeMillis()<until)SystemClock.sleep(100);
            for(int i=1;i<8;i++)touch(MotionEvent.ACTION_MOVE,held.centerX(),held.centerY()+i*20*unit);touch(MotionEvent.ACTION_UP,held.centerX(),held.centerY()+140*unit);SystemClock.sleep(1500);
            tap("Cancel");check("H12 holding a row and then drawing opens only its menu",((EditText)field("query")).length()==0);
            pin("Test Twin",1);search("Test Twin");longPress("Open Test Twin");node("Unpin favorite");
            check("H09 already-pinned app is offered no impossible empty slot",find(getUiAutomation().getRootInActiveWindow(),"Pin favorite")==null);tap("Cancel");pin("Clock",2);pin("Contacts",3);pin("Files",4);
            check("H09 four favorites are visible in native dock", ((LinearLayout)field("favoriteDock")).getChildCount()==4);
            check("H09 editing favorites never trains suggestions",state().getLong("launches")==0);
            settings("Favorites");tap("4 · Files");tap("Move left");check("H09 reorder favorite",fav(2).equals("Files"));
            settings("Favorites");tap("1 · Test Twin");tap("Replace");tapListChoice("Test Orbit");check("H09 replace favorite",fav(0).equals("Test Orbit"));
            settings("Favorites");tap("2 · Clock");tap("Remove");check("H09 remove favorite",state().getJSONArray("favorites").length()==3);
            check("H09 learned ordering remains unchanged after edits",state().getLong("launches")==0);
            search("Test Orbit");tap("Open Test Orbit");node("Test Orbit launched");home();node("Favorite Test Orbit");
            check("H10 learned favorite stays available once before hiding",state().getLong("launches")>0 && !field("rows").toString().contains("Test Orbit"));
            search("Test Orbit");longPress("Open Test Orbit");tap("Hide from home and search");
            checkEventually("H10 hidden result disappears from search",()->((JSONArray)field("rows")).length()==0);
            check("H10 hidden favorite disappears from dock",state().getJSONArray("favorites").length()==2);
            home();check("H10 hidden app disappears from home suggestions",!field("rows").toString().contains("Test Orbit"));
            tap("All apps");checkEventually("H08 drawer includes every available activity",()->((JSONArray)field("rows")).length()==((java.util.Map<?,?>)field("activities")).size());tap("Jump to a letter");tap("T");
            node("Open Test Orbit · Hidden from home and search");check("H08 hidden activities remain reachable by alphabetical jump");
            tap("Jump to a letter");main(()->{Field f=home.getClass().getDeclaredField("sections");f.setAccessible(true);f.set(home,new JSONArray());});tap("T");
            checkEventually("H08 changed alphabet section fails gracefully",()->((TextView)field("message")).getText().toString().contains("No apps remain"));
            home();tap("All apps");tap("Jump to a letter");tap("T");
            Rect area=new Rect();((View)field("ink")).getGlobalVisibleRect(area);
            long launches=state().getLong("launches");
            swipe(area.left+area.width()/4,area.centerY(),area.left+area.width()*3/4,area.centerY());SystemClock.sleep(1500);
            check("H08 sideways drag does not open the row under it",state().getLong("launches")==launches && home.hasWindowFocus());
            int left=area.left+area.width()/4,right=area.left+area.width()*3/4,y=area.centerY();
            touch(MotionEvent.ACTION_DOWN,left,y);touch(MotionEvent.ACTION_MOVE,(left+right)/2,y);SystemClock.sleep(1500);touch(MotionEvent.ACTION_MOVE,right,y);touch(MotionEvent.ACTION_UP,right,y);SystemClock.sleep(1500);
            check("H08 slow sideways drag does not open the app menu",state().getLong("launches")==launches && home.hasWindowFocus());
            touch(MotionEvent.ACTION_DOWN,left,y);touch(MotionEvent.ACTION_MOVE,right,y);touch(MotionEvent.ACTION_MOVE,left,y);touch(MotionEvent.ACTION_UP,left,y);SystemClock.sleep(1500);
            check("H08 sideways drag that returns does not open the row",state().getLong("launches")==launches && home.hasWindowFocus());
            int screen=home.getWindow().getDecorView().getWidth();
            swipe(1,area.centerY(),200,area.centerY());
            // Android delivers a system Back gesture after the injected pointer goes up.
            checkEventually("H08 swipe from the left screen edge returns home",()->!(Boolean)field("allApps"));
            // Android may reserve the upper edge for Back even when the role is held.
            int edgeY = home.getWindow().getDecorView().getRootWindowInsets()
                    .getInsets(android.view.WindowInsets.Type.systemGestures()).right > 0
                    ? area.bottom - 10 * unit : area.centerY();
            swipe(screen-1,edgeY,screen-200,edgeY);
            checkEventually("H08 swipe from the right screen edge opens drawer",()->(Boolean)field("allApps"));
            main(()->((AbsListView)field("list")).setSelection(12));SystemClock.sleep(300);home();
            checkEventually("H08 home opens at its first suggestion after the drawer was scrolled",()->{AbsListView list=(AbsListView)field("list");return !(Boolean)field("allApps")&&list.getFirstVisiblePosition()==0&&list.getChildAt(0)!=null&&list.getChildAt(0).getTop()>=0;});
            for(String control:new String[]{"Hold to talk. Speak an app name and release.","All apps"}) {
                Rect beside=new Rect();node(control).getBoundsInScreen(beside);
                swipe(screen-1,beside.centerY(),screen-200,beside.centerY());
                checkEventually("H08 swipe from the right edge beside "+control.split("\\.")[0]+" opens drawer",()->(Boolean)field("allApps"));
                home();
            }
            tap("All apps");
            main(()->((AbsListView)field("list")).setSelection(0));SystemClock.sleep(300);
            int before=((AbsListView)field("list")).getFirstVisiblePosition();
            ((View)field("ink")).getGlobalVisibleRect(area);
            swipe(area.left+8,area.bottom-20,area.left+8,area.top+20);SystemClock.sleep(700);
            check("H08 actual vertical scrolling from edge strip moves rows",((AbsListView)field("list")).getFirstVisiblePosition()>before);
            tap("Jump to a letter");tap("T");
            Rect row=new Rect();node("Open Test Orbit · Hidden from home and search").getBoundsInScreen(row);
            touch(MotionEvent.ACTION_DOWN,area.left+8,row.centerY());touch(MotionEvent.ACTION_UP,area.left+8,row.centerY());
            node("Test Orbit launched");check("H08 edge-strip tap still launches the selected row");home();
            settings("Hidden apps");tap("Test Orbit");search("Test Orbit");node("Open Test Orbit");check("H10 settings restores hidden app");
            settings("Web actions");tap("Enable");settings("Search provider");tap("Bing");
            search("test orbit");node("Search web");
            check("H07 Rust builds explicit provider URL",((String)field("webUrl")).equals("https://www.bing.com/search?q=test%20orbit"));
            android.content.pm.ResolveInfo browser=getTargetContext().getPackageManager().resolveActivity(new Intent(Intent.ACTION_VIEW,android.net.Uri.parse((String)field("webUrl"))),android.content.pm.PackageManager.MATCH_DEFAULT_ONLY);
            check("H07 system resolves the selected browser",browser!=null);
            tap("Search web");SystemClock.sleep(700);
            check("H07 explicit web action opens browser",java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*"+java.util.regex.Pattern.quote(browser.activityInfo.packageName+"/")).matcher(shell("dumpsys activity activities")).find() && shell("dumpsys activity activities").contains("https://www.bing.com"));
            home();settings("Web actions");tap("Disable");search("test orbit");
            check("H07 web actions can be disabled",((View)field("webButton")).getVisibility()==View.GONE);
            }
            search("Test Orbit");longPress("Open Test Orbit");tap("App information");
            node("App info");check("H11 long press opens system app information");home();
            search("Test Orbit");longPress("Open Test Orbit");tap("Uninstall");
            node("Cancel");AccessibilityNodeInfo confirmation=getUiAutomation().getRootInActiveWindow();
            check("H11 uninstall is a system package-installer prompt for the fixture",confirmation.getPackageName().toString().endsWith(".packageinstaller") && dump(confirmation).toLowerCase(java.util.Locale.ROOT).contains("inkthrum test cases"));
            tap("Cancel");
            home();search("Test Orbit");tap("Open Test Orbit");node("Test Orbit launched");check("H11 canceled uninstall leaves exact app usable");home();
            settings("Usage insight");node("Usage insight");tap("Close");check("H17 usage insight is reachable",state().getLong("launches")>0);
            settings("Reset learning");tap("Reset");check("H17 reset clears only learning",state().getLong("launches")==0 && state().getJSONArray("favorites").length()==2 && state().getString("provider").equals("bing"));
            settings("Input guide");node("Find your next app");tap("Got it");check("H19 input guide remains reachable");
            // Leave explicit choices for the separate force-stop/restart case.
            search("Test Orbit");longPress("Open Test Orbit");tap("Hide from home and search");
            result.putString("checks",checks.toString());result.putString("state",state().toString());finish(Activity.RESULT_OK,result);
        }catch(Throwable e){result.putString("failure",e.toString());try{result.putString("query",((EditText)field("query")).getText().toString());result.putString("rows",field("rows").toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));}catch(Exception ignored){}result.putString("checks",checks.toString());finish(Activity.RESULT_CANCELED,result);}
    }
    protected String dump(AccessibilityNodeInfo n){if(n==null)return "null";StringBuilder s=new StringBuilder();s.append(n.getText()).append("|").append(n.getContentDescription()).append(";");for(int i=0;i<n.getChildCount();i++)s.append(dump(n.getChild(i)));return s.toString();}
    protected Object field(String name)throws Exception{Field f=home.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(home);}
    protected JSONObject state()throws Exception{final String[] out={null};main(()->{Method m=home.getClass().getDeclaredMethod("call",String.class);m.setAccessible(true);out[0]=(String)m.invoke(null,"{\"action\":\"settings\"}");});return new JSONObject(out[0]);}
    protected String fav(int slot)throws Exception{return state().getJSONArray("favorites").getJSONObject(slot).getString("label");}
    protected void check(String name,boolean passed)throws Exception{if(!passed)throw new AssertionError(name);checks.put(new JSONObject().put("case",name).put("passed",true));Bundle progress=new Bundle();progress.putString("last_passed",name);sendStatus(0,progress);}
    protected void check(String name)throws Exception{check(name,true);}
    protected AccessibilityNodeInfo find(AccessibilityNodeInfo root,String label){if(root==null)return null;CharSequence t=root.getText(),d=root.getContentDescription();String id=root.getViewIdResourceName(),pkg=String.valueOf(root.getPackageName());boolean denied="Deny".equalsIgnoreCase(label) && (pkg.equals("com.android.permissioncontroller")||pkg.equals("com.google.android.permissioncontroller")) && id!=null && id.endsWith(":id/permission_deny_button");if(denied||label.equalsIgnoreCase(t==null?"":t.toString())||label.equalsIgnoreCase(d==null?"":d.toString()))return root;for(int i=0;i<root.getChildCount();i++){AccessibilityNodeInfo found=find(root.getChild(i),label);if(found!=null)return found;}return null;}
    protected AccessibilityNodeInfo node(String label)throws Exception{long end=SystemClock.uptimeMillis()+20000;do{AccessibilityNodeInfo n=find(getUiAutomation().getRootInActiveWindow(),label);if(n!=null)return n;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<end);throw new AssertionError("Missing UI: "+label);}
    protected void tap(String label)throws Exception {
        android.accessibilityservice.AccessibilityServiceInfo service=getUiAutomation().getServiceInfo();
        service.flags|=android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS|android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS;
        getUiAutomation().setServiceInfo(service);
        Rect previous=null;long stable=SystemClock.uptimeMillis(),deadline=stable+20000;
        int previousWindow=-1;
        do {
            AccessibilityNodeInfo target=node(label);Rect bounds=new Rect();target.getBoundsInScreen(bounds);
            android.view.accessibility.AccessibilityWindowInfo window=target.getWindow();
            if(target.isVisibleToUser() && target.isEnabled() && window!=null && window.isFocused() && target.getWindowId()==previousWindow && !bounds.isEmpty() && bounds.equals(previous)) {
                if(SystemClock.uptimeMillis()-stable>=300) {
                    touch(MotionEvent.ACTION_DOWN,bounds.centerX(),bounds.centerY());touch(MotionEvent.ACTION_UP,bounds.centerX(),bounds.centerY());
                    waitForIdleSync();getUiAutomation().waitForIdle(150,5000);return;
                }
            } else {stable=SystemClock.uptimeMillis();previous=bounds;previousWindow=target.getWindowId();}
            SystemClock.sleep(50);
        } while(SystemClock.uptimeMillis()<deadline);
        throw new AssertionError("Target did not settle: "+label);
    }
    protected void touch(int action,float x,float y){long t=SystemClock.uptimeMillis();if(action==MotionEvent.ACTION_DOWN)gestureDownTime=t;MotionEvent e=MotionEvent.obtain(gestureDownTime,t,action,x,y,0);e.setSource(android.view.InputDevice.SOURCE_TOUCHSCREEN);try{if(!getUiAutomation().injectInputEvent(e,true))throw new IllegalStateException("Android rejected injected touch");}finally{e.recycle();}}
    private void touches(int action,float x,float y,float x2,float y2){
        MotionEvent.PointerProperties[] ids={new MotionEvent.PointerProperties(),new MotionEvent.PointerProperties()};
        MotionEvent.PointerCoords[] at={new MotionEvent.PointerCoords(),new MotionEvent.PointerCoords()};
        for(int i=0;i<2;i++){ids[i].id=i;ids[i].toolType=MotionEvent.TOOL_TYPE_FINGER;at[i].x=i==0?x:x2;at[i].y=i==0?y:y2;at[i].pressure=at[i].size=1;}
        MotionEvent e=MotionEvent.obtain(gestureDownTime,SystemClock.uptimeMillis(),action,2,ids,at,0,0,1,1,0,0,android.view.InputDevice.SOURCE_TOUCHSCREEN,0);
        getUiAutomation().injectInputEvent(e,true);e.recycle();
    }
    protected void longPress(String label)throws Exception{Rect r=new Rect();node(label).getBoundsInScreen(r);touch(MotionEvent.ACTION_DOWN,r.centerX(),r.centerY());long end=SystemClock.uptimeMillis()+10000;do SystemClock.sleep(700);while(home.hasWindowFocus()&&SystemClock.uptimeMillis()<end);touch(MotionEvent.ACTION_UP,r.centerX(),r.centerY());waitForIdleSync();getUiAutomation().waitForIdle(150,5000);}
    protected void swipe(int x,int y,int end,int ey){touch(MotionEvent.ACTION_DOWN,x,y);for(int i=1;i<8;i++){touch(MotionEvent.ACTION_MOVE,x+(end-x)*i/8,y+(ey-y)*i/8);SystemClock.sleep(25);}touch(MotionEvent.ACTION_UP,end,ey);waitForIdleSync();}
    protected void home(){getUiAutomation().injectInputEvent(new KeyEvent(KeyEvent.ACTION_DOWN,KeyEvent.KEYCODE_HOME),true);getUiAutomation().injectInputEvent(new KeyEvent(KeyEvent.ACTION_UP,KeyEvent.KEYCODE_HOME),true);waitForIdleSync();SystemClock.sleep(200);}
    protected void search(String label)throws Exception{home();tap("Type an app name");main(()->((EditText)field("query")).setText(label));tap("Done");}
    private AccessibilityNodeInfo scrollable(AccessibilityNodeInfo n){if(n==null)return null;if(n.isScrollable())return n;for(int i=0;i<n.getChildCount();i++){AccessibilityNodeInfo found=scrollable(n.getChild(i));if(found!=null)return found;}return null;}
    protected void tapListChoice(String label)throws Exception {
        for(int i=0;i<12;i++) {
            AccessibilityNodeInfo target=find(getUiAutomation().getRootInActiveWindow(),label);
            if(target!=null && target.isVisibleToUser()){tap(label);return;}
            AccessibilityNodeInfo list=scrollable(getUiAutomation().getRootInActiveWindow());
            if(list!=null)list.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD);
            SystemClock.sleep(350);
            getUiAutomation().waitForIdle(300,5000);
        }
        throw new AssertionError("Choice did not become visible: "+label);
    }
    protected void settings(String choice)throws Exception{
        home();tap("Launcher settings");node("Your home");
        tapListChoice(choice);
    }
    protected void pin(String label,int slot)throws Exception{search(label);longPress("Open "+label);tap("Pin favorite");tap("Slot "+slot+" · Empty");check("H09 add favorite "+label,fav(slot-1).equals(label));}
    protected String shell(String command)throws Exception{try(ParcelFileDescriptor p=getUiAutomation().executeShellCommand(command);InputStream in=new FileInputStream(p.getFileDescriptor());ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] b=new byte[4096];int n;while((n=in.read(b))!=-1)out.write(b,0,n);return out.toString("UTF-8");}}
}
