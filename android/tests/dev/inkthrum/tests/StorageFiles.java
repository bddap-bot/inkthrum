package dev.inkthrum.tests;

import android.app.*;
import android.os.*;
import android.util.Base64;
import java.io.*;
import java.nio.file.Files;

/** Same-signature test instrumentation; never included in the launcher APK. */
public class StorageFiles extends Instrumentation {
    private Bundle args;
    @Override public void onCreate(Bundle args){super.onCreate(args);this.args=args;start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        String name=args.getString("name"),operation=args.getString("operation");
        if(!"state.json".equals(name)&&!"state.json.tmp".equals(name))throw new IOException("Unexpected state target");
        File root=getTargetContext().getFilesDir(),file=new File(root,name),temporary=new File(root,"state.json.tmp");
        String value="ok";
        switch(operation){
            case "read":value=Base64.encodeToString(Files.readAllBytes(file.toPath()),Base64.NO_WRAP);break;
            case "write":try(FileOutputStream stream=new FileOutputStream(file)){stream.write(Base64.decode(args.getString("body"),Base64.DEFAULT));stream.getFD().sync();}break;
            case "clear_temp":if(temporary.exists()&&!temporary.delete())throw new IOException("Cannot remove temporary path");break;
            case "block_temp":if(!temporary.mkdir())throw new IOException("Cannot block temporary path");break;
            case "temp_exists":value=Boolean.toString(temporary.exists());break;
            case "mode":value=Integer.toOctalString(android.system.Os.stat(file.getPath()).st_mode&0777);break;
            default:throw new IOException("Unknown operation");
        }
        result.putString("value",value);finish(Activity.RESULT_OK,result);
    }catch(Throwable error){result.putString("failure",error.toString());finish(Activity.RESULT_CANCELED,result);}}
}
