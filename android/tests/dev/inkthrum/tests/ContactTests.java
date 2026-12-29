package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.*;
import android.widget.*;
import org.json.*;
import java.util.ArrayList;

public class ContactTests extends PreferenceTests {
    private String handler(String action,String uri)throws Exception {
        String output=shell("cmd package resolve-activity --brief -a "+action+" -d "+uri);
        for(String line:output.split("\\r?\\n")) {
            ComponentName component=ComponentName.unflattenFromString(line.trim());
            if(component!=null && !component.getPackageName().equals("android"))return component.getPackageName();
        }
        throw new AssertionError("No unambiguous system handler: "+action);
    }
    private boolean awaitHandler(String packageName)throws Exception {
        java.util.regex.Pattern expected=java.util.regex.Pattern.compile("(?:mResumedActivity:|topResumedActivity=)[^\\n]*u0 "+java.util.regex.Pattern.quote(packageName)+"/");
        long deadline=SystemClock.uptimeMillis()+10000;
        do {
            if(expected.matcher(shell("dumpsys activity activities")).find())return true;
            SystemClock.sleep(100);
        } while(SystemClock.uptimeMillis()<deadline);
        return false;
    }
    private boolean composer(android.view.accessibility.AccessibilityNodeInfo root,String packageName) {
        if(root==null)return false;
        if((packageName+":id/compose_message_text").equals(root.getViewIdResourceName()) && root.isEditable() && root.isEnabled() && root.isVisibleToUser())return true;
        for(int i=0;i<root.getChildCount();i++)if(composer(root.getChild(i),packageName))return true;
        return false;
    }
    private boolean awaitComposer(String packageName) {
        long deadline=SystemClock.uptimeMillis()+10000;
        do {
            if(composer(getUiAutomation().getRootInActiveWindow(),packageName))return true;
            SystemClock.sleep(100);
        } while(SystemClock.uptimeMillis()<deadline);
        return false;
    }
    private boolean restore;
    public void onCreate(Bundle args) {restore="true".equals(args.getString("restore"));super.onCreate(args);}
    @Override protected void home(){try{main(()->getTargetContext().startActivity(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)));SystemClock.sleep(300);}catch(Exception e){throw new RuntimeException(e);}}
    private JSONObject core(JSONObject request)throws Exception {
        final String[] result={null};
        main(()->{java.lang.reflect.Method m=home.getClass().getDeclaredMethod("call",String.class);m.setAccessible(true);result[0]=(String)m.invoke(null,request.toString());});
        return new JSONObject(result[0]);
    }
    private void enter(String text)throws Exception {
        tap("Find contact");
        node("Contact name").performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT,
            textBundle(text));
        node("Café Friend · 5550100");
    }
    private Bundle textBundle(String text){Bundle b=new Bundle();b.putCharSequence(android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,text);return b;}
    protected void fixture()throws Exception {
        getUiAutomation().adoptShellPermissionIdentity("android.permission.WRITE_CONTACTS","android.permission.READ_CONTACTS");
        try {
            getTargetContext().getContentResolver().delete(ContactsContract.RawContacts.CONTENT_URI,"account_type=? AND account_name=?",new String[]{"dev.inkthrum.fixture","Synthetic"});
            ArrayList<ContentProviderOperation> ops=new ArrayList<>();
            ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI).withValue("account_type","dev.inkthrum.fixture").withValue("account_name","Synthetic").build());
            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference("raw_contact_id",0).withValue("mimetype",StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME,"Café Friend").build());
            ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference("raw_contact_id",0).withValue("mimetype",Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER,"5550100").withValue(Phone.TYPE,Phone.TYPE_MOBILE).build());
            getTargetContext().getContentResolver().applyBatch(ContactsContract.AUTHORITY,ops);
        } finally {getUiAutomation().dropShellPermissionIdentity();}
    }
    public void onStart(){Bundle result=new Bundle();try {
        home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));waitForIdleSync();
        if(restore) {
            node("Draw on the list to find an app");
            check("H06 revocation disables persisted contact opt-in",!state().getBoolean("contacts_enabled"));
            check("H06 revoked contact data is absent from Rust",core(new JSONObject().put("action","contact_search").put("query","cafe")).getJSONArray("contacts").length()==0);
            search("Clock");node("Open Clock");check("H06 app search works after revocation");
        } else {
            tap("Skip");fixture();
            settings("Contact search");tap("Enable");tap("Deny");
            node("Suggested apps · Contacts denied. App search still works. Enable access in Android app settings and opt in again to search contacts.");
            check("H06 denial has clear guidance and keeps native apps",((JSONArray)field("rows")).length()==6);
            shell("pm grant dev.inkthrum android.permission.READ_CONTACTS");
            settings("Contact search");tap("Enable");enter("cafe");
            check("H06 opted-in accent-folded contact search shows real provider row");
            String dialer=handler(Intent.ACTION_DIAL,"tel:5550100"),messenger=handler(Intent.ACTION_SENDTO,"smsto:5550100");
            tap("Café Friend · 5550100");tap("Call");
            check("H06 Call opens system dialer for confirmation",awaitHandler(dialer));
            String dial="";long dialDeadline=SystemClock.uptimeMillis()+10000;
            do {dial=dump(getUiAutomation().getRootInActiveWindow());if(dial.contains("555") && dial.contains("0100"))break;SystemClock.sleep(100);}while(SystemClock.uptimeMillis()<dialDeadline);
            check("H06 dialer contains the selected synthetic number",dial.contains("555") && dial.contains("0100"));
            home();enter("cafe");tap("Café Friend · 5550100");tap("Message");
            check("H06 Message opens system messaging composer",awaitHandler(messenger) && awaitComposer(messenger));
            home();
            settings("Contact search");tap("Disable");
            check("H06 disable clears in-memory search data",core(new JSONObject().put("action","contact_search").put("query","cafe")).getJSONArray("contacts").length()==0);
            String saved=new String(java.nio.file.Files.readAllBytes(new java.io.File(getTargetContext().getFilesDir(),"state.json").toPath()),java.nio.charset.StandardCharsets.UTF_8);
            check("H06 contact names and phone numbers never enter preferences",!saved.contains("Friend")&&!saved.contains("5550100"));
            settings("Contact search");tap("Enable");enter("cafe");tap("Close");
        }
        result.putString("checks",checks.toString());finish(Activity.RESULT_OK,result);
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("checks",checks.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));finish(Activity.RESULT_CANCELED,result);}}
}
