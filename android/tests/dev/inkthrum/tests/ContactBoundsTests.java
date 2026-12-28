package dev.inkthrum.tests;

import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.provider.ContactsContract;
import android.provider.ContactsContract.CommonDataKinds.*;
import android.view.accessibility.AccessibilityNodeInfo;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import org.json.*;

/** A rejected provider snapshot must not leave an old phone action usable. */
public class ContactBoundsTests extends PreferenceTests {
    private static final String ACCOUNT="BoundarySynthetic",TYPE="dev.inkthrum.boundary";
    private boolean cleanupOnly;
    @Override public void onCreate(Bundle args){cleanupOnly="true".equals(args.getString("cleanup"));super.onCreate(args);}
    private void providerPermissions(){getUiAutomation().adoptShellPermissionIdentity("android.permission.WRITE_CONTACTS","android.permission.READ_CONTACTS");}
    private void cleanup()throws Exception {
        providerPermissions();
        try {
            Uri raw=ContactsContract.RawContacts.CONTENT_URI.buildUpon().appendQueryParameter(ContactsContract.CALLER_IS_SYNCADAPTER,"true").build();
            getTargetContext().getContentResolver().delete(raw,"account_type=? AND account_name=?",new String[]{TYPE,ACCOUNT});
            try(Cursor c=getTargetContext().getContentResolver().query(ContactsContract.RawContacts.CONTENT_URI,new String[]{"_id"},"account_type=? AND account_name=?",new String[]{TYPE,ACCOUNT},null)){
                if(c==null || c.getCount()!=0)throw new AssertionError("Synthetic fixture cleanup failed");
            }
        }finally{getUiAutomation().dropShellPermissionIdentity();}
    }
    private void append(ArrayList<ContentProviderOperation> ops,String name,String number){
        int raw=ops.size();
        ops.add(ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI).withValue("account_type",TYPE).withValue("account_name",ACCOUNT).build());
        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference("raw_contact_id",raw)
            .withValue("mimetype",StructuredName.CONTENT_ITEM_TYPE).withValue(StructuredName.DISPLAY_NAME,name).build());
        ops.add(ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI).withValueBackReference("raw_contact_id",raw)
            .withValue("mimetype",Phone.CONTENT_ITEM_TYPE).withValue(Phone.NUMBER,number).withValue(Phone.TYPE,Phone.TYPE_MOBILE).build());
    }
    private void insert(String name,String number)throws Exception {
        providerPermissions();try{ArrayList<ContentProviderOperation> ops=new ArrayList<>();append(ops,name,number);
            getTargetContext().getContentResolver().applyBatch(ContactsContract.AUTHORITY,ops);
        }finally{getUiAutomation().dropShellPermissionIdentity();}
    }
    private void oversized()throws Exception {
        String longName=new String(new char[6000]).replace('\0','x');
        providerPermissions();try{
            for(int batch=0;batch<10;batch++){
                ArrayList<ContentProviderOperation> ops=new ArrayList<>();
                for(int row=0;row<20;row++){int index=batch*20+row;append(ops,"Overflow "+index+" "+longName,"55502"+String.format(java.util.Locale.ROOT,"%03d",index));}
                getTargetContext().getContentResolver().applyBatch(ContactsContract.AUTHORITY,ops);
            }
        }finally{getUiAutomation().dropShellPermissionIdentity();}
    }
    private JSONObject providerSnapshot()throws Exception {
        JSONArray entries=new JSONArray();
        try(Cursor c=getTargetContext().getContentResolver().query(Phone.CONTENT_URI,new String[]{Phone._ID,Phone.DISPLAY_NAME,Phone.NUMBER},null,null,null)){
            if(c==null)throw new AssertionError("Provider unavailable");
            while(entries.length()<=2000 && c.moveToNext())entries.put(new JSONObject().put("id",c.getLong(0)).put("name",c.isNull(1)?"":c.getString(1)).put("number",c.isNull(2)?"":c.getString(2)));
        }
        return new JSONObject().put("action","contacts").put("permission",true).put("requested",false).put("entries",entries).put("error","");
    }
    private JSONObject contactSearch()throws Exception {
        final String[] response={null};main(()->{java.lang.reflect.Method call=home.getClass().getDeclaredMethod("call",String.class);call.setAccessible(true);
            response[0]=(String)call.invoke(null,"{\"action\":\"contact_search\",\"query\":\"boundary friend\"}");});return new JSONObject(response[0]);
    }
    private void findContact(String number)throws Exception {
        tap("Find contact");Bundle text=new Bundle();text.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,"boundary friend");
        if(!node("Contact name").performAction(AccessibilityNodeInfo.ACTION_SET_TEXT,text))throw new AssertionError("Contact query rejected");
        node("Boundary Friend · "+number);
    }
    private Intent callChoice()throws Exception {
        final Intent[] opened={null};Instrumentation.ActivityMonitor monitor=new Instrumentation.ActivityMonitor(){
            @Override public ActivityResult onStartActivity(Intent intent){opened[0]=new Intent(intent);return new ActivityResult(Activity.RESULT_OK,null);}
        };
        addMonitor(monitor);try{
            Object access=field("contactAccess");java.lang.reflect.Field action=access.getClass().getDeclaredField("actionDialog");action.setAccessible(true);
            AlertDialog dialog=(AlertDialog)action.get(access);tap("Call");
            long deadline=android.os.SystemClock.uptimeMillis()+10000;
            while(true){final boolean[] showing={false};main(()->showing[0]=dialog.isShowing());if(!showing[0])break;
                if(android.os.SystemClock.uptimeMillis()>=deadline)throw new AssertionError("Contact action did not finish");android.os.SystemClock.sleep(50);}
        }finally{removeMonitor(monitor);}return opened[0];
    }
    @Override public void onStart(){Bundle result=new Bundle();try{
        if(!cleanupOnly){
            cleanup();insert("Boundary Friend","5550100");
            home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));tap("Skip");
            shell("pm grant dev.inkthrum android.permission.READ_CONTACTS");settings("Contact search");tap("Enable");findContact("5550100");
            check("H06 boundary control caches a real provider contact",contactSearch().getJSONArray("contacts").length()==1);
            tap("Boundary Friend · 5550100");cleanup();
            check("H06 removed contact is absent from the provider",!providerSnapshot().toString().contains("Boundary Friend"));
            oversized();JSONObject snapshot=providerSnapshot();int bytes=snapshot.toString().getBytes(StandardCharsets.UTF_8).length;
            result.putInt("provider_request_bytes",bytes);result.putInt("provider_rows",snapshot.getJSONArray("entries").length());
            check("H06 provider control exceeds the JNI request bound",bytes>1024*1024 && snapshot.getJSONArray("entries").length()<=2000);
            Intent stale=callChoice();JSONObject after=contactSearch();
            result.putString("stale_intent",stale==null?"none":stale.toUri(0));result.putString("contacts_after_rejection",after.toString());
            check("H06 rejected refresh removes the deleted contact from search",after.getJSONArray("contacts").length()==0);
            check("H06 rejected refresh prevents the old phone intent",stale==null);
            AccessibilityNodeInfo notice=node("Contacts could not be refreshed safely. Open the Contacts app.");
            check("H06 rejected refresh explains recovery visibly",notice.isVisibleToUser() && "Contacts could not be refreshed safely. Open the Contacts app.".contentEquals(notice.getText()));
            check("H06 request rejection preserves explicit contact consent",state().getBoolean("contacts_enabled"));
            tap("Close");cleanup();insert("Boundary Friend","5550102");findContact("5550102");tap("Boundary Friend · 5550102");
            Intent current=callChoice();
            check("H06 valid refresh recovers only the current phone action",current!=null && Intent.ACTION_DIAL.equals(current.getAction()) && "tel:5550102".equals(current.getDataString()));
            String saved=new String(Files.readAllBytes(new java.io.File(getTargetContext().getFilesDir(),"state.json").toPath()),StandardCharsets.UTF_8);
            check("H06 boundary contact content is not persisted",!saved.contains("Boundary Friend") && !saved.contains("5550100") && !saved.contains("5550102"));
            search("Clock");node("Open Clock");check("H06 app search remains usable after provider rejection");
        }
    }catch(Throwable error){result.putString("failure",error.toString());result.putString("ui",dump(getUiAutomation().getRootInActiveWindow()));}
    finally{try{cleanup();result.putBoolean("fixture_cleanup_verified",true);}catch(Throwable error){result.putString("cleanup_failure",error.toString());}}
        result.putString("checks",checks.toString());finish(result.containsKey("failure")||result.containsKey("cleanup_failure")?Activity.RESULT_CANCELED:Activity.RESULT_OK,result);
    }
}
