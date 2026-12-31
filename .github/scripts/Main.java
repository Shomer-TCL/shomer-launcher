package com.example.recentsprobe;
import android.app.Activity;
import android.os.Bundle;
import android.net.Uri;
import android.util.Log;
public class Main extends Activity {
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        try {
            Bundle in = new Bundle();
            in.putStringArray("packages", new String[]{"com.shomer.clock"});
            getContentResolver().call(Uri.parse("content://com.shomer.launcher.recents.v1"),"allowed",null,in);
            Log.e("RecentsProbe","Unexpected provider result");
        } catch (SecurityException e) {
            Log.i("RecentsProbe","DENIED SecurityException");
        } catch (RuntimeException e) {
            Log.e("RecentsProbe","Unexpected "+e.getClass().getName());
        }
        finish();
    }
}
