package dev.inkthrum.tests;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.os.UserHandle;
import android.os.UserManager;
import android.view.View;
import android.widget.AbsListView;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;

/** Same-name personal/work choices must preserve visible and accessible identity. */
public class ProfileChoiceTests extends PreferenceTests {
    private static final String NAME="Catalog change new", WORK="Work · "+NAME;
    private int workId;
    private long workSerial;
    private UserHandle work;
    private UserManager users;
    @Override public void onCreate(Bundle args) {workId=Integer.parseInt(args.getString("profile"));super.onCreate(args);}
    @Override protected void home() {
        try {main(() -> getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
            .setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));
            SystemClock.sleep(150);node("Draw on the list to find an app");}
        catch(Exception error) {throw new RuntimeException(error);}
    }
    private void visibleText(String label) throws Exception {
        android.view.accessibility.AccessibilityNodeInfo item=node(label);
        android.graphics.Rect bounds=new android.graphics.Rect();item.getBoundsInScreen(bounds);
        if(!label.contentEquals(item.getText()==null?"":item.getText()) || !item.isVisibleToUser() || bounds.isEmpty()
            || item.getWindow()==null || !item.getWindow().isFocused())
            throw new AssertionError("Dialog label is not visibly rendered: "+label);
    }
    private String resultDescription(boolean managed) throws Exception {
        JSONArray rows=(JSONArray)field("rows");AbsListView list=(AbsListView)field("list");
        for(int i=0;i<rows.length();i++) if((rows.getJSONObject(i).getJSONObject("id").getLong("profile")==workSerial)==managed) {
            View view=list.getChildAt(i-list.getFirstVisiblePosition());
            if(view instanceof TextView)return view.getContentDescription().toString();
        }
        throw new AssertionError("Requested profile row is not visible");
    }
    private void menu(boolean managed) throws Exception {search(NAME);longPress(resultDescription(managed));}
    private void pinWork(int slot) throws Exception {menu(true);tap("Pin favorite");tap("Slot "+slot+" · Empty");}
    private JSONObject favorite(int slot) throws Exception {return state().getJSONArray("favorites").getJSONObject(slot);}
    private boolean resumed(int user) throws Exception {
        return java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*u"+user+" dev\\.inkthrum\\.changefixture/")
            .matcher(shell("dumpsys activity activities")).find();
    }
    private void launchFavorite(String label,int user) throws Exception {
        tap("Favorite "+label);node("Catalog fixture launched: dev.inkthrum.changefixture.Item000");
        check("Q03 favorite launches exact "+(user==0?"personal":"work")+" user",resumed(user));home();
    }
    @Override public void onStart() {
        Bundle result=new Bundle();
        try {
            users=getTargetContext().getSystemService(UserManager.class);
            for(UserHandle candidate:users.getUserProfiles())if(!candidate.equals(android.os.Process.myUserHandle()))work=candidate;
            if(work==null || users.getUserProfiles().size()!=2)throw new AssertionError("Expected one isolated managed profile");
            workSerial=users.getSerialNumberForUser(work);
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));tap("Skip");
            // Read the existing row description so the pre-fix control reaches the faulty dialog.
            menu(true);visibleText(WORK);check("Q03 work app menu identifies the chosen profile");
            tap("Pin favorite");visibleText("Pin "+WORK+" · 4 slots");check("Q03 pin dialog identifies its work target");tap("Slot 1 · Empty");
            menu(false);visibleText(NAME);check("Q03 personal app menu remains distinct");tap("Pin favorite");
            visibleText("Slot 1 · "+WORK);check("Q03 occupied slot names retain work identity");tap("Slot 2 · Empty");
            pin("Clock",3);pin("Contacts",4);home();
            LinearLayout dock=(LinearLayout)field("favoriteDock");Button workButton=(Button)dock.getChildAt(0),personalButton=(Button)dock.getChildAt(1);
            check("Q03 duplicate favorites have distinct visible and accessible labels",dock.getChildCount()==4
                && WORK.contentEquals(workButton.getText()) && NAME.contentEquals(personalButton.getText())
                && ("Favorite "+WORK).contentEquals(workButton.getContentDescription())
                && ("Favorite "+NAME).contentEquals(personalButton.getContentDescription()));
            check("Q03 work identity remains visible before favorite truncation",workButton.getLayout()!=null
                && workButton.getLayout().getLineCount()==1
                && (workButton.getLayout().getEllipsisCount(0)==0 || workButton.getLayout().getEllipsisStart(0)>=7));
            launchFavorite(WORK,workId);launchFavorite(NAME,0);
            menu(true);tap("Swap favorite");visibleText("Slot 1 · "+WORK);visibleText("Slot 2 · "+NAME);
            check("Q03 favorite slot dialog distinguishes both profile copies");tap("Cancel");
            settings("Favorites");visibleText("1 · "+WORK);visibleText("2 · "+NAME);
            check("Q03 favorite management list distinguishes both profiles");tap("1 · "+WORK);visibleText(WORK);
            check("Q03 favorite management title retains work identity");tap("Remove");
            settings("Favorites");tap("1 · "+NAME);tap("Replace");visibleText(WORK);visibleText(NAME);
            check("Q03 replacement choices distinguish both profiles");tapListChoice(WORK);
            check("Q03 replacement saves the selected work identity",favorite(0).getJSONObject("id").getLong("profile")==workSerial);
            home();tap("Favorite "+WORK);node("Catalog fixture launched: dev.inkthrum.changefixture.Item000");
            check("Q03 replacement launches the selected work user",resumed(workId));home();
            menu(true);tap("Unpin and hide from home and search");menu(false);tap("Hide from home and search");
            settings("Hidden apps");visibleText(WORK);visibleText(NAME);check("Q03 hidden choices distinguish both profiles");tapListChoice(WORK);
            JSONArray hidden=state().getJSONArray("hidden");
            check("Q03 restore changes only the selected profile",hidden.length()==1&&hidden.getJSONObject(0).getJSONObject("id").getLong("profile")!=workSerial);
            search(NAME);tap(resultDescription(true));node("Catalog fixture launched: dev.inkthrum.changefixture.Item000");
            check("Q03 restored choice launches the work user",resumed(workId));home();pinWork(3);home();
            final boolean[] changed={false};main(() -> changed[0]=users.requestQuietModeEnabled(true,work));
            if(!changed[0])throw new AssertionError("Cannot pause managed profile");
            node("Favorite Work · Unavailable app");Button unavailable=(Button)((LinearLayout)field("favoriteDock")).getChildAt(2);
            android.graphics.Rect bounds=new android.graphics.Rect();
            check("Q03 unavailable work favorite retains identity without launch action",!unavailable.isEnabled()
                && "Work · Unavailable app".contentEquals(unavailable.getText()) && unavailable.getGlobalVisibleRect(bounds) && !bounds.isEmpty()
                && !favorite(2).has("id") && favorite(2).getLong("profile")==workSerial);
            main(() -> changed[0]=users.requestQuietModeEnabled(false,work));
            if(!changed[0])throw new AssertionError("Cannot resume managed profile");
            node("Favorite "+WORK);check("Q03 resumed favorite restores its work label");
        } catch(Throwable error) {result.putString("failure",error.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));}
        result.putString("checks",checks.toString());finish(result.containsKey("failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
}
