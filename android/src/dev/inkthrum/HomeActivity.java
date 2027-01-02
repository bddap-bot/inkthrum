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
    private long personalProfileSerial;
    private EditText query;
    private TextView message, writingPrompt, correctionHint, drawerTitle, queryLabel;
    private String heardPhrase="", shownView="";
    private AbsListView list;
    private LinearLayout root, body, queryBar, letters, heading, navigation, dateTime, contextHeader;
    private TextClock clock, date;
    private InkSurface ink;
    private TextView inkQuery;
    private Button widgetsButton, settingsButton, typeButton, homeButton, appsButton, editButton, alphabetButton, webButton;
    private LinearLayout favoriteDock, voiceBar;
    private boolean showingSpeech;
    private JSONArray sections = new JSONArray();
    private String webUrl = "";
    private boolean feedbackRequired;
    private boolean largeScreen, landscape, largeText;
    private int rowHeight, iconSize, surface;
    private boolean updatingQuery;
    private final Map<String, LauncherActivityInfo> activities = new HashMap<>();
    private final android.util.LruCache<String, Drawable> icons = new android.util.LruCache<>(96);
    private JSONArray rows = new JSONArray();
    private OfflineSpeech speech;
    LocationContext locationContext;
    ContactAccess contactAccess;
    CalendarAccess calendarAccess;
    MediaAccess mediaAccess;
    WidgetAccess widgetAccess;
    WeatherAccess weatherAccess;
    private ProfileAccess profileAccess;
    private LinearLayout mediaHeader, composition;
    private boolean framedIcons;
    private Button eventHeader,weatherHeader;
    private Button contactsButton;
    private long activeSpeechSession;
    private int foreground;
    int background, accent;
    private boolean ready;
    private boolean allApps;
    private boolean permissionRequestPending;
    private String permissionNotice = "";

    JSONObject object(Object... values) {
        JSONObject result = new JSONObject();
        try { for (int i = 0; i < values.length; i += 2) result.put((String) values[i], values[i + 1]); }
        catch (JSONException error) { throw new IllegalArgumentException(error); }
        return result;
    }
    JSONObject event(String action, Object... values) {
        JSONObject request = object(values);
        try { request.put("action", action); return new JSONObject(call(request.toString())); }
        catch (Exception error) { return object("message", "Launcher could not complete this action. Please try again."); }
    }
    private long now() { return System.currentTimeMillis() / 1000; }
    private int hour() { return Calendar.getInstance().get(Calendar.HOUR_OF_DAY); }
    int dp(float value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    private int textControlHeight(TextView view) {
        Paint.FontMetricsInt metrics = view.getPaint().getFontMetricsInt();
        return Math.max(dp(48), metrics.bottom - metrics.top + view.getPaddingTop() + view.getPaddingBottom());
    }
    TextView text(String content, int size) {
        TextView view = new TextView(this); view.setText(content); view.setTextSize(size);
        view.setTextColor(foreground);
        if (size >= 20) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }
    Button button(String title, View.OnClickListener click) {
        Button view = new Button(this); view.setText(title); view.setAllCaps(false); view.setLetterSpacing(0);
        view.setTextColor(accent); view.setMinHeight(dp(48)); view.setMinWidth(dp(48)); view.setMinimumWidth(dp(48));
        view.setStateListAnimator(null); view.setElevation(0);
        view.setPadding(dp(12), dp(4), dp(12), dp(4));
        GradientDrawable shape = new GradientDrawable(); shape.setCornerRadius(dp(24)); shape.setColor(background);
        view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x226a9e83), shape, null)); view.setOnClickListener(click);
        return view;
    }
    private void navigationItem(Button item, int icon) {
        item.setPadding(dp(4), dp(4), dp(4), dp(4));
        if (largeText || landscape) return;
        item.setCompoundDrawablesRelativeWithIntrinsicBounds(0, icon, 0, 0);
        item.setCompoundDrawablePadding(dp(2));
        item.setTextSize(13);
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
        super.onCreate(state);
        foreground = getColor(R.color.ink);
        background = getColor(R.color.paper);
        accent = getColor(R.color.action);
        surface = getColor(R.color.wash);
        landscape = getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
        largeScreen = getResources().getConfiguration().smallestScreenWidthDp >= 720;
        largeText = !largeScreen && getResources().getConfiguration().fontScale > 1.3f;
        Paint.FontMetricsInt rowMetrics = text("", largeScreen ? 24 : 19).getPaint().getFontMetricsInt();
        iconSize = dp(largeScreen ? 48 : 40);
        int contentHeight = Math.max(iconSize, rowMetrics.bottom - rowMetrics.top);
        rowHeight = Math.max(dp(largeScreen ? 80 : 56), contentHeight + 2 * dp(8));
        // Keep an alpha channel even when this Activity starts on solid paper.
        // A later transparent background cannot clear an opaque render surface.
        getWindow().setFormat(android.graphics.PixelFormat.TRANSLUCENT);
        getWindow().setStatusBarColor(background); getWindow().setNavigationBarColor(background);
        getWindow().getDecorView().setSystemUiVisibility(dark ? 0 :
            View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        launcher = getSystemService(LauncherApps.class); users = getSystemService(UserManager.class);
        personalProfileSerial = users.getSerialNumberForUser(android.os.Process.myUserHandle());
        root = new LinearLayout(this) {
            @Override public boolean requestFocus(int direction, android.graphics.Rect previous) {
                if (query != null && query.getVisibility() == View.VISIBLE) return query.requestFocus(direction, previous);
                return super.requestFocus(direction, previous);
            }
            @Override protected void dispatchDraw(Canvas canvas) { super.dispatchDraw(canvas); if (ink != null) ink.drawInk(canvas); }
        }; root.setOrientation(LinearLayout.VERTICAL);
        root.setFocusableInTouchMode(true);
        // A letter can start anywhere: touches no control takes, such as on the writing prompt, go to the ink surface.
        root.setOnTouchListener(this::forwardInk);
        root.setDefaultFocusHighlightEnabled(false);
        int side = dp(largeScreen ? 48 : 20);
        root.setGravity(Gravity.TOP | Gravity.CENTER_HORIZONTAL);
        root.setPadding(side, dp(landscape ? (largeScreen ? 20 : 4) : (largeScreen ? 24 : 12)), side, dp(landscape ? 4 : 12)); root.setBackgroundColor(background);
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets bars = insets.getInsets(android.view.WindowInsets.Type.systemBars());
            int top = dp(landscape ? (largeScreen ? 20 : 4) : (largeScreen ? 24 : 12));
            int bottom = Build.VERSION.SDK_INT >= 35 ? Math.max(bars.bottom, insets.getInsets(android.view.WindowInsets.Type.ime()).bottom) : bars.bottom;
            v.setPadding(side + bars.left, top + bars.top, side + bars.right, dp(landscape ? 4 : 12) + bottom);
            body.setGravity(largeScreen && query.getVisibility() == View.VISIBLE ? Gravity.BOTTOM : Gravity.TOP);
            return insets;
        });
        composition = new LinearLayout(this) {
            @Override protected void onMeasure(int widthSpec, int heightSpec) {
                if (largeScreen) {
                    widthSpec = MeasureSpec.makeMeasureSpec(Math.min(dp(800), MeasureSpec.getSize(widthSpec)), MeasureSpec.EXACTLY);
                }
                super.onMeasure(widthSpec, heightSpec);
            }
        };
        composition.setOrientation(LinearLayout.VERTICAL);
        if (largeScreen) {
            composition.setPadding(dp(8), 0, dp(8), 0);
        }
        root.addView(composition, new LinearLayout.LayoutParams(-1, -1));
        heading = new LinearLayout(this); heading.setGravity(Gravity.CENTER_VERTICAL); heading.setBaselineAligned(false);
        dateTime = new LinearLayout(this); dateTime.setBaselineAligned(false);
        clock = new TextClock(this); clock.setGravity(Gravity.CENTER_VERTICAL); clock.setTextColor(foreground);
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        actionLabel(clock, "Open clock"); clock.setMinHeight(dp(48));
        clock.setOnClickListener(v -> openSystem(new Intent(AlarmClock.ACTION_SHOW_ALARMS)));
        dateTime.addView(clock, new LinearLayout.LayoutParams(-2, -2));
        date = new TextClock(this); date.setTextColor(accent); date.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        date.setSingleLine(true);
        String datePattern = android.text.format.DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEE MMM d");
        date.setFormat12Hour(datePattern); date.setFormat24Hour(datePattern);
        actionLabel(date, "Open calendar"); date.setMinHeight(dp(48)); date.setGravity(Gravity.CENTER_VERTICAL);
        date.setOnClickListener(v -> openSystem(new Intent(Intent.ACTION_VIEW).setDataAndType(
            Uri.withAppendedPath(CalendarContract.CONTENT_URI, "time/" + System.currentTimeMillis()), "time/epoch")));
        dateTime.addView(date, new LinearLayout.LayoutParams(-2, -2));
        heading.addView(dateTime, new LinearLayout.LayoutParams(0, -2, 1));
        drawerTitle=text("All apps",largeScreen?30:24); drawerTitle.setVisibility(View.GONE); drawerTitle.setGravity(Gravity.CENTER_VERTICAL);drawerTitle.setMinHeight(dp(48));
        heading.addView(drawerTitle,new LinearLayout.LayoutParams(0,-2,1));
        settingsButton = button("Customize", v -> settings());settingsButton.setContentDescription("Launcher settings");
        settingsButton.setPadding(dp(8), 0, dp(8), 0);
        int settingsWidth=Math.max(dp(80),(int)Math.ceil(settingsButton.getPaint().measureText("Customize"))+dp(24));
        heading.addView(settingsButton, new LinearLayout.LayoutParams(settingsWidth,textControlHeight(settingsButton)));
        LinearLayout.LayoutParams headerSize = new LinearLayout.LayoutParams(-1, -2);
        composition.addView(heading, headerSize);
        contextHeader = new LinearLayout(this); contextHeader.setOrientation(LinearLayout.VERTICAL);
        composition.addView(contextHeader,new LinearLayout.LayoutParams(-1,-2));
        weatherHeader=button("Weather unavailable · enable in settings",null);weatherHeader.setTextSize(13);
        contextHeader.addView(weatherHeader,new LinearLayout.LayoutParams(-1,-2));
        eventHeader=button("",null);eventHeader.setTextSize(14);eventHeader.setVisibility(View.GONE);
        contextHeader.addView(eventHeader,new LinearLayout.LayoutParams(-1,-2));
        mediaHeader=new LinearLayout(this);mediaHeader.setOrientation(LinearLayout.VERTICAL);mediaHeader.setVisibility(View.GONE);
        contextHeader.addView(mediaHeader,new LinearLayout.LayoutParams(-1,-2));
        body = new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL);
        composition.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        queryBar = new LinearLayout(this); queryBar.setGravity(Gravity.CENTER_VERTICAL); queryBar.setBaselineAligned(false);
        GradientDrawable querySurface = new GradientDrawable(); querySurface.setColor(surface); querySurface.setCornerRadius(dp(16));
        querySurface.setStroke(dp(1), accent);
        queryBar.setBackground(querySurface); queryBar.setPadding(dp(12), 0, dp(4), 0); queryBar.setVisibility(View.GONE);
        Button queryHome = button("‹", v -> home()); queryHome.setTextSize(android.util.TypedValue.COMPLEX_UNIT_DIP, 22); queryHome.setPadding(dp(4), dp(4), dp(4), dp(4));
        queryHome.setContentDescription("Return home"); queryHome.setTooltipText("Home");
        queryHome.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        queryBar.addView(queryHome, new LinearLayout.LayoutParams(dp(48), dp(48)));
        queryLabel = text("Find", 12); queryLabel.setTextColor(accent); queryLabel.setPadding(0, 0, dp(12), 0);
        queryLabel.setVisibility(largeText ? View.GONE : View.VISIBLE);
        queryBar.addView(queryLabel, new LinearLayout.LayoutParams(-2, -2));
        inkQuery = text("", 22); inkQuery.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        inkQuery.setSingleLine(true); inkQuery.setEllipsize(android.text.TextUtils.TruncateAt.END);
        inkQuery.setMinHeight(dp(48)); inkQuery.setGravity(Gravity.CENTER_VERTICAL); inkQuery.setVisibility(View.GONE);
        inkQuery.setOnTouchListener(new WriteThrough());
        actionLabel(inkQuery, "Edit app query"); inkQuery.setOnClickListener(v -> typing());
        queryBar.addView(inkQuery, new LinearLayout.LayoutParams(0, textControlHeight(inkQuery), 1));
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
        queryBar.addView(query, new LinearLayout.LayoutParams(0, textControlHeight(query), 1));
        editButton = button("Edit", v -> { if (query.getVisibility() == View.VISIBLE) closeTyping(); else typing(); });
        editButton.setPadding(dp(8), dp(4), dp(8), dp(4));
        editButton.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        int editWidth = Math.max(dp(64), (int)Math.ceil(editButton.getPaint().measureText("Done")) + dp(16));
        queryBar.addView(editButton, new LinearLayout.LayoutParams(editWidth, textControlHeight(editButton)));
        query.setOnEditorActionListener((v, action, e) -> { closeTyping(); return true; });
        message = text("", 14); message.setTextColor(foreground);
        message.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        message.setPadding(dp(8), dp(8), dp(8), dp(8));
        message.setTextColor(getColor(R.color.secondary));
        if (landscape || largeScreen) {
            GridView grid = new GridView(this); grid.setNumColumns(2); grid.setHorizontalSpacing(dp(16));
            grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH); list = grid;
        } else {
            ListView column = new ListView(this); column.setDividerHeight(0); list = column;
        }
        list.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        list.setVerticalScrollBarEnabled(false);
        list.setAdapter(adapter);
        ink = new InkSurface(); ink.addView(list, new FrameLayout.LayoutParams(-1, -1));
        ink.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> reserveEdges());
        list.setOnItemClickListener((parent, view, position, id) -> launch(rows.optJSONObject(position)));
        list.setOnScrollListener(new AbsListView.OnScrollListener() {
            @Override public void onScrollStateChanged(AbsListView view, int state) { if (state == SCROLL_STATE_TOUCH_SCROLL) ink.scrolled(); }
            @Override public void onScroll(AbsListView view, int first, int visible, int total) { }
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            if (ink.sideways) return false;
            ink.aborted = true;
            JSONObject app = rows.optJSONObject(position);
            onLift(() -> new LauncherSettings(this).appMenu(app));
            return true;
        });
        navigation = new LinearLayout(this); navigation.setGravity(Gravity.CENTER_VERTICAL);
        homeButton = button("Home", v -> home());
        homeButton.setContentDescription("Home suggestions");
        appsButton = button("Apps", v -> drawer()); appsButton.setContentDescription("All apps");
        typeButton = button("Type", v -> typing()); typeButton.setContentDescription("Type an app name");
        widgetsButton=button("Widgets",v->widgetAccess.open());widgetsButton.setContentDescription("Widgets");
        navigationItem(homeButton, R.drawable.ic_home);
        navigationItem(widgetsButton, R.drawable.ic_widgets);
        navigationItem(typeButton, R.drawable.ic_keyboard);
        navigationItem(appsButton, R.drawable.ic_apps);
        FrameLayout homeSlot=new FrameLayout(this);homeSlot.addView(homeButton,new FrameLayout.LayoutParams(-1,-2));homeSlot.addView(widgetsButton,new FrameLayout.LayoutParams(-1,-2));
        navigation.addView(homeSlot, new LinearLayout.LayoutParams(0, -2, 1));
        navigation.addView(typeButton, new LinearLayout.LayoutParams(0, -2, 1));
        navigation.addView(appsButton, new LinearLayout.LayoutParams(0, -2, 1));
        Button talk = button("Hold to talk", v -> notice("Hold this button while speaking, then release. Offline recognition is required."));
        talk.setContentDescription("Hold to talk. Speak an app name and release.");
        talk.setOnTouchListener((v, touch) -> {
            if (touch.getActionMasked() == MotionEvent.ACTION_DOWN) {
                ink.reset(); closeTyping();
                boolean available = true;
                show(event("press", "permission", checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED, "on_device", available));
                v.setPressed(true); return true;
            }
            if (touch.getActionMasked() == MotionEvent.ACTION_UP) {
                v.setPressed(false);
                if (permissionRequestPending) {
                    permissionRequestPending = false;
                    askPermission(new String[]{Manifest.permission.RECORD_AUDIO}, 1);
                } else show(event("release"));
                return true;
            }
            if (touch.getActionMasked() == MotionEvent.ACTION_CANCEL) { permissionRequestPending = false; show(event("cancel")); v.setPressed(false); return true; }
            return true;
        });
        GradientDrawable talkSurface = new GradientDrawable();
        talkSurface.setColor(new ColorStateList(new int[][]{{android.R.attr.state_pressed}, {}},
                new int[]{foreground, accent}));
        talkSurface.setCornerRadius(dp(24));
        talk.setBackground(talkSurface);
        talk.setTextColor(background);
        talk.setTextSize(15);
        talk.setPadding(dp(16), 0, dp(16), 0);
        talk.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_mic, 0, 0, 0);
        talk.setCompoundDrawablePadding(dp(8));
        int talkWidth = (int)Math.ceil(talk.getPaint().measureText("Hold to talk")) + dp(64);
        LinearLayout.LayoutParams talkSize = new LinearLayout.LayoutParams(talkWidth, textControlHeight(talk)); talkSize.setMarginStart(0);
        voiceBar = new LinearLayout(this); voiceBar.setGravity(Gravity.CENTER);
        voiceBar.setPadding(0, dp(landscape ? 0 : 8), 0, dp(landscape ? 0 : 4));
        voiceBar.addView(talk, talkSize);
        LinearLayout.LayoutParams querySize = new LinearLayout.LayoutParams(-1, -2); querySize.topMargin = dp(12);
        body.addView(queryBar, querySize);
        writingPrompt = text("Draw on the list to find an app", largeScreen ? 15 : 14);
        writingPrompt.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        writingPrompt.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_pen, 0, 0, 0);
        writingPrompt.setCompoundDrawablePadding(dp(8));
        writingPrompt.setPadding(0, dp(4), 0, 0);
        writingPrompt.setTextColor(accent); writingPrompt.setGravity(Gravity.CENTER_VERTICAL);
        writingPrompt.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);

        LinearLayout feedback = new LinearLayout(this); feedback.setGravity(Gravity.CENTER_VERTICAL);
        feedback.setOrientation(LinearLayout.VERTICAL);
        LinearLayout corrections = new LinearLayout(this); corrections.setGravity(Gravity.CENTER_VERTICAL);
        correctionHint = text("Draw to add · tap to replace", 13); correctionHint.setPadding(dp(4),0,dp(8),0); correctionHint.setMaxWidth(dp(124)); correctionHint.setVisibility(View.GONE);
        corrections.addView(correctionHint); corrections.addView(letters);
        feedback.addView(corrections); feedback.addView(message, new LinearLayout.LayoutParams(-1, -2));
        body.addView(feedback);
        alphabetButton = button("A–Z ↓", v -> alphabet()); alphabetButton.setContentDescription("Jump to a letter");
        int alphabetWidth=Math.max(dp(64),(int)Math.ceil(alphabetButton.getPaint().measureText("A–Z ↓"))+dp(24));
        heading.addView(alphabetButton, new LinearLayout.LayoutParams(alphabetWidth, textControlHeight(alphabetButton)));
        webButton = button("Search web", v -> { if (!webUrl.isEmpty()) openSystem(new Intent(Intent.ACTION_VIEW, Uri.parse(webUrl))); });
        body.addView(webButton, new LinearLayout.LayoutParams(-1, dp(48)));
        contactsButton=button("Find contact",v->contactAccess.open(query.getText().toString()));
        contactsButton.setVisibility(View.GONE);body.addView(contactsButton,new LinearLayout.LayoutParams(-1,dp(48)));
        body.addView(ink, new LinearLayout.LayoutParams(-1, 0, 1));
        favoriteDock = new LinearLayout(this);
        composition.addView(favoriteDock, new LinearLayout.LayoutParams(-1, -2));
        writingPrompt.setGravity(Gravity.CENTER);
        LinearLayout.LayoutParams promptSize = new LinearLayout.LayoutParams(-2, -2);
        promptSize.gravity = Gravity.CENTER_HORIZONTAL;
        composition.addView(writingPrompt, promptSize);
        LinearLayout controls = new LinearLayout(this);
        boolean compactControls = landscape && !largeScreen;
        controls.setOrientation(compactControls ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        controls.addView(voiceBar, new LinearLayout.LayoutParams(compactControls ? -2 : -1, -2));
        controls.addView(navigation, new LinearLayout.LayoutParams(compactControls ? 0 : -1, -2, compactControls ? 1 : 0));
        composition.addView(controls, new LinearLayout.LayoutParams(-1, -2));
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
        JSONObject initialized=event("init", "path", new java.io.File(getFilesDir(), "state.json").getAbsolutePath(),
            "apps", installed(), "now", now(), "hour", hour(), "retain_input", Boolean.TRUE.equals(getLastNonConfigurationInstance()));
        show(initialized);
        locationContext = new LocationContext(this);
        weatherAccess = new WeatherAccess(this,weatherHeader);
        profileAccess = new ProfileAccess(this,users);
        contactAccess = new ContactAccess(this);
        calendarAccess = new CalendarAccess(this,eventHeader);
        mediaAccess = new MediaAccess(this,mediaHeader);
        widgetAccess = new WidgetAccess(this,state);
        applyAppearance();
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
            if(allApps)show(event("all"));
            else if(!initialized.optBoolean("input_retained"))show(event("search", "query", state.getString("query", "")));
        }
        launcher.registerCallback(changes, handler);
        registerReceiver(screenOff, new android.content.IntentFilter(Intent.ACTION_SCREEN_OFF));
        if (!event("settings").optBoolean("tutorial_seen")) new LauncherSettings(this).tutorial(true);
    }
    private JSONArray installed() {
        JSONArray apps = new JSONArray(); activities.clear(); icons.evictAll();
        for (UserHandle profile : launcher.getProfiles()) {
            try {
                long serial = users.getSerialNumberForUser(profile);
                if (serial < 0) continue;
                boolean available = ProfileAccess.available(users,profile);
                for (LauncherActivityInfo app : launcher.getActivityList(null, profile)) {
                    if (app.getComponentName().getPackageName().equals(getPackageName())) continue;
                    activities.put(serial + ":" + app.getComponentName().flattenToString(), app);
                    apps.put(object("id", object("profile", serial, "component", app.getComponentName().flattenToString()), "label", app.getLabel().toString(), "available", available));
                }
            } catch (SecurityException ignored) { /* Profile is locked or no longer accessible. */ }
        }
        return apps;
    }
    private void hideKeyboard() {
        getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(query.getWindowToken(), 0);
    }
    void openSystem(Intent intent) {
        try { startActivity(intent); }
        catch (RuntimeException error) { notice("No app is available for this action."); }
    }
    private void settings() {
        ink.reset(); closeTyping(); show(event("cancel")); new LauncherSettings(this).open();
    }
    private void drawer() { ink.reset(); closeTyping(); allApps = true; show(event("all")); }
    private void alphabet() {
        String[] labels = new String[sections.length()];
        for (int i=0;i<labels.length;i++) labels[i]=sections.optJSONObject(i).optString("letter");
        new ChoiceDialog(this).setTitle("Jump to a letter").setItems(labels,(d,n)->{
            for(int i=0;i<sections.length();i++) {
                JSONObject section=sections.optJSONObject(i);
                if(labels[n].equals(section.optString("letter"))) { list.setSelection(section.optInt("position")); return; }
            }
            notice("No apps remain under that letter.");
        }).setNegativeButton("Cancel",null).show();
    }
    void manageApp(JSONObject app, boolean uninstall) {
        try {
            JSONObject id=app.getJSONObject("id"); UserHandle profile=users.getUserForSerialNumber(id.getLong("profile"));
            ComponentName component=ComponentName.unflattenFromString(id.getString("component"));
            if(profile==null || component==null) throw new IllegalStateException();
            if(uninstall) {
                if(!profile.equals(android.os.Process.myUserHandle())) { notice("Manage removal in work profile settings."); return; }
                openSystem(new Intent(Intent.ACTION_UNINSTALL_PACKAGE,Uri.parse("package:"+component.getPackageName())));
            } else launcher.startAppDetailsActivity(component,profile,null,null);
        } catch(Exception e) { notice("This app is unavailable."); }
    }
    private void typing() {
        String spoken = showingSpeech ? heardPhrase : null;
        show(event("cancel"));
        if (spoken != null) show(event("search", "query", spoken));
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
        correctionHint.setVisibility(letters.getVisibility());

        clock.setTextSize(landscape && !largeScreen ? 20 : (largeScreen ? 32 : 24)); date.setTextSize(landscape && !largeScreen ? 12 : 14);
        boolean stackDate = !largeScreen && !landscape && getResources().getConfiguration().fontScale > 1.1f;
        dateTime.setOrientation(stackDate ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
        dateTime.setGravity(Gravity.CENTER_VERTICAL);
        date.setPadding(dp(stackDate ? 0 : (landscape ? 8 : 12)), 0, 0, 0);
        boolean compact = !largeScreen && landscape;
        heading.setVisibility(editing || query.length()>0 || showingSpeech ? View.GONE : View.VISIBLE);
        dateTime.setVisibility(allApps ? View.GONE : View.VISIBLE);
        drawerTitle.setVisibility(allApps ? View.VISIBLE : View.GONE);
        settingsButton.setVisibility(allApps ? View.GONE : View.VISIBLE);
        navigation.setVisibility(editing && compact ? View.GONE : View.VISIBLE);
        voiceBar.setVisibility(editing ? View.GONE : View.VISIBLE);
        typeButton.setVisibility(editing ? View.GONE : View.VISIBLE);
        boolean constrainedSearch = compact && (editing || largeText && query.length() > 0);
        contextHeader.setVisibility(constrainedSearch ? View.GONE : View.VISIBLE);
        favoriteDock.setVisibility(editing || showingSpeech || query.length()>0 || allApps
                || favoriteDock.getChildCount()==0 ? View.GONE : View.VISIBLE);
        queryBar.setVisibility(editing || showingSpeech || query.length() > 0 ? View.VISIBLE : View.GONE);
        queryLabel.setText(!showingSpeech?"Find":heardPhrase.isEmpty()?"":"Heard");
        if(showingSpeech&&!editing){inkQuery.setText(heardPhrase.isEmpty()?"Speech":heardPhrase);inkQuery.setVisibility(View.VISIBLE);}
        LinearLayout.LayoutParams querySize = (LinearLayout.LayoutParams) queryBar.getLayoutParams();
        querySize.topMargin = editing && compact ? 0 : dp(12); queryBar.setLayoutParams(querySize);
        editButton.setText(editing ? "Done" : "Edit");
        message.setVisibility((editing && !feedbackRequired) || message.length() == 0 ? View.GONE : View.VISIBLE);
        boolean showHome=allApps || editing || showingSpeech || query.length()>0;
        homeButton.setVisibility(showHome ? View.VISIBLE : View.GONE);widgetsButton.setVisibility(showHome ? View.GONE : View.VISIBLE);
        appsButton.setVisibility(allApps ? View.GONE : View.VISIBLE);
        if(largeScreen && list instanceof GridView)((GridView)list).setNumColumns(allApps?2:1);
        alphabetButton.setVisibility(allApps ? View.VISIBLE : View.GONE);
        webButton.setVisibility(!webUrl.isEmpty() && query.length()>0 ? View.VISIBLE : View.GONE);
        writingPrompt.setText(query.length() == 0 ? "Draw on the list to find an app"
                : letters.getVisibility() == View.VISIBLE && rows.length() > 0
                ? "Other readings included · swipe left to erase"
                : "Draw to add · swipe left to erase");
        writingPrompt.setVisibility(compact || editing || allApps || showingSpeech ? View.GONE : View.VISIBLE);
        body.setGravity(largeScreen && editing ? Gravity.BOTTOM : Gravity.TOP);
        LinearLayout.LayoutParams inkSize = (LinearLayout.LayoutParams) ink.getLayoutParams();
        inkSize.height = largeScreen && editing ? -2 : 0;
        inkSize.weight = largeScreen && editing ? 0 : 1;
        ink.setLayoutParams(inkSize);
        root.requestApplyInsets();
        ink.requestLayout();
    }
    void notice(String text) { message.setText(text); feedbackRequired = true; updateChrome(); }
    private final java.util.Set<android.app.Dialog> dialogs = new java.util.HashSet<>();
    void track(android.app.Dialog dialog) {
        dialogs.add(dialog);
        dialog.setOnDismissListener(d -> dialogs.remove(dialog));
    }
    private void dismissDialogs() {
        for (android.app.Dialog dialog : new java.util.ArrayList<>(dialogs)) dialog.dismiss();
        dialogs.clear();
    }
    private final android.content.BroadcastReceiver screenOff = new android.content.BroadcastReceiver() {
        @Override public void onReceive(android.content.Context context, Intent intent) {
            if (Intent.ACTION_SCREEN_OFF.equals(intent.getAction()) && ready) home();
        }
    };
    // A dialog takes focus. Keep the touch window focused through the
    // final MOVE and UP, including drags that follow a long press.
    private boolean pointerDown;
    private Runnable afterLift;
    void onLift(Runnable open) {
        show(event("cancel"));
        if (pointerDown) afterLift = open;
        else open.run(); // Accessibility and keyboard long clicks.
    }
    private void cancelTouch() {
        pointerDown = false;
        afterLift = null;
        edgeCandidate = edgeGesture = edgeVoid = permissionRequestPending = false;
        root.cancelPendingInputEvents();
        ink.reset();
        if (ready) {
            event("pointer", "held", false);
            show(event("cancel"));
        }
        destroySpeech();
    }
    private void home() {
        dismissDialogs();
        permissionCode = 0;
        permissionGeneration++;
        widgetAccess.abandon();
        cancelTouch();
        permissionNotice = ""; event("dismiss_notices"); closeTyping(); allApps = false; show(event("home", "now", now(), "hour", hour())); }
    void refresh() {
        if (locationContext != null) locationContext.sync();
        if (!event("refresh_allowed", "writing", ink.waiting || ink.drawing).optBoolean("allowed")) return;
        show(event("refresh", "apps", installed()));
        if (allApps) show(event("all"));
        else show(event("current_search", "now", now(), "hour", hour()));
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
            locationContext.sync();
            show(event("launched", "id", id, "now", now(), "hour", hour()));
        } catch (Exception error) { refresh(); notice("This app is unavailable. " + message.getText()); }
    }
    String appLabel(JSONObject app) {
        JSONObject id=app.optJSONObject("id");
        long profile=id==null?app.optLong("profile",personalProfileSerial):id.optLong("profile",personalProfileSerial);
        return (profile==personalProfileSerial?"":"Work · ")+app.optString("label");
    }
    private final BaseAdapter adapter = new BaseAdapter() {
        public int getCount() { return rows.length(); }
        public Object getItem(int position) { return rows.optJSONObject(position); }
        public long getItemId(int position) { return position; }
        public View getView(int position, View reusable, ViewGroup parent) {
            TextView row = reusable instanceof TextView ? (TextView) reusable : text("", largeScreen ? 24 : 19);
            row.setSingleLine(true); row.setEllipsize(android.text.TextUtils.TruncateAt.END);
            JSONObject app = rows.optJSONObject(position); String label = appLabel(app);
            JSONObject id = app.optJSONObject("id");
            String key = id.optLong("profile") + ":" + id.optString("component");
            Drawable icon = icons.get(key);
            if (icon == null) {
                LauncherActivityInfo info = activities.get(key);
                try { if (info != null) icon = info.getBadgedIcon(getResources().getDisplayMetrics().densityDpi); }
                catch (RuntimeException ignored) { }
                if (icon == null) icon = getPackageManager().getDefaultActivityIcon();
                int size = iconSize, inset = framedIcons ? dp(4) : 0;
                // Flatten the badged platform icon once, preserving its profile badge.
                // Row drawing then uses a small bitmap rather than adaptive-icon paths.
                android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(size - 2 * inset, size - 2 * inset, android.graphics.Bitmap.Config.ARGB_8888);
                bitmap.setDensity(getResources().getDisplayMetrics().densityDpi);
                android.graphics.Rect previous = new android.graphics.Rect(icon.getBounds());
                icon.setBounds(0, 0, bitmap.getWidth(), bitmap.getHeight());
                icon.draw(new Canvas(bitmap)); icon.setBounds(previous);
                icon = new android.graphics.drawable.BitmapDrawable(getResources(), bitmap);
                if (framedIcons) {
                    GradientDrawable frame = new GradientDrawable(); frame.setShape(GradientDrawable.OVAL); frame.setColor(surface);
                    icon = new android.graphics.drawable.LayerDrawable(new Drawable[]{frame, new android.graphics.drawable.InsetDrawable(icon, inset)});
                }
                icon.setBounds(0, 0, size, size);
                icons.put(key, icon);
            }
            row.setCompoundDrawablesRelative(icon, null, null, null); row.setCompoundDrawablePadding(dp(16));
            boolean hidden = app.optBoolean("hidden");
            row.setText(hidden ? "Hidden · " + label : label);
            row.setContentDescription("Open " + label + (hidden ? " · Hidden from home and search" : ""));
            row.setMinHeight(rowHeight);
            row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(8), dp(8), dp(8), dp(8)); return row;
        }
    };
    void applyAppearance() {
        JSONObject preferences=event("settings");
        framedIcons=preferences.optBoolean("framed_icons");icons.evictAll();
        boolean wallpaper=preferences.optBoolean("wallpaper");
        if(wallpaper)getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        else getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER);
        getWindow().setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(wallpaper?android.graphics.Color.TRANSPARENT:background));
        root.setBackgroundColor(wallpaper ? (background & 0x00ffffff) | 0x88000000 : android.graphics.Color.TRANSPARENT);
        GradientDrawable card = null;
        if (wallpaper) {
            card = new GradientDrawable(); card.setColor(background); card.setCornerRadius(dp(24));
        }
        composition.setBackground(card);
        int padding=dp(wallpaper?8:0);composition.setPadding(padding,padding,padding,padding);
        composition.setClipToOutline(wallpaper);composition.setElevation(0);
        adapter.notifyDataSetChanged();
    }
    private void show(JSONObject result) {
        if(result.has("contacts_enabled")) contactsButton.setVisibility(result.optBoolean("contacts_enabled")?View.VISIBLE:View.GONE);
        if (result.has("sections")) sections=result.optJSONArray("sections");
        if (result.has("web_url")) webUrl=result.isNull("web_url") ? "" : result.optString("web_url");
        if (result.has("favorites")) {
            favoriteDock.removeAllViews(); JSONArray favorites=result.optJSONArray("favorites");
            for(int i=0;i<favorites.length();i++) {
                JSONObject app=favorites.optJSONObject(i);
                Button favorite=button(appLabel(app),v->launch(app));
                favorite.setTextSize(15);
                favorite.setTextColor(accent);
                favorite.setSingleLine(true);
                favorite.setEllipsize(android.text.TextUtils.TruncateAt.END);
                favorite.setPadding(dp(4), 0, dp(4), 0);
                GradientDrawable fill = new GradientDrawable();
                fill.setColor(surface);
                fill.setCornerRadius(dp(16));
                favorite.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff), fill, null));
                favorite.setContentDescription("Favorite "+appLabel(app));favorite.setEnabled(app.has("id"));
                favorite.setOnLongClickListener(v -> { onLift(() -> new LauncherSettings(this).appMenu(app)); return true; });
                LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(0,dp(48),1);
                if (i > 0) position.setMarginStart(dp(8));
                favoriteDock.addView(favorite,position);
            }

        }
        if (result.has("apps")) {
            showingSpeech = result.has("heard");heardPhrase=result.optString("heard","");
            rows = result.optJSONArray("apps"); adapter.notifyDataSetChanged();
            if (query.getVisibility() == View.VISIBLE) message.setVisibility(rows.length() == 0 ? View.VISIBLE : View.GONE);
        }
        if (result.has("message")) {
            String status = result.optString("message");
            if (status.equals("Suggested apps") || status.equals("Swipe left to erase")) status = "";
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
                    String choiceLabel = value.equals("I") ? "i" : value;
                    Button alternative = button(choiceLabel, v -> { ink.reset(); show(event("correct", "letter", value)); });
                    alternative.setOnTouchListener(new WriteThrough());
                    alternative.setTextSize(15);
                    GradientDrawable choice = new GradientDrawable(); choice.setCornerRadius(dp(10));
                    choice.setColor(surface); choice.setStroke(dp(1), accent);
                    Drawable inset = new android.graphics.drawable.InsetDrawable(choice, dp(4), dp(8), dp(4), dp(8));
                    alternative.setBackground(new RippleDrawable(ColorStateList.valueOf(0x226a9e83), inset, null));
                    alternative.setContentDescription("Change last letter to " + value);
                    LinearLayout.LayoutParams choiceSize = new LinearLayout.LayoutParams(dp(48), textControlHeight(alternative));
                    choiceSize.setMarginEnd(dp(8)); letters.addView(alternative, choiceSize);
                }
            }
        }
        String view = allApps + "\n" + showingSpeech + heardPhrase + "\n" + query.getText();
        if (!view.equals(shownView)) {
            shownView = view;
            // setSelection(0) loses to a refresh that arrives before the next layout; a new adapter forgets the old position.
            if (list.canScrollVertically(-1)) list.setAdapter(adapter);
        }
        updateChrome();
        String effect = result.optString("effect");
        // Opening a system permission window while a pointer is down can strand
        // queued motion events on the old input window. Wait for gesture end.
        if (effect.equals("permission")) permissionRequestPending = true;
        else if (effect.equals("start")) startSpeech(result.optLong("session"), result.optInt("timeout_ms"), result.optInt("tail_ms"));
        else if (effect.equals("stop") && speech != null) {
            handler.removeCallbacks(recordingLimit);
            speech.stop();
            handler.postDelayed(speechTimeout, result.optLong("timeout_ms"));
        }
        else if (effect.equals("cancel")) destroySpeech();
    }
    private void destroySpeech() {
        OfflineSpeech old = speech; speech = null; activeSpeechSession = 0;
        handler.removeCallbacks(speechTimeout);
        handler.removeCallbacks(recordingLimit);
        if (old != null) { old.cancel(); }
    }
    private final Runnable recordingLimit = () -> show(event("release"));
    private final Runnable speechTimeout = () -> { show(event("cancel")); notice("Speech timed out. Try again or type an app name."); };
    private void startSpeech(long session, int recordingMillis, int tailMillis) {
        destroySpeech();
        try {
            activeSpeechSession = session;
            speech = new OfflineSpeech(this, (id, alternatives, error) -> {
                if (activeSpeechSession != id) return;
                ink.reset(); closeTyping(); allApps = false;
                show(event("speech", "session", id, "alternatives", alternatives));
                destroySpeech();
                if (!error.isEmpty()) notice(error);
            });
            speech.start(session, recordingMillis, tailMillis);
            handler.postDelayed(recordingLimit, recordingMillis);
        } catch (RuntimeException error) { show(event("cancel")); destroySpeech(); notice("Microphone could not start. Type or draw an app name."); }
    }

    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data);
        if(widgetAccess!=null)widgetAccess.result(request,result,data);
    }
    private int permissionCode, permissionGeneration;
    void askPermission(String[] names, int kind) {
        permissionGeneration = (permissionGeneration + 1) & 8191;
        permissionCode = permissionGeneration * 8 + kind;
        requestPermissions(names, permissionCode);
    }
    @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(request, permissions, results);
        if (request != permissionCode || permissionCode == 0) return;
        permissionCode = 0;
        request %= 8;
        if (request == 6) { weatherAccess.permissionResult(); return; }
        if (request == 5) { calendarAccess.permissionResult(); return; }
        if (request == 4) { contactAccess.permissionResult(); return; }
        if (request == 3) { locationContext.permissionResult(); return; }
        if (request == 1) {
            permissionNotice = "";
            if (results.length == 0 || results[0] != PackageManager.PERMISSION_GRANTED) {
                permissionNotice = "Microphone denied. Typing and drawing still work. " +
                        (shouldShowRequestPermissionRationale(Manifest.permission.RECORD_AUDIO)
                            ? "Hold to talk again to allow it, or enable it in Android app settings."
                            : "Enable the microphone in Android app settings.");
            }
            // Resuming refreshes the list and clears notices; speak after it.
            int generation = permissionGeneration;
            handler.post(() -> {
                if (generation == permissionGeneration && !isDestroyed())
                    notice(permissionNotice.isEmpty() ? "Microphone allowed. Hold to talk when ready." : permissionNotice);
            });
        }
    }
    @Override public boolean dispatchTouchEvent(MotionEvent event) {
        if (ready && event.getActionMasked() == MotionEvent.ACTION_DOWN) {
            permissionNotice = "";
            pointerDown = true;
            afterLift = null;
            event("pointer", "held", true);
        }
        boolean handled = edgeSwipe(event) || super.dispatchTouchEvent(event);
        int action = event.getActionMasked();
        if (action == MotionEvent.ACTION_POINTER_DOWN) afterLift = null;
        if (ready && (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)) {
            pointerDown = false;
            Runnable open = afterLift;
            afterLift = null;
            if (open != null && action == MotionEvent.ACTION_UP) open.run();
            flushRefresh();
        }
        return handled;
    }
    private float edgeX, edgeY;
    private boolean edgeCandidate, edgeGesture, edgeVoid;
    /** A swipe from the screen edge starts in the margin, outside the list. */
    private boolean edgeSwipe(MotionEvent e) {
        int action = e.getActionMasked();
        float dx = e.getX() - edgeX, dy = e.getY() - edgeY;
        if (action == MotionEvent.ACTION_DOWN) {
            edgeX = e.getX(); edgeY = e.getY(); edgeGesture = false; edgeVoid = false;
            edgeCandidate = ready && !ink.waiting && query.getVisibility() != View.VISIBLE && startsAtEdge();
        } else if (action == MotionEvent.ACTION_POINTER_DOWN) { edgeCandidate = false; edgeVoid = true; }
        else if (edgeCandidate && action == MotionEvent.ACTION_MOVE) {
            if (Math.abs(dy) > ink.slop && Math.abs(dy) >= Math.abs(dx)) edgeCandidate = false;
            else if (Math.abs(dx) > ink.slop && Math.abs(dx) > Math.abs(dy) * 1.5f) {
                edgeCandidate = false; edgeGesture = true;
                MotionEvent cancel = MotionEvent.obtain(e); cancel.setAction(MotionEvent.ACTION_CANCEL);
                super.dispatchTouchEvent(cancel); cancel.recycle();
            }
        }
        if (!edgeGesture) return false;
        if (action == MotionEvent.ACTION_UP) {
            edgeGesture = false;
            if (edgeVoid) return true;
            if (allApps) { if (dx > dp(48)) home(); }
            else if (dx < -dp(48)) drawer();
            else if (dx > dp(48)) widgetAccess.open();
        } else if (action == MotionEvent.ACTION_CANCEL) edgeGesture = false;
        return true;
    }
    /**
     * With gesture navigation the system takes edge swipes as Back unless an app reserves them. It honors the lowest
     * 200 dp, and the whole edge for the default home. Drawer and results keep Back.
     */
    private void reserveEdges() {
        java.util.List<android.graphics.Rect> edges = new java.util.ArrayList<>();
        if (homeButton.getVisibility() != View.VISIBLE) {
            edges.add(new android.graphics.Rect(0, 0, dp(40), root.getHeight()));
            edges.add(new android.graphics.Rect(root.getWidth() - dp(40), 0, root.getWidth(), root.getHeight()));
        }
        root.setSystemGestureExclusionRects(edges);
    }
    private boolean startsAtEdge() {
        int[] at = new int[2], page = new int[2]; ink.getLocationInWindow(at); root.getLocationInWindow(page);
        float x = edgeX - at[0], y = edgeY - at[1], across = edgeX - page[0];
        boolean inside = x >= 0 && x <= ink.getWidth() && y >= 0 && y <= ink.getHeight();
        boolean left = across < root.getPaddingLeft() || inside && x < dp(24);
        boolean right = across > root.getWidth() - root.getPaddingRight() || inside && x > ink.getWidth() - dp(24);
        return left || !allApps && right;
    }
    private final Runnable settleRefresh = () -> { if (ready && event("settled").optBoolean("refresh")) refresh(); };
    private void flushRefresh() { if (event("pointer", "held", false).optBoolean("refresh")) refresh(); }
    @Override protected void onResume() { super.onResume(); if (ready) { profileAccess.start(); weatherAccess.start(); widgetAccess.start(); mediaAccess.start(); calendarAccess.start(); contactAccess.sync(false); locationContext.start(); if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) permissionNotice = ""; refresh(); } }
    @Override protected void onPause() { if (profileAccess != null) profileAccess.stop(); if (weatherAccess != null) weatherAccess.stop(); if (widgetAccess != null) widgetAccess.stop(); if (mediaAccess != null) mediaAccess.stop(); if (calendarAccess != null) calendarAccess.stop(); if (contactAccess != null) contactAccess.close(); if (locationContext != null) locationContext.stop(); cancelTouch(); super.onPause(); }
    @Override protected void onDestroy() { dismissDialogs(); if (ready) unregisterReceiver(screenOff); if (weatherAccess != null) weatherAccess.close(); launcher.unregisterCallback(changes); destroySpeech(); super.onDestroy(); }
    @Override public Object onRetainNonConfigurationInstance() { return ready ? Boolean.TRUE : null; }
    @Override protected void onSaveInstanceState(Bundle out) { out.putString("query", query.getText().toString()); out.putBoolean("all_apps", allApps); out.putString("permission_notice", permissionNotice); if(widgetAccess!=null)widgetAccess.save(out); super.onSaveInstanceState(out); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); home(); }
    private void back() { if (query.getVisibility() == View.VISIBLE) { cancelTouch(); closeTyping(); } else home(); }
    @Override public void onBackPressed() { back(); }

    private boolean forwardInk(View source, MotionEvent e) {
        int[] at = new int[2], page = new int[2]; ink.getLocationInWindow(at); source.getLocationInWindow(page);
        MotionEvent moved = MotionEvent.obtain(e); moved.offsetLocation(page[0] - at[0], page[1] - at[1]);
        boolean handled = ink.dispatchTouchEvent(moved); moved.recycle();
        return handled;
    }

    // A correction or query tap still clicks. Once a drag leaves touch
    // slop, cancel the click and replay its origin on the writing surface.
    private final class WriteThrough implements View.OnTouchListener {
        private float x, y;
        private boolean writing;
        @Override public boolean onTouch(View v, MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                writing = false; x = e.getX(); y = e.getY();
            }
            if (!writing && action == MotionEvent.ACTION_MOVE && e.getPointerCount() == 1
                    && !showingSpeech && Math.hypot(e.getX()-x, e.getY()-y) > ink.slop) {
                writing = true;
                MotionEvent cancel = MotionEvent.obtain(e);
                cancel.setAction(MotionEvent.ACTION_CANCEL); v.onTouchEvent(cancel); cancel.recycle();
                MotionEvent start = MotionEvent.obtain(e.getDownTime(), e.getDownTime(), MotionEvent.ACTION_DOWN, x, y, 0);
                forwardInk(v, start); start.recycle();
            }
            if (!writing) return false;
            forwardInk(v,e);
            return true;
        }
    }

    private final class InkSurface extends FrameLayout {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private JSONArray strokes = new JSONArray(), current;
        private int points;
        private float downX, downY, touchX, touchY;
        private boolean drawing, waiting, overflow, sideways, scrolled, aborted, iconScroll;
        private final int slop = ViewConfiguration.get(HomeActivity.this).getScaledTouchSlop();
        private final Runnable commit = () -> {
            JSONArray complete = strokes; boolean valid = !overflow;
            reset();
            if (valid && complete.length() > 0) { allApps = false; show(event("ink", "strokes", complete)); }
            else if (!valid) notice("Letter too long. Try again with fewer strokes.");
        };
        InkSurface() {
            super(HomeActivity.this);
            paint.setColor(accent); paint.setStrokeWidth(dp(5));
            paint.setStyle(Paint.Style.STROKE); paint.setStrokeCap(Paint.Cap.ROUND); paint.setStrokeJoin(Paint.Join.ROUND);

        }
        void reset() {
            handler.removeCallbacks(commit);
            handler.removeCallbacks(settleRefresh); handler.post(settleRefresh);
            path.reset(); strokes = new JSONArray(); current = null;
            points = 0; drawing = false; waiting = false; overflow = false; aborted = true; list.setAlpha(1f);
            writingPrompt.setText("Draw on the list to find an app"); message.setAlpha(1f); root.invalidate();
        }
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            if (largeScreen && query.getVisibility() == View.VISIBLE) {
                int contentHeight = rowHeight * Math.max(1, Math.min(4, rows.length()));
                heightSpec = MeasureSpec.makeMeasureSpec(Math.min(contentHeight, MeasureSpec.getSize(heightSpec)), MeasureSpec.EXACTLY);
            }
            int height=MeasureSpec.getSize(heightSpec);
            FrameLayout.LayoutParams size=(FrameLayout.LayoutParams)list.getLayoutParams();
            size.height = height < rowHeight ? height : height - height % rowHeight;
            size.width=-1;
            super.onMeasure(widthSpec,heightSpec);
        }
        /** Drawn over the whole page, since a letter can start or end beyond this view. */
        void drawInk(Canvas page) {
            int[] at = new int[2], origin = new int[2]; getLocationInWindow(at); root.getLocationInWindow(origin);
            page.save(); page.translate(at[0] - origin[0], at[1] - origin[1]); page.drawPath(path, paint); page.restore();
        }
        /** A sideways drag is neither a tap nor a long press: end it as a cancel so the row under it does not open. */
        @Override public boolean dispatchTouchEvent(MotionEvent e) {
            int action = e.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) { touchX = e.getX(); touchY = e.getY(); iconScroll = scrolled = sideways = aborted = false; }
            if (action == MotionEvent.ACTION_POINTER_DOWN) aborted = true;
            float dx = Math.abs(e.getX() - touchX);
            if (action == MotionEvent.ACTION_MOVE && !scrolled && dx > slop && dx > Math.abs(e.getY() - touchY)) sideways = true;
            if (action != MotionEvent.ACTION_UP && action != MotionEvent.ACTION_CANCEL) return super.dispatchTouchEvent(e);
            MotionEvent end = MotionEvent.obtain(e);
            if (sideways && (aborted || showingSpeech || allApps || query.getVisibility() == View.VISIBLE)) end.setAction(MotionEvent.ACTION_CANCEL);
            sideways = false;
            boolean handled = super.dispatchTouchEvent(end); end.recycle();
            return handled;
        }
        void scrolled() { scrolled = true; sideways = false; }
        @Override public boolean onInterceptTouchEvent(MotionEvent e) {
            if (allApps || showingSpeech || iconScroll || query.getVisibility() == View.VISIBLE) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                handler.removeCallbacks(commit); downX = e.getX(); downY = e.getY(); drawing = false;
                if (waiting) { begin(); return true; }
            } else if (!aborted && e.getActionMasked() == MotionEvent.ACTION_MOVE && Math.hypot(e.getX()-downX, e.getY()-downY) > slop) {
                // Vertical drags from an icon scroll overflow. Labels and the prompt remain writing surfaces.
                float start = getLayoutDirection() == LAYOUT_DIRECTION_RTL ? getWidth() - downX : downX;
                if (start >= 0 && start < dp(56) && downY >= 0 && downY < getHeight()
                        && Math.abs(e.getY()-downY) > Math.abs(e.getX()-downX)
                        && (list.canScrollVertically(-1) || list.canScrollVertically(1))) {
                    iconScroll = true;
                    return false;
                }
                begin(); movement(e); return true;
            } else if (e.getActionMasked() == MotionEvent.ACTION_CANCEL) reset();
            return false;
        }
        private void begin() {
            if (drawing) return;
            show(event("cancel"));
            drawing = true; closeTyping(); list.setAlpha(0f);
            writingPrompt.setText("Writing · lift to search"); message.setAlpha(0f);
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
            path.lineTo(e.getX(),e.getY()); point(e.getX(),e.getY()); root.invalidate();
        }
        @Override public boolean onTouchEvent(MotionEvent e) {
            if (allApps || showingSpeech || iconScroll || query.getVisibility() == View.VISIBLE) return false;
            if (e.getActionMasked() == MotionEvent.ACTION_CANCEL || e.getPointerCount() > 1) { reset(); return true; }
            if (!drawing && !aborted && e.getActionMasked() == MotionEvent.ACTION_MOVE && Math.hypot(e.getX()-downX, e.getY()-downY) > slop) begin();
            if (!drawing) return true;
            movement(e);
            if (e.getActionMasked() == MotionEvent.ACTION_UP) {
                drawing = false; waiting = true; handler.postDelayed(commit, 420);
            }
            return true;
        }
    }
}
