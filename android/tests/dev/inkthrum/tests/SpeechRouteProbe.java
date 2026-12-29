package dev.inkthrum.tests;
import android.app.*;
import android.content.*;
import android.media.*;
import android.os.*;
import android.widget.*;
import android.view.View;
import java.io.*;
import java.lang.reflect.*;
import java.nio.*;
import org.json.*;

public class SpeechRouteProbe extends Instrumentation {
    private String mode, expected, fixture;
    public void onCreate(Bundle args) { super.onCreate(args); mode=args.getString("mode","direct"); expected=args.getString("expected","Settings"); fixture=args.getString("fixture",""); start(); }
    public void onStart() {
        Bundle result=new Bundle();
        try {
            Activity home=startActivitySync(new Intent().setClassName("dev.inkthrum","dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            Class<?> speech=Class.forName("dev.inkthrum.OfflineSpeech",true,home.getClassLoader());
            Class<?> callback=Class.forName("dev.inkthrum.OfflineSpeech$Result",true,home.getClassLoader());
            Constructor<?> constructor=speech.getDeclaredConstructor(Context.class,callback);constructor.setAccessible(true);
            Object adapter=constructor.newInstance(home,Proxy.newProxyInstance(home.getClassLoader(),new Class<?>[]{callback},(proxy,method,args)->null));
            Method copy=speech.getDeclaredMethod("copyAsset",String.class,File.class);copy.setAccessible(true);
            copy.invoke(adapter,"speech",new File(getTargetContext().getFilesDir(),"speech-en-0.15"));
            Method core=home.getClass().getDeclaredMethod("call",String.class);core.setAccessible(true);
            if(fixture.equals("oov")) core.invoke(null,"{\"action\":\"refresh\",\"apps\":[{\"id\":{\"profile\":0,\"component\":\"dev.inkthrum.tests/dev.inkthrum.tests.SpokenAlias\"},\"label\":\"Setings\",\"available\":true}]}");
            Method decode=speech.getDeclaredMethod("decode",String.class,short[].class);decode.setAccessible(true);
            short[] pcm;
            if(mode.equals("direct")) {
                byte[] bytes=java.nio.file.Files.readAllBytes(new File(getTargetContext().getFilesDir(),"probe.pcm").toPath());
                pcm=new short[bytes.length/2];ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(pcm);
            } else {
                pcm=new short[16000*(fixture.equals("batch")?3:6)];
                AudioRecord rec=new AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION,16000,AudioFormat.CHANNEL_IN_MONO,AudioFormat.ENCODING_PCM_16BIT,4096);
                try {
                    rec.startRecording();Bundle ready=new Bundle();ready.putString("ready","recording");sendStatus(1,ready);
                    int used=0;while(used<pcm.length) {int n=rec.read(pcm,used,Math.min(1600,pcm.length-used));if(n<0)throw new IOException("read "+n);used+=n;}
                } finally {rec.stop();rec.release();}
                ByteBuffer bytes=ByteBuffer.allocate(pcm.length*2).order(ByteOrder.LITTLE_ENDIAN);bytes.asShortBuffer().put(pcm);
                java.nio.file.Files.write(new File(getTargetContext().getFilesDir(),"captured.pcm").toPath(),bytes.array());
            }
            int peak=0,nonzero=0;double squares=0;for(short s:pcm){peak=Math.max(peak,Math.abs((int)s));squares+=(double)s*s;if(s!=0)nonzero++;}
            result.putString("metrics","samples="+pcm.length+" peak="+peak+" rms="+Math.sqrt(squares/pcm.length)+" nonzero="+nonzero);
            JSONObject decoded=new JSONObject((String)decode.invoke(null,new File(getTargetContext().getFilesDir(),"speech-en-0.15").getAbsolutePath(),pcm));
            JSONArray alternatives=new JSONArray(); JSONArray hypotheses=decoded.optJSONArray("alternatives");
            if(hypotheses!=null)for(int i=0;i<hypotheses.length();i++)alternatives.put(hypotheses.getJSONObject(i).optString("text"));
            JSONObject started=new JSONObject((String)core.invoke(null,"{\"action\":\"press\",\"permission\":true,\"on_device\":true}"));
            core.invoke(null,"{\"action\":\"release\"}");
            JSONObject response=new JSONObject((String)core.invoke(null,new JSONObject().put("action","speech").put("session",started.getLong("session")).put("alternatives",alternatives).toString()));
            Method show=home.getClass().getDeclaredMethod("show",JSONObject.class);show.setAccessible(true);
            runOnMainSync(()->{try{show.invoke(home,response);}catch(Exception e){throw new RuntimeException(e);}});
            waitForIdleSync();
            Field rowsField=home.getClass().getDeclaredField("rows");rowsField.setAccessible(true);
            JSONArray rows=(JSONArray)rowsField.get(home);
            Field listField=home.getClass().getDeclaredField("list");listField.setAccessible(true);
            AbsListView list=(AbsListView)listField.get(home);
            JSONArray shown=new JSONArray();
            final boolean[] visible={false};
            runOnMainSync(()->{
                for(int i=0;i<list.getChildCount();i++){
                    View row=list.getChildAt(i);
                    if(row instanceof TextView && row.isShown() && row.getGlobalVisibleRect(new android.graphics.Rect()))
                        shown.put(((TextView)row).getText().toString());
                }
                View first=list.getChildAt(0);
                visible[0]=expected.equals("none")?list.getAdapter().getCount()==0:
                    first instanceof TextView && ((TextView)first).getText().toString().equals(expected) && first.isShown();
            });
            boolean matched=expected.equals("none")?rows.length()==0:rows.length()>0 && rows.getJSONObject(0).getString("label").equals(expected);
            result.putString("report",new JSONObject().put("decoded",decoded).put("shown",shown).put("apps",rows).put("expected",expected).put("passed",matched && visible[0]).toString());
            if(!matched || !visible[0])throw new AssertionError("Unexpected speech candidates");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable error){result.putString("failure",error.toString());finish(Activity.RESULT_CANCELED,result);}
    }
}
