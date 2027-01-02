package dev.inkthrum;

import android.Manifest;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import android.text.*;
import android.view.View;
import android.widget.*;
import org.json.*;

/** Framework contact access and native dialogs; Rust holds search and action validation. */
final class ContactAccess {
    private final HomeActivity home;
    private AlertDialog searchDialog, actionDialog;
    private EditText query;
    private ListView list;
    private TextView status;
    private JSONArray rows=new JSONArray();
    ContactAccess(HomeActivity home) { this.home=home; }
    private boolean permitted() { return home.checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED; }
    void settings() {
        new ChoiceDialog(home).setTitle("Contact search")
            .setMessage("Optional: search phone contacts on this device. Contacts stay in memory while in use and are never saved by Inkthrum. Call opens the dialer; Message opens a draft. You confirm in that app.")
            .setPositiveButton("Enable",(d,w)->{
                if(!permitted()) home.askPermission(new String[]{Manifest.permission.READ_CONTACTS},4);
                else enable();
            }).setNeutralButton("Search contacts",(d,w)->open(""))
            .setNegativeButton("Disable",(d,w)->{
                JSONObject result=home.event("preference","change",home.object("op","contacts","enabled",false));
                if(result.has("message")){home.notice(result.optString("message"));return;}
                sync(false);close();home.refresh();
            }).show();
    }
    private void enable() {
        JSONObject result=home.event("preference","change",home.object("op","contacts","enabled",true));
        sync(false);home.refresh();
        if(result.has("message")) home.notice(result.optString("message"));
    }
    void permissionResult() {
        if(permitted()) enable();
        else { sync(true);home.refresh(); }
    }
    void sync(boolean requested) {
        JSONArray entries=new JSONArray();String error="";
        boolean allowed=permitted();
        if(allowed && home.event("settings").optBoolean("contacts_enabled")) {
            try(Cursor c=home.getContentResolver().query(Phone.CONTENT_URI,new String[]{Phone._ID,Phone.DISPLAY_NAME,Phone.NUMBER},null,null,null)) {
                if(c==null) error="Contacts are unavailable. Try again or open the Contacts app.";
                else while(entries.length()<=2000 && c.moveToNext())
                    entries.put(home.object("id",c.getLong(0),"name",c.isNull(1)?"":c.getString(1),"number",c.isNull(2)?"":c.getString(2)));
            } catch(SecurityException denied) {allowed=false;}
              catch(RuntimeException unavailable) {error="Contacts are unavailable. Try again or open the Contacts app.";}
        }
        JSONObject result=home.event("contacts","permission",allowed,"requested",requested,"entries",entries,"error",error);
        if(result.has("message"))
            home.event("contacts","permission",allowed,"requested",requested,"entries",new JSONArray(),
                "error","Contacts could not be refreshed safely. Open the Contacts app.");
        if(!allowed) close();
    }
    void open(String initial) {
        sync(false);
        LinearLayout content=new LinearLayout(home);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(home.dp(24), home.dp(8), home.dp(24), home.dp(8));
        query=new EditText(home);query.setSingleLine(true);query.setHint("Contact name");query.setContentDescription("Contact name");
        query.setHintTextColor(home.accent);
        query.setBackgroundTintList(android.content.res.ColorStateList.valueOf(home.accent));
        query.setFilters(new InputFilter[]{new InputFilter.LengthFilter(64)});
        status=home.text("", 14);status.setTextColor(home.getColor(R.color.secondary));status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        list=new ListView(home);
        content.addView(query);content.addView(status);content.addView(list,new LinearLayout.LayoutParams(-1,-2));
        searchDialog=new ChoiceDialog(home).setTitle("Find contact").setView(content).setNegativeButton("Close",null).create();
        list.setOnItemClickListener((parent,view,position,id)->choose(rows.optJSONObject(position)));
        query.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int c,int n){}
            public void onTextChanged(CharSequence s,int a,int b,int c){render();}
            public void afterTextChanged(Editable e){}
        });
        searchDialog.show();
        searchDialog.getWindow().setLayout(-1, LinearLayout.LayoutParams.WRAP_CONTENT);
        query.setText(initial);render();
    }
    private void render() {
        JSONObject result=home.event("contact_search","query",query.getText().toString());
        rows=result.optJSONArray("contacts");if(rows==null) rows=new JSONArray();
        String[] labels=new String[rows.length()];
        for(int i=0;i<labels.length;i++) {JSONObject row=rows.optJSONObject(i);labels[i]=row.optString("name")+" · "+row.optString("number");}
        list.setAdapter(new ArrayAdapter<String>(home,android.R.layout.simple_list_item_1,labels));
        status.setText(result.optString("message"));
    }
    private void choose(JSONObject row) {
        if(row==null)return;
        long id=row.optLong("id");
        actionDialog=new ChoiceDialog(home).setTitle(row.optString("name"))
            .setItems(new String[]{"Call","Message"},(d,which)->{
                sync(false);
                JSONObject result=home.event("contact_action","id",id,"message",which==1);
                String uri=result.optString("uri");
                if(uri.isEmpty()){status.setText(result.optString("message"));render();return;}
                home.openSystem(new Intent(which==1?Intent.ACTION_SENDTO:Intent.ACTION_DIAL,Uri.parse(uri)));
            }).setNegativeButton("Cancel",null).show();
    }
    void close() {
        if(actionDialog!=null)actionDialog.dismiss();actionDialog=null;
        if(searchDialog!=null)searchDialog.dismiss();searchDialog=null;
        rows=new JSONArray();
    }
}
