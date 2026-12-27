package dev.inkthrum.tests;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.AbsListView;

/** Read the actual drawer adapter count before frame measurement begins. */
public final class FrameCountTests extends PreferenceTests {
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            tap("All apps");
            node("All apps · alphabetical");
            main(() -> result.putInt("rows", ((AbsListView) field("list")).getAdapter().getCount()));
            finish(Activity.RESULT_OK, result);
        } catch (Throwable error) {
            result.putString("failure", error.toString());
            finish(Activity.RESULT_CANCELED, result);
        }
    }
}
