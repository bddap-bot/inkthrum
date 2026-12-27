package dev.inkthrum.tests;
public class FixtureActivity extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle saved) {
        super.onCreate(saved);android.widget.TextView text=new android.widget.TextView(this);text.setText("Test Orbit launched");text.setTextSize(28);setContentView(text);
    }
}
