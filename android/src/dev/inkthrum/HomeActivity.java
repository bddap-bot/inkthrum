package dev.inkthrum;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.ViewConfiguration;
import android.view.inputmethod.EditorInfo;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.net.Uri;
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
    private AbsListView list;
    private LinearLayout root, body, queryBar, letters, heading, navigation, dateTime;
    private TextClock clock, date;
    private InkSurface ink;
    private TextView inkQuery;
    private Button scribbleButton, appsButton, typeButton, editButton;
    private boolean feedbackRequired;
    private boolean largeScreen, compactLargeScreen, landscape;
    private int rowHeight, surface;
    private boolean updatingQuery;
    private final Map<String, LauncherActivityInfo> activities = new HashMap<>();
    private final Map<String, Drawable> icons = new HashMap<>();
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
        view.setTextColor(accent); view.setMinHeight(dp(48)); view.setMinWidth(dp(48)); view.setMinimumWidth(dp(48));
        view.setStateListAnimator(null); view.setElevation(0);
        view.setPadding(dp(12), dp(4), dp(12), dp(4));
        GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(24)); shape.setColor(background);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x226a9e83), shape, null)); view.setOnClickListener(click);
        return view;
    }
    private Drawable backdrop(boolean dark) {
        return new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path contour = new Path();
            private int opacity = 255;
            @Override public void draw(Canvas canvas) {
                android.graphics.Rect bounds = getBounds();
                float w = bounds.width(), h = bounds.height();
                paint.setColor(background); paint.setAlpha(opacity); canvas.drawRect(bounds, paint);
                contour.reset(); contour.moveTo(0, h * 0.72f);
                contour.cubicTo(w * 0.28f, h * 0.64f, w * 0.64f, h * 0.90f, w, h * 0.74f);
                contour.lineTo(w, h); contour.lineTo(0, h); contour.close();
                paint.setColor(dark ? 0xff203a30 : 0xffe1e8d8); paint.setAlpha(opacity); canvas.drawPath(contour, paint);
                contour.reset(); contour.moveTo(0, h * 0.94f);
                contour.cubicTo(w * 0.36f, h * 0.84f, w * 0.71f, h * 0.99f, w, h * 0.93f);
                contour.lineTo(w, h); contour.lineTo(0, h); contour.close();
                paint.setColor(dark ? 0xff29483b : 0xffccd9c5); paint.setAlpha(opacity); canvas.drawPath(contour, paint);
            }
            @Override public void setAlpha(int value) { opacity = value; invalidateSelf(); }
            @Override public void setColorFilter(android.graphics.ColorFilter filter) { paint.setColorFilter(filter); invalidateSelf(); }
            @Override public int getOpacity() { return android.graphics.PixelFormat.TRANSLUCENT; }
        };
    }
    private void navigationStyle(Button view) {
        android.graphics.drawable.LayerDrawable selected = new android.graphics.drawable.LayerDrawable(new Drawable[]{
            new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT),
            new android.graphics.drawable.ColorDrawable(accent)});
        selected.setLayerWidth(1, dp(48)); selected.setLayerHeight(1, dp(3));
        selected.setLayerGravity(1, Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        android.graphics.drawable.StateListDrawable states = new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_selected}, selected);
        states.addState(new int[]{}, new android.graphics.drawable.ColorDrawable(android.graphics.Color.TRANSPARENT));
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x336a9e83), states, null));
        view.setTextColor(new ColorStateList(new int[][]{new int[]{android.R.attr.state_selected}, new int[]{}}, new int[]{accent, foreground}));
        view.setTextSize(largeScreen ? 15 : 13); view.setSingleLine(true); view.setPadding(dp(4), dp(4), dp(4), dp(4));
    }
    private void actionLabel(View view, String label) {
        view.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.addAction(new android.view.accessibility.AccessibilityNodeInfo.AccessibilityAction(
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK, label));
            }
        });
    }
    @Override public void onCreate(Bundle state) {
        boolean dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        setTheme(dark ? android.R.style.Theme_Material_NoActionBar : android.R.style.Theme_Material_Light_NoActionBar);
        super.onCreate(state);
        foreground = dark ? 0xfff1eee5 : 0xff24332f;
        background = dark ? 0xff18201e : 0xfff7f4ec;
        accent = dark ? 0xffa1d6ba : 0xff276447;
        surface = dark ? 0xff26372f : 0xffe8ede5;
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        largeScreen = getResources().getConfiguration().smallestScreenWidthDp >= 720;
        compactLargeScreen = largeScreen && getResources().getConfiguration().screenHeightDp < 1000;
        Paint.FontMetricsInt rowMetrics = text("", largeScreen ? 28 : 21).getPaint().getFontMetricsInt();
        rowHeight = Math.max(dp(largeScreen ? (compactLargeScreen ? 72 : 80) : 56), rowMetrics.bottom - rowMetrics.top + dp(16));
        getWindow().setStatusBarColor(background); getWindow().setNavigationBarColor(largeScreen ? (dark ? 0xff29483b : 0xffccd9c5) : background);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 :
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        launcher = getSystemService(LauncherApps.class); users = getSystemService(UserManager.class);
        root = new LinearLayout(this) {
            @Override public boolean requestFocus(int direction, android.graphics.Rect previous) {
                if (query != null && query.getVisibility() == View.VISIBLE) return query.requestFocus(direction, previous);
                return super.requestFocus(direction, previous);
            }
        }; root.setOrientation(LinearLayout.VERTICAL);
        root.setFocusableInTouchMode(true);
        root.setDefaultFocusHighlightEnabled(false);
        int side = dp(largeScreen ? 48 : 20);
        root.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        root.setPadding(side, dp(landscape ? (largeScreen ? 20 : 4) : (largeScreen ? (compactLargeScreen ? 24 : 128) : 12)), side, dp(landscape ? 4 : 12)); root.setBackground(largeScreen ? backdrop(dark) : new android.graphics.drawable.ColorDrawable(background));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            int top = dp(landscape ? (largeScreen ? 20 : 4) : (largeScreen ? (compactLargeScreen ? 24 : 128) : 12));
            int bottom = Build.VERSION.SDK_INT >= 35 ? Math.max(bars.bottom, insets.getInsets(android.view.WindowInsets.Type.ime()).bottom) : bars.bottom;
            v.setPadding(side + bars.left, top + bars.top, side + bars.right, dp(landscape ? 4 : 12) + bottom);
            body.setGravity(Gravity.TOP);
            return insets;
        });
        LinearLayout composition = new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                if (largeScreen) {
                    widthSpec = MeasureSpec.makeMeasureSpec(Math.min(dp(760), MeasureSpec.getSize(widthSpec)), MeasureSpec.EXACTLY);
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        composition.setOrientation(LinearLayout.VERTICAL);
        if (largeScreen) {
            GradientDrawable workspace = new GradientDrawable(); workspace.setColor(background);
            workspace.setCornerRadius(dp(28)); workspace.setStroke(dp(1), surface);
            composition.setBackground(workspace); composition.setPadding(dp(24), dp(20), dp(24), dp(20));
        }
        root.addView(composition, new LinearLayout.LayoutParams(-1, largeScreen ? -2 : -1));
        heading = new LinearLayout(this); heading.setGravity(Gravity.TOP);
        dateTime = new LinearLayout(this); dateTime.setOrientation(LinearLayout.VERTICAL);
        clock = new TextClock(this); clock.setTextSize(40); clock.setTextColor(foreground);
        clock.setTypeface(Typeface.create("sans-serif-light", Typeface.NORMAL));
        actionLabel(clock, "Open clock"); clock.setMinHeight(dp(48));
        clock.setOnClickListener(v -> openSystem(new Intent(AlarmClock.ACTION_SHOW_ALARMS)));
        dateTime.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        date = new TextClock(this); date.setTextColor(accent); date.setTextSize(16);
        String datePattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEE MMM d");
        date.setFormat12Hour(datePattern); date.setFormat24Hour(datePattern);
        actionLabel(date, "Open calendar"); date.setMinHeight(dp(48)); date.setGravity(Gravity.CENTER_VERTICAL);
        date.setOnClickListener(v -> openSystem(new Intent(Intent.ACTION_VIEW,
            Uri.withAppendedPath(CalendarContract.CONTENT_URI, "time/" + System.currentTimeMillis()))));
        dateTime.addView(date, new LinearLayout.LayoutParams(-2, -2));
        heading.addView(dateTime, new LinearLayout.LayoutParams(0, -2, 1));
        Button settings = button("⋯", v -> settings()); settings.setTextSize(26); settings.setContentDescription("Launcher settings");
        heading.addView(settings, new LinearLayout.LayoutParams(dp(48), dp(48)));
        LinearLayout.LayoutParams headerSize = new LinearLayout.LayoutParams(-1, -2);
        composition.addView(heading, headerSize);
        body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        composition.addView(body, new LinearLayout.LayoutParams(-1, largeScreen ? -2 : 0, largeScreen ? 0 : 1));
        queryBar = new LinearLayout(this); queryBar.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable querySurface = new GradientDrawable(); querySurface.setColor(surface); querySurface.setCornerRadius(dp(16));
        queryBar.setBackground(querySurface); queryBar.setPadding(dp(12), 0, dp(4), 0); queryBar.setVisibility(View.GONE);
        inkQuery = text("", 22); inkQuery.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        inkQuery.setSingleLine(true); inkQuery.setEllipsize(android.text.TextUtils.TruncateAt.END);
        inkQuery.setMinHeight(dp(48)); inkQuery.setGravity(Gravity.CENTER_VERTICAL); inkQuery.setVisibility(View.GONE);
        actionLabel(inkQuery, "Edit handwriting query"); inkQuery.setOnClickListener(v -> typing());
        queryBar.addView(inkQuery, new LinearLayout.LayoutParams(0, dp(48), 1));
        letters = new LinearLayout(this); letters.setGravity(Gravity.CENTER_VERTICAL); letters.setVisibility(View.GONE);
        letters.setPadding(0, 0, dp(8), 0);
        query = new EditText(this); query.setSingleLine(true); query.setTextSize(22); query.setTextColor(foreground);
        query.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        query.setBackgroundColor(android.graphics.Color.TRANSPARENT); query.setPadding(0, 0, 0, 0);
        query.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        query.setHint("App name"); query.setHintTextColor(accent); query.setContentDescription("Type an app name");
        query.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI | EditorInfo.IME_ACTION_SEARCH);
        query.setMinHeight(dp(48)); query.setSelectAllOnFocus(true); query.setVisibility(View.GONE);
        query.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(1024)});
        queryBar.addView(query, new LinearLayout.LayoutParams(0, dp(48), 1));
        editButton = button("Edit", v -> { if (query.getVisibility() == View.VISIBLE) closeTyping(); else typing(); });
        editButton.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        queryBar.addView(editButton, new LinearLayout.LayoutParams(dp(64), dp(48)));
        query.setOnEditorActionListener((v, action, e) -> { closeTyping(); return true; });
        message = text("", 12); message.setTextColor(dark ? 0xffa7b6ac : 0xff5e7366);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setPadding(0, dp(10), 0, dp(8));
        if (landscape || largeScreen) {
            GridView grid = new GridView(this); grid.setNumColumns(2); grid.setHorizontalSpacing(dp(16));
            grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH); list = grid;
        } else {
            ListView column = new ListView(this); column.setDividerHeight(0); list = column;
        }
        list.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        list.setAdapter(adapter);
        ink = new InkSurface(); ink.addView(list, new FrameLayout.LayoutParams(-1, -1));
        list.setOnItemClickListener((parent, view, position, id) -> launch(rows.optJSONObject(position)));
        navigation = new LinearLayout(this); navigation.setGravity(Gravity.CENTER_VERTICAL);
        scribbleButton = button("Scribble", v -> {
            ink.reset(); boolean wasAll = allApps; allApps = false; closeTyping();
            if (wasAll) show(event("home", "now", now(), "hour", hour()));
        });
        scribbleButton.setContentDescription("Scribble over the home list"); navigationStyle(scribbleButton);
        navigation.addView(scribbleButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        appsButton = button("Apps", v -> { ink.reset(); closeTyping(); allApps = true; show(event("all")); });
        appsButton.setContentDescription("All apps"); navigationStyle(appsButton);
        navigation.addView(appsButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        typeButton = button("Type", v -> typing()); typeButton.setContentDescription("Type an app name"); navigationStyle(typeButton);
        navigation.addView(typeButton, new LinearLayout.LayoutParams(0, dp(48), 1));
        Button talk = button("Hold to talk", v -> notice("Hold this button while speaking, then release. Offline recognition is required."));
        talk.setContentDescription("Hold to talk. Speak an app name and release.");
        talk.setOnTouchListener((v, touch) -> {
            if (touch.getActionMasked() == MotionEvent.ACTION_DOWN) {
                ink.reset(); closeTyping();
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
        });
        GradientDrawable talkSurface = new GradientDrawable(); talkSurface.setColor(android.graphics.Color.TRANSPARENT); talkSurface.setCornerRadius(dp(12)); talkSurface.setStroke(dp(1), accent);
        talk.setBackground(new RippleDrawable(ColorStateList.valueOf(0x336a9e83), talkSurface, null)); talk.setPadding(dp(8), 0, dp(8), 0);
        LinearLayout.LayoutParams talkSize = new LinearLayout.LayoutParams(dp(112), dp(48)); talkSize.setMarginStart(dp(8));
        navigation.addView(talk, talkSize);
        if (landscape && !largeScreen) {
            composition.removeView(heading);
            LinearLayout toolbar = new LinearLayout(this) {
                @Override protected void onMeasure(int widthSpec, int heightSpec) {
                    boolean stacked = MeasureSpec.getSize(widthSpec) < dp(504);
                    int orientation = stacked ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL;
                    if (getOrientation() != orientation) {
                        setOrientation(orientation);
                        heading.setLayoutParams(new LinearLayout.LayoutParams(stacked ? -1 : dp(240), -2));
                        navigation.setLayoutParams(new LinearLayout.LayoutParams(stacked ? -1 : 0, -2, stacked ? 0 : 1));
                    }
                    super.onMeasure(widthSpec, heightSpec);
                }
            }; toolbar.setGravity(Gravity.CENTER_VERTICAL);
            toolbar.addView(heading, new LinearLayout.LayoutParams(dp(240), -2));
            toolbar.addView(navigation, new LinearLayout.LayoutParams(0, -2, 1));
            composition.addView(toolbar, 0, new LinearLayout.LayoutParams(-1, -2));
        } else body.addView(navigation, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout.LayoutParams querySize = new LinearLayout.LayoutParams(-1, -2); querySize.topMargin = dp(12);
        body.addView(queryBar, querySize);
        LinearLayout feedback = new LinearLayout(this); feedback.setGravity(Gravity.CENTER_VERTICAL);
        feedback.addView(letters); feedback.addView(message, new LinearLayout.LayoutParams(0, -2, 1));
        body.addView(feedback); body.addView(ink, new LinearLayout.LayoutParams(-1, -2));
        setContentView(root);
        root.getViewTreeObserver().addOnGlobalLayoutListener(() -> {
            View current = root.findFocus();
            if (query.isShown() && root.hasWindowFocus() && (current == null || current == root)) {
                query.post(() -> {
                    View focused = root.findFocus();
                    if (query.isShown() && query.getWidth() > 0 && query.getHeight() > 0 && root.hasWindowFocus()
                            && (focused == null || focused == root)) query.requestFocus();
                });
            }
        });
        root.requestFocus();
        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::back);
        }
        show(event("init", "path", new java.io.File(getFilesDir(), "state.json").getAbsolutePath(), "apps", installed(), "now", now(), "hour", hour()));
        ready = true;
        query.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                if (updatingQuery) return;
                ink.reset(); allApps = false; show(event("search", "query", s.toString()));
            }
            public void afterTextChanged(Editable s) {}
        });
        if (state != null) {
            permissionNotice = state.getString("permission_notice", "");
            allApps = state.getBoolean("all_apps", false);
            show(allApps ? event("all") : event("search", "query", state.getString("query", "")));
        }
        launcher.registerCallback(changes, handler);
    }
    private JSONArray installed() {
        JSONArray apps = new JSONArray(); activities.clear(); icons.clear();
        for (UserHandle profile : launcher.getProfiles()) {
            try {
                long serial = users.getSerialNumberForUser(profile);
                if (serial < 0) continue;
                for (LauncherActivityInfo app : launcher.getActivityList(null, profile)) {
                    if (app.getComponentName().getPackageName().equals(getPackageName())) continue;
                    activities.put(serial + ":" + app.getComponentName().flattenToString(), app);
                    apps.put(object("id", object("profile", serial, "component", app.getComponentName().flattenToString()), "label", app.getLabel().toString(), "available", !users.isQuietModeEnabled(profile)));
                }
            } catch (SecurityException ignored) { /* Profile is locked or no longer accessible. */ }
        }
        return apps;
    }
    private void hideKeyboard() {
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(query.getWindowToken(), 0);
    }
    private void openSystem(Intent intent) {
        try { startActivity(intent); }
        catch (RuntimeException error) { notice("No app is available for this action."); }
    }
    private void settings() {
        ink.reset(); closeTyping();
        new AlertDialog.Builder(this).setTitle("Home settings")
            .setItems(new String[]{"Set as default home", "Input guide", "Erase last letter"}, (dialog, which) -> {
                if (which == 0) {
                    RoleManager roles = getSystemService(RoleManager.class);
                    if (roles.isRoleAvailable(RoleManager.ROLE_HOME)) startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_HOME), 2);
                } else if (which == 1) {
                    new AlertDialog.Builder(this).setTitle("Find your next app")
                        .setMessage("Draw a large letter over the home list. Pause briefly between letters; results narrow automatically. Swipe left across the list to erase the last letter. Tap a result to open it. Apps opens a scrollable alphabetical list. Type is always available. Hold the talk button to speak when offline recognition is available.")
                        .setPositiveButton("Got it", null).show();
                } else { allApps = false; show(event("erase")); }
            }).setNegativeButton("Close", null).show();
    }
    private void typing() {
        ink.reset(); inkQuery.setVisibility(View.GONE); query.setVisibility(View.VISIBLE);
        letters.setVisibility(View.GONE); feedbackRequired = rows.length() == 0; updateChrome();
        query.requestFocus();
        getSystemService(android.view.inputmethod.InputMethodManager.class).showSoftInput(query, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
    }
    private void closeTyping() {
        hideKeyboard(); query.setVisibility(View.GONE); query.clearFocus();
        inkQuery.setVisibility(query.length() > 0 ? View.VISIBLE : View.GONE);
        updateChrome();
        root.requestFocus();
    }
    private void updateChrome() {
        boolean editing = query.getVisibility() == View.VISIBLE;
        boolean compactHeader = true;
        clock.setTextSize(landscape && !largeScreen ? 20 : (largeScreen ? 32 : 24)); date.setTextSize(landscape && !largeScreen ? 12 : 14);
        dateTime.setOrientation(compactHeader ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        dateTime.setGravity(Gravity.CENTER_VERTICAL);
        date.setPadding(compactHeader ? dp(landscape ? 8 : 12) : 0, 0, 0, 0);
        heading.setVisibility(largeScreen || !editing ? View.VISIBLE : View.GONE);
        boolean compact = !largeScreen && landscape;
        navigation.setVisibility(editing && compact ? View.GONE : View.VISIBLE);
        queryBar.setVisibility(editing || query.length() > 0 ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams querySize = (LinearLayout.LayoutParams) queryBar.getLayoutParams();
        querySize.topMargin = editing && compact ? 0 : dp(12); queryBar.setLayoutParams(querySize);
        editButton.setText(editing ? "Done" : "Edit");
        message.setVisibility((editing && !feedbackRequired) || message.length() == 0 ? View.GONE : View.VISIBLE);
        scribbleButton.setSelected(!editing && !allApps); appsButton.setSelected(allApps && !editing); typeButton.setSelected(editing);
        body.setGravity(Gravity.TOP);
        root.requestApplyInsets();
        ink.requestLayout();
    }
    private void notice(String text) { message.setText(text); feedbackRequired = true; updateChrome(); }
    private void home() { ink.reset(); closeTyping(); allApps = false; show(event("home", "now", now(), "hour", hour())); }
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
        } catch (Exception error) { refresh(); notice("This app is unavailable. " + message.getText()); }
    }
    private final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() { return rows.length(); }
        public Object getItem(int position) { return rows.optJSONObject(position); }
        public long getItemId(int position) { return position; }
        public View getView(int position, View reusable, ViewGroup parent) {
            TextView row = reusable instanceof TextView ? (TextView) reusable : text("", largeScreen ? 28 : 21);
            row.setSingleLine(true); row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            JSONObject app = rows.optJSONObject(position); String label = app.optString("label");
            JSONObject id = app.optJSONObject("id");
            String key = id.optLong("profile") + ":" + id.optString("component");
            if (id.optLong("profile") != users.getSerialNumberForUser(android.os.Process.myUserHandle())) label += " · Work";
            Drawable icon = icons.get(key);
            if (icon == null) {
                LauncherActivityInfo info = activities.get(key);
                try { if (info != null) icon = info.getBadgedIcon(getResources().getDisplayMetrics().densityDpi); }
                catch (RuntimeException ignored) { }
                if (icon == null) icon = getPackageManager().getDefaultActivityIcon();
                icons.put(key, icon);
            }
            icon.setBounds(0, 0, dp(largeScreen ? 48 : 36), dp(largeScreen ? 48 : 36));
            row.setCompoundDrawablesRelative(icon, null, null, null); row.setCompoundDrawablePadding(dp(18));
            row.setText(label); row.setContentDescription("Open " + label); row.setMinHeight(rowHeight);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(8), dp(8), dp(8), dp(8)); return row;
        }
    };
    private void show(JSONObject result) {
        if (result.has("apps")) {
            rows = result.optJSONArray("apps"); adapter.notifyDataSetChanged();
            if (query.getVisibility() == View.VISIBLE) message.setVisibility(rows.length() == 0 ? View.VISIBLE : View.GONE);
        }
        if (result.has("message")) {
            String status = result.optString("message");
            feedbackRequired = !status.isEmpty();
            message.setText(status + (permissionNotice.isEmpty() ? "" : (status.isEmpty() ? "" : " · ") + permissionNotice));
        }
        if (result.has("query")) {
            String value = result.optString("query");
            updatingQuery = true;
            if (!query.getText().toString().equals(value)) { query.setText(value); query.setSelection(query.length()); }
            updatingQuery = false;
            inkQuery.setText(value.length() == 1 && value.charAt(0) >= 'a' && value.charAt(0) <= 'z' && !value.equals("i") ? value.toUpperCase(Locale.ROOT) : value);
            inkQuery.setVisibility(!value.isEmpty() && query.getVisibility() != View.VISIBLE ? View.VISIBLE : View.GONE);
        }
        if (result.has("letters")) {
            letters.removeAllViews(); JSONArray values = result.optJSONArray("letters");
            letters.setVisibility(values.length() > 1 ? View.VISIBLE : View.GONE);
            if (values.length() > 1) {
                for (int i = 0; i < values.length(); ++i) {
                    String value = values.optString(i);
                    if (query.getText().toString().toUpperCase(Locale.ROOT).endsWith(value)) continue;
                    Button alternative = button("Use “" + (value.equals("I") ? "i" : value) + "”", v -> { ink.reset(); show(event("correct", "letter", value)); });
                    alternative.setTextSize(13);
                    GradientDrawable choice = new GradientDrawable(); choice.setCornerRadius(dp(16));
                    choice.setColor(android.graphics.Color.TRANSPARENT); choice.setStroke(dp(1), accent);
                    Drawable inset = new android.graphics.drawable.InsetDrawable(choice, dp(4), dp(8), dp(4), dp(8));
                    alternative.setBackground(new RippleDrawable(ColorStateList.valueOf(0x226a9e83), inset, null));
                    alternative.setContentDescription("Change last letter to " + value);
                    LinearLayout.LayoutParams choiceSize = new LinearLayout.LayoutParams(dp(96), dp(48));
                    choiceSize.setMarginEnd(dp(8)); letters.addView(alternative, choiceSize);
                }
            }
        }
        updateChrome();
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
    private final Runnable speechTimeout = () -> { show(event("cancel")); notice("Speech timed out. Try again or type an app name."); };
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
                public void onError(int code) { if (activeSpeechSession != session) return; ink.reset(); closeTyping(); show(event("speech", "session", session, "alternatives", new JSONArray())); destroySpeech(); }
                public void onResults(Bundle bundle) {
                    if (activeSpeechSession != session) return;
                    ink.reset(); closeTyping();
                    ArrayList<String> values = bundle.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION);
                    show(event("speech", "session", session, "alternatives", values == null ? new JSONArray() : new JSONArray(values)));
                    destroySpeech();
                }
            });
            Intent intent = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            intent.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            intent.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
            speech.startListening(intent); handler.postDelayed(speechTimeout, 15000);
        } catch (RuntimeException error) { show(event("cancel")); notice("Offline speech could not start. Type or draw an app name."); }
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request == 1) {
            permissionNotice = results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED ? "" : "Microphone denied. Typing and drawing still work. Enable access in Android app settings to speak.";
            notice(permissionNotice.isEmpty() ? "Microphone allowed. Hold to talk when ready." : permissionNotice);
        }
    }
    @Override protected void onResume() { super.onResume(); if (ready) { if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) permissionNotice = ""; refresh(); } }
    @Override protected void onPause() { ink.reset(); permissionRequestPending = false; if (ready) show(event("cancel")); destroySpeech(); super.onPause(); }
    @Override protected void onDestroy() { launcher.unregisterCallback(changes); destroySpeech(); super.onDestroy(); }
    @Override protected void onSaveInstanceState(Bundle out) { out.putString("query", query.getText().toString()); out.putBoolean("all_apps", allApps); out.putString("permission_notice", permissionNotice); super.onSaveInstanceState(out); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); home(); }
    private void back() { if (query.getVisibility() == View.VISIBLE) closeTyping(); else home(); }
    @Override public void onBackPressed() { back(); }

    private final class InkSurface extends FrameLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private JSONArray strokes = new JSONArray(), current;
        private int points;
        private float downX, downY;
        private boolean drawing, waiting, overflow;
        private final int slop = ViewConfiguration.get(HomeActivity.this).getScaledTouchSlop();
        private final Runnable commit = () -> {
            JSONArray complete = strokes; boolean valid = !overflow;
            reset();
            if (valid && complete.length() > 0) { allApps = false; show(event("ink", "strokes", complete)); }
            else if (!valid) notice("Letter too long. Try again with fewer strokes.");
        };
        InkSurface() {
            super(HomeActivity.this); paint.setColor(accent); paint.setStrokeWidth(dp(3));
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);

        }
        @Override protected void onMeasure(int width, int height) {
            int columns = landscape || largeScreen ? 2 : 1;
            int desired = ((Math.min(800, rows.length()) + columns - 1) / columns) * rowHeight;
            if (query.getVisibility() != View.VISIBLE) desired = Math.max(dp(168), desired);
            int available = MeasureSpec.getMode(height) == MeasureSpec.UNSPECIFIED ? desired : MeasureSpec.getSize(height);
            super.onMeasure(width, MeasureSpec.makeMeasureSpec(Math.min(available, desired), MeasureSpec.EXACTLY));
        }
        void reset() {
            handler.removeCallbacks(commit); path.reset(); strokes = new JSONArray(); current = null;
            points = 0; drawing = false; waiting = false; overflow = false; list.setAlpha(1f); invalidate();
        }
        @Override protected void dispatchDraw(Canvas canvas) { super.dispatchDraw(canvas); canvas.drawPath(path, paint); }
        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (allApps || query.getVisibility() == View.VISIBLE) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                handler.removeCallbacks(commit); downX = e.getX(); downY = e.getY(); drawing = false;
                if (waiting) { begin(); return true; }
            } else if (e.getActionMasked() == MotionEvent.ACTION_MOVE && Math.hypot(e.getX()-downX, e.getY()-downY) > slop) {
                begin(); movement(e); return true;
            } else if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) reset();
            return false;
        }
        private void begin() {
            if (drawing) return;
            drawing = true; closeTyping(); list.setAlpha(0.18f);
            if (strokes.length() >= 32) { overflow = true; return; }
            current = new JSONArray(); strokes.put(current); path.moveTo(downX, downY); point(downX, downY);
        }
        private void point(float x, float y) {
            if (++points > 2048) { overflow = true; return; }
            float density = getResources().getDisplayMetrics().density;
            if (current != null) current.put(object("x", x/density, "y", y/density));
        }
        private void movement(MotionEvent e) {
            for (int i = 0; i < e.getHistorySize(); ++i) {
                float x = e.getHistoricalX(i), y = e.getHistoricalY(i); path.lineTo(x,y); point(x,y);
            }
            path.lineTo(e.getX(),e.getY()); point(e.getX(),e.getY()); invalidate();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (allApps || query.getVisibility() == View.VISIBLE) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_CANCEL || e.getPointerCount() > 1) { reset(); return true; }
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN && !drawing) {
                downX = e.getX(); downY = e.getY(); begin();
            }
            if (!drawing) return true;
            movement(e);
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                drawing = false; waiting = true; handler.postDelayed(commit, 420);
            }
            return true;
        }
    }
}
