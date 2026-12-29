package dev.inkthrum.tests;

import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.widget.TextView;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import org.json.JSONObject;

public final class SpeechDeadlineTests extends PreferenceTests {
    private void action(String action) throws Exception { main(() -> send(action)); }
    private void send(String action) throws Exception {
        Method call = home.getClass().getDeclaredMethod("call", String.class);
        call.setAccessible(true);
        JSONObject request = new JSONObject().put("action", action);
        if (action.equals("press")) request.put("permission", true).put("on_device", true);
        JSONObject response = new JSONObject((String) call.invoke(null, request.toString()));
        Method show = home.getClass().getDeclaredMethod("show", JSONObject.class);
        show.setAccessible(true);
        show.invoke(home, response);
    }
    private boolean stopped(Object speech) throws Exception {
        synchronized (speech) {
            Field field = speech.getClass().getDeclaredField("recorder");
            field.setAccessible(true);
            android.media.AudioRecord recorder = (android.media.AudioRecord) field.get(speech);
            return recorder == null || recorder.getRecordingState() == android.media.AudioRecord.RECORDSTATE_STOPPED;
        }
    }
    @Override public void onStart() {
        Bundle result = new Bundle();
        try {
            home = startActivitySync(new Intent().setClassName("dev.inkthrum", "dev.inkthrum.HomeActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            if (find(getUiAutomation().getRootInActiveWindow(), "Skip") != null) tap("Skip");
            Class<?> adapter = home.getClassLoader().loadClass("dev.inkthrum.OfflineSpeech");
            Field lockField = adapter.getDeclaredField("decoderLock");
            lockField.setAccessible(true);
            Object lock = lockField.get(null);
            try {
                action("press");
                Object tail = field("speech");
                SystemClock.sleep(1000);
                boolean[] capturing = {false};
                main(() -> { send("release"); capturing[0] = !stopped(tail); });
                check("P01 release keeps capturing the end of the word", capturing[0]);
                checkEventually("P01 capture ends shortly after release", () -> stopped(tail));
                action("cancel");
                action("press");
                Object canceled = field("speech");
                action("cancel");
                check("P01 cancel stops the microphone at once", stopped(canceled));
                synchronized (lock) {
                    action("press");
                    Object recording = field("speech");
                    SystemClock.sleep(12000);
                    action("release");
                    checkEventually("Q11 release stops AudioRecord before decoding", () -> stopped(recording));
                    SystemClock.sleep(4000);
                    check("Q11 recording time does not consume decode budget", field("speech") == recording);
                    check("Q11 delayed decode retains finding message", ((TextView) field("message")).getText().toString().contains("Finding matching"));
                    action("cancel");
                }
                synchronized (lock) {
                    action("press");
                    Object recording = field("speech");
                    SystemClock.sleep(16000);
                    checkEventually("Q11 maximum hold stops AudioRecord", () -> stopped(recording));
                    check("Q11 maximum hold starts decoding instead of canceling", field("speech") == recording && ((TextView) field("message")).getText().toString().contains("Finding matching"));
                    action("cancel");
                }
                synchronized (lock) {
                    action("press");
                    action("release");
                    SystemClock.sleep(31000);
                    check("Q11 stuck decode remains bounded", field("speech") == null && ((TextView) field("message")).getText().toString().contains("timed out"));
                }
            } finally { action("cancel"); }
            tap("Launcher settings");
            check("Q11 default home is visible without scrolling", (find(getUiAutomation().getRootInActiveWindow(), "Default home") != null ? node("Default home") : node("Set as default home")).isVisibleToUser());
            result.putString("checks", checks.toString());
            finish(-1, result);
        } catch (Throwable error) {
            result.putString("checks", checks.toString());
            result.putString("failure", error.toString());
            finish(0, result);
        }
    }
}
