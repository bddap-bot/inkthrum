package dev.inkthrum.tests;
public class SecondActivity extends android.app.Activity {
    @Override public void onCreate(android.os.Bundle saved) {
        super.onCreate(saved);android.widget.TextView text=new android.widget.TextView(this);text.setText("Second activity launched");text.setTextSize(28);setContentView(text);
    }
}
