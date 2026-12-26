package dev.inkthrum;

import android.Manifest;
import android.app.Activity;
import android.app.role.RoleManager;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.LauncherApps;
import android.content.pm.PackageManager;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.UserHandle;
import android.os.UserManager;
import android.speech.RecognitionListener;
import android.speech.RecognizerIntent;
import android.speech.SpeechRecognizer;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import org.json.*;
import java.util.*;

/** Android framework adaptation only. Search, recognition and state live in Rust. */
public final class HomeActivity extends Activity {
    static { System.loadLibrary("inkthrum_android"); }
    private static native String call(String request);
    private final Handler handler = new Handler(Looper.getMainLooper());
    private LauncherApps launcher;
    private UserManager users;
    private EditText query;
    private TextView message;
    private ListView list;
    private LinearLayout letters;
    private InkView ink;
    private JSONArray rows = new JSONArray();
    private SpeechRecognizer speech;
    private long activeSpeechSession;
    private int foreground, background, accent;
    private boolean ready;
    private boolean allApps;
    private boolean permissionRequestPending;
    private String permissionNotice = "";

    private JSONObject object(Object... values) {
        JSONObject result = new JSONObject();
        try { for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]); }
        catch (JSONException error) { throw new IllegalArgumentException(error); }
        return result;
    }
    private JSONObject event(String action, Object... values) {
        JSONObject request = object(values);
        try { request.put("action", action); return new JSONObject(call(request.toString())); }
        catch (Exception error) { return object("message", "Launcher could not complete this action. Please try again."); }
    }
    private long now() { return System.currentTimeMillis() / 1000; }
    private int hour() { return Calendar.getInstance().get(Calendar.HOUR_OF_DAY); }
    private int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private TextView text(String content, int size) {
        TextView view = new TextView(this); view.setText(content); view.setTextSize(size);
        view.setTextColor(foreground); return view;
    }
    private Button button(String title, View.OnClickListener click) {
        Button view = new Button(this); view.setText(title); view.setAllCaps(false);
        view.setTextColor(foreground); view.setMinHeight(dp(48)); view.setOnClickListener(click);
        return view;
    }
    @Override public void onCreate(Bundle state) {
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        setTheme(dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
        foreground = dark ? 0xfff1eee5 : 0xff24332f;
        background = dark ? 0xff18201e : 0xfff7f4ec;
        accent = dark ? 0xffa1d6ba : 0xff276447;
        launcher = getSystemService(LauncherApps.class); users = getSystemService(UserManager.class);
        LinearLayout root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(12), dp(20), dp(12)); root.setBackgroundColor(background);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            v.setPadding(dp(20) + bars.left, dp(12) + bars.top, dp(20) + bars.right, dp(12) + bars.bottom);
            return insets;
        });
        LinearLayout heading = new LinearLayout(this); heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView brand = text("Inkthrum", 30); brand.setTypeface(Typeface.create("serif", Typeface.NORMAL));
        heading.addView(brand, new LinearLayout.LayoutParams(0, -2, 1));
        heading.addView(button("Set home", v -> {
            RoleManager roles = getSystemService(RoleManager.class);
            if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 2);
        })); root.addView(heading);
        TextClock clock = new TextClock(this); clock.setTextSize(16); clock.setTextColor(accent);
        clock.setFormat12Hour("EEE, MMM d · h:mm a"); clock.setFormat24Hour("EEE, MMM d · HH:mm");
        root.addView(clock);
        query = new EditText(this); query.setSingleLine(true); query.setTextSize(20); query.setTextColor(foreground);
        query.setHint("Find an app"); query.setHintTextColor(accent); query.setContentDescription("Find an app");
        query.setMinHeight(dp(56)); query.setSelectAllOnFocus(true);
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(64)});
        root.addView(query);
        message = text("", 14); message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setPadding(0, dp(6), 0, dp(6)); root.addView(message);
        list = new ListView(this); list.setDividerHeight(0); list.setBackgroundColor(background);
        list.setAdapter(adapter); root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        list.setOnItemClickListener((parent, view, position, id) -> launch(rows.optJSONObject(position)));
        letters = new LinearLayout(this); letters.setVisibility(View.GONE); root.addView(letters);
        ink = new InkView(); ink.setVisibility(View.GONE); root.addView(ink, new LinearLayout.LayoutParams(-1, 0, 1));
        LinearLayout navigation = new LinearLayout(this);
        navigation.addView(button("All apps", v -> { query.setText(""); setDrawing(false); hideKeyboard(); allApps = true; show(event("all")); }), new LinearLayout.LayoutParams(0, -2, 1));
        navigation.addView(button("Draw", v -> { setDrawing(ink.getVisibility() != View.VISIBLE); }), new LinearLayout.LayoutParams(0, -2, 1));
        navigation.addView(button("Clear", v -> { setDrawing(false); query.setText(""); home(); }), new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(navigation);
        Button talk = button("Hold to talk", v -> message.setText("Hold this button while speaking, then release. Offline recognition is required."));
        talk.setContentDescription("Hold to talk. Speak an app name and release.");
        talk.setOnTouchListener((v, touch) -> {
            if (touch.getActionMasked() == MotionEvent.ACTION_DOWN) {
                setDrawing(false);
                boolean available = Build.VERSION.SDK_INT >= 31 && SpeechRecognizer.isOnDeviceRecognitionAvailable(this);
                show(event("press", "permission", checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED, "on_device", available));
                v.setPressed(true); return true;
            }
            if (touch.getActionMasked() == MotionEvent.ACTION_UP) {
                v.setPressed(false);
                if (permissionRequestPending) {
                    permissionRequestPending = false;
                    requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
                } else show(event("release"));
                return true;
            }
            if (touch.getActionMasked() == MotionEvent.ACTION_CANCEL) { permissionRequestPending = false; show(event("cancel")); v.setPressed(false); return true; }
            return true;
        }); root.addView(talk);
        setContentView(root);
        show(event("init", "path", new java.io.File(getFilesDir(), "state.json").getAbsolutePath(), "apps", installed(), "now", now(), "hour", hour()));
        ready = true;
        query.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                allApps = false; if (ink.getVisibility() == View.VISIBLE) setDrawing(false); if (s.length() == 0) home(); else show(event("search", "query", s.toString()));
            }
            public void afterTextChanged(Editable s) {}
        });
        if (state != null) { permissionNotice = state.getString("permission_notice", ""); query.setText(state.getString("query", "")); }
        launcher.registerCallback(changes, handler);
    }
    private JSONArray installed() {
        JSONArray apps = new JSONArray();
        for (UserHandle profile : launcher.getProfiles()) {
            try {
                long serial = users.getSerialNumberForUser(profile);
                if (serial < 0) continue;
                for (LauncherActivityInfo app : launcher.getActivityList(null, profile)) {
                    if (app.getComponentName().getPackageName().equals(getPackageName())) continue;
                    apps.put(object("id", object("profile", serial, "component", app.getComponentName().flattenToString()), "label", app.getLabel().toString(), "available", !users.isQuietModeEnabled(profile)));
                }
            } catch (SecurityException ignored) { /* Profile is locked or no longer accessible. */ }
        }
        return apps;
    }
    private void hideKeyboard() {
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(query.getWindowToken(), 0);
    }
    private void setDrawing(boolean drawing) {
        ink.reset();
        ink.setVisibility(drawing ? View.VISIBLE : View.GONE);
        letters.setVisibility(drawing ? View.VISIBLE : View.GONE);
        letters.setMinimumHeight(drawing ? dp(56) : 0);
        list.setVisibility(drawing ? View.GONE : View.VISIBLE);
        if (drawing) {
            ink.requestFocus(); hideKeyboard();
            message.setText("Draw a letter, then tap Use ink");
        }
        else if (ready) {
            if (allApps) show(event("all"));
            else if (query.length() > 0) show(event("search", "query", query.getText().toString()));
            else home();
        }
    }
    private void home() { allApps = false; show(event("home", "now", now(), "hour", hour())); }
    private void refresh() {
        show(event("refresh", "apps", installed()));
        if (allApps) show(event("all"));
        else if (query.length() > 0) show(event("search", "query", query.getText().toString()));
        else home();
    }
    private final LauncherApps.Callback changes = new LauncherApps.Callback() {
        public void onPackageRemoved(String p, UserHandle u) { refresh(); }
        public void onPackageAdded(String p, UserHandle u) { refresh(); }
        public void onPackageChanged(String p, UserHandle u) { refresh(); }
        public void onPackagesAvailable(String[] p, UserHandle u, boolean r) { refresh(); }
        public void onPackagesUnavailable(String[] p, UserHandle u, boolean r) { refresh(); }
    };
    private void launch(JSONObject row) {
        if (row == null) return;
        try {
            JSONObject id = row.getJSONObject("id"); UserHandle profile = users.getUserForSerialNumber(id.getLong("profile"));
            if (profile == null) throw new IllegalStateException();
            launcher.startMainActivity(ComponentName.unflattenFromString(id.getString("component")), profile, null, null);
            show(event("launched", "id", id, "now", now(), "hour", hour()));
        } catch (Exception error) { refresh(); message.setText("This app is unavailable. " + message.getText()); }
    }
    private final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() { return rows.length(); }
        public Object getItem(int position) { return rows.optJSONObject(position); }
        public long getItemId(int position) { return position; }
        public View getView(int position, View reusable, ViewGroup parent) {
            TextView row = reusable instanceof TextView ? (TextView) reusable : text("", 22);
            JSONObject app = rows.optJSONObject(position); String label = app.optString("label");
            JSONObject id = app.optJSONObject("id");
            if (id != null && id.optLong("profile") != users.getSerialNumberForUser(android.os.Process.myUserHandle())) label += " · Work";
            row.setText(label); row.setContentDescription("Open " + label); row.setMinHeight(dp(60));
            row.setPadding(dp(4), dp(12), dp(4), dp(12)); return row;
        }
    };
    private void show(JSONObject result) {
        if (result.has("apps")) { rows = result.optJSONArray("apps"); adapter.notifyDataSetChanged(); }
        if (result.has("message")) message.setText(result.optString("message") + (permissionNotice.isEmpty() ? "" : " · " + permissionNotice));
        if (result.has("letters")) {
            letters.removeAllViews(); JSONArray values = result.optJSONArray("letters");
            for (int i = 0; i < values.length(); ++i) {
                String value = values.optString(i);
                letters.addView(button(value, v -> { setDrawing(false); query.append(value.toLowerCase(Locale.ROOT)); }), new LinearLayout.LayoutParams(0, -2, 1));
            }
        }
        String effect = result.optString("effect");
        // Opening a system permission window while a pointer is down can strand
        // queued motion events on the old input window. Wait for gesture end.
        if (effect.equals("permission")) permissionRequestPending = true;
        else if (effect.equals("start")) startSpeech(result.optLong("session"));
        else if (effect.equals("stop") && speech != null) speech.stopListening();
        else if (effect.equals("cancel")) destroySpeech();
    }
    private void destroySpeech() {
        SpeechRecognizer old = speech; speech = null; activeSpeechSession = 0;
        handler.removeCallbacks(speechTimeout);
        if (old != null) { old.cancel(); old.destroy(); }
    }
    private final Runnable speechTimeout = () -> { show(event("cancel")); message.setText("Speech timed out. Try again or type an app name."); };
    private void startSpeech(long session) {
        destroySpeech();
        if (Build.VERSION.SDK_INT < 31) { show(event("cancel")); return; }
        try {
            speech = SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            activeSpeechSession = session;
            speech.setRecognitionListener(new RecognitionListener() {
                public void onReadyForSpeech(Bundle b) {}
                public void onBeginningOfSpeech() {}
                public void onRmsChanged(float rms) {}
                public void onBufferReceived(byte[] bytes) {}
                public void onEndOfSpeech() {}
                public void onPartialResults(Bundle b) {}
                public void onEvent(int type, Bundle b) {}
                public void onError(int code) { if (activeSpeechSession != session) return; setDrawing(false); show(event("speech", "session", session, "alternatives", new JSONArray())); destroySpeech(); }
                public void onResults(Bundle bundle) {
                    if (activeSpeechSession != session) return;
                    setDrawing(false);
                    ArrayList<String> values = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    show(event("speech", "session", session, "alternatives", values == null ? new JSONArray() : new JSONArray(values)));
                    destroySpeech();
                }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            speech.startListening(intent); handler.postDelayed(speechTimeout, 15000);
        } catch (RuntimeException error) { show(event("cancel")); message.setText("Offline speech could not start. Type or draw an app name."); }
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == 1) {
            permissionNotice = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED ? "" : "Microphone denied. Typing and drawing still work. Enable access in Android app settings to speak.";
            message.setText(permissionNotice.isEmpty() ? "Microphone allowed. Hold to talk when ready." : permissionNotice);
        }
    }
    @Override protected void onResume() { super.onResume(); if (ready) { if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) permissionNotice = ""; refresh(); } }
    @Override protected void onPause() { permissionRequestPending = false; if (ready) show(event("cancel")); destroySpeech(); super.onPause(); }
    @Override protected void onDestroy() { launcher.unregisterCallback(changes); destroySpeech(); super.onDestroy(); }
    @Override protected void onSaveInstanceState(Bundle out) { out.putString("query", query.getText().toString()); out.putString("permission_notice", permissionNotice); super.onSaveInstanceState(out); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setDrawing(false); query.setText(""); home(); }

    private final class InkView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private JSONArray strokes = new JSONArray(), current;
        private int points;
        InkView() { super(HomeActivity.this); setFocusableInTouchMode(true); paint.setColor(accent); paint.setStrokeWidth(dp(3)); paint.setStyle(Paint.Style.STROKE); setContentDescription("Handwriting area. Draw a letter then tap Use ink. Typing is available above."); }
        void reset() { path.reset(); strokes = new JSONArray(); points = 0; letters.removeAllViews(); invalidate(); }
        @Override protected void onDraw(Canvas canvas) { canvas.drawPath(path, paint); }
        @Override public boolean onTouchEvent(MotionEvent e) {
            float x = e.getX(), y = e.getY(), density = getResources().getDisplayMetrics().density;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                if (strokes.length() >= 32) reset();
                current = new JSONArray(); strokes.put(current); path.moveTo(x, y);
            } else if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) { reset(); return true; }
            else path.lineTo(x, y);
            if (current != null && points++ < 2048) current.put(object("x", x / density, "y", y / density));
            invalidate();
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                letters.removeAllViews(); letters.addView(button("Use ink", v -> show(event("ink", "strokes", strokes))));
                letters.addView(button("Erase ink", v -> reset())); performClick();
            }
            return true;
        }
        @Override public boolean performClick() { return super.performClick(); }
    }
}
