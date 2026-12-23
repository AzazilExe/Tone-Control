package com.example.tonecontrol;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputFilter;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

public class MainActivity extends Activity {

    public static final String PREFS_NAME = "tone_control_prefs";
    public static final String KEY_CUSTOM_TEMPLATES = "custom_templates_5band_json";
    public static final String KEY_SELECTED_PRESET_BOTH = "selected_preset_5band_name";
    public static final String KEY_SELECTED_PRESET_LEFT = "selected_preset_5band_name_l";
    public static final String KEY_SELECTED_PRESET_RIGHT = "selected_preset_5band_name_r";
    public static final String KEY_SELECTED_CHANNEL_MODE = "selected_channel_mode";
    private static final String KEY_SWAP_ACTIVE = "swap_lr_active";

    public static final String KEY_MASTER_GAIN_DB = "master_gain_db";
    public static final String KEY_MASTER_GAIN_DB_LEFT = "master_gain_db_l";
    public static final String KEY_MASTER_GAIN_DB_RIGHT = "master_gain_db_r";

    public static final String KEY_CEILING_DB = "ceiling_db";
    public static final String KEY_CEILING_DB_LEFT = "ceiling_db_l";
    public static final String KEY_CEILING_DB_RIGHT = "ceiling_db_r";

    public static final int CHANNEL_MODE_BOTH = 0;
    public static final int CHANNEL_MODE_LEFT = 1;
    public static final int CHANNEL_MODE_RIGHT = 2;

    public static final int BAND_COUNT = 5;
    public static final String[] BAND_KEYS = {"lowest_db", "low_db", "mid_db", "high_db", "highest_db"};
    public static final String[] BAND_KEYS_LEFT = {"lowest_db_l", "low_db_l", "mid_db_l", "high_db_l", "highest_db_l"};
    public static final String[] BAND_KEYS_RIGHT = {"lowest_db_r", "low_db_r", "mid_db_r", "high_db_r", "highest_db_r"};
    public static final float[] BAND_CUTOFF_HZ = {60f, 256f, 1095f, 4680f, 20000f};
    private static final String[] BAND_LABELS = {"Lowest", "Low", "Mid", "High", "Highest"};

    public static final int MIN_DB = -16;
    public static final int MAX_DB = 16;
    public static final int MIN_CEILING_DB = -16;
    public static final int MAX_CEILING_DB = 0;

    private static final class RowHolder {
        PillSliderView slider;
        LinearLayout pill;
        EditText edit;
        TextView unit;
        boolean updating;
    }

    private SharedPreferences prefs;
    private int currentChannelMode = CHANNEL_MODE_BOTH;
    private boolean openingPresets = false;
    private TextView btnChannelL, btnChannelLR, btnChannelR;
    private ImageButton btnSwap;
    private TextView textSelectedPreset;

    private final RowHolder gainRow = new RowHolder();
    private final RowHolder thresholdRow = new RowHolder();
    private final RowHolder[] bandRows = new RowHolder[BAND_COUNT];

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().setStatusBarColor(Ui.BG_SCREEN);
        getWindow().setNavigationBarColor(Ui.BG_SCREEN);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);
        ensureChannelPrefsInitialized();
        buildUi();
        refreshUiForCurrentChannel();
        requestBatteryOptimizationExemptionIfNeeded();
        applyAndEnsureBackgroundService();
    }

    @Override
    protected void onResume() {
        super.onResume();
        openingPresets = false;
        currentChannelMode = prefs.getInt(KEY_SELECTED_CHANNEL_MODE, CHANNEL_MODE_BOTH);
        updateChannelChips();
        updateSwapButton();
        refreshUiForCurrentChannel();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!openingPresets && !isChangingConfigurations()) {
            finishAndRemoveTask();
            android.os.Process.killProcess(android.os.Process.myPid());
        }
    }



    @Override
    protected void onPause() {
        super.onPause();
        SharedPreferences.Editor ed = prefs.edit();
        for (int b = 0; b < BAND_COUNT; b++) {
            writeBand(ed, b, clampDb(bandRows[b].slider.getValue()));
        }
        writeMasterGain(ed, clampDb(gainRow.slider.getValue()));
        writeCeiling(ed, clampCeilingDb(thresholdRow.slider.getValue()));
        ed.commit();
    }

    private void buildUi() {
        int p16 = Ui.dp(this, 16);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.BG_SCREEN);

        // Top bar
        LinearLayout topBar = new LinearLayout(this);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(p16, 0, p16, 0);
        topBar.setLayoutParams(Ui.lp(-1, Ui.dp(this, 64)));

        ImageButton btnBack = new ImageButton(this);
        btnBack.setBackground(Ui.oval(Ui.BG_BACK));
        btnBack.setImageDrawable(Ui.icon(Ui.IC_BACK, Ui.TEXT_PRI));
        int p9 = Ui.dp(this, 9);
        btnBack.setPadding(p9, p9, p9, p9);
        btnBack.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        btnBack.setOnClickListener(v -> finish());
        topBar.addView(btnBack, Ui.lp(Ui.dp(this, 40), Ui.dp(this, 40)));

        TextView title = new TextView(this);
        title.setText("Tone Control");
        title.setTextColor(Ui.TEXT_PRI);
        title.setTextSize(21f);
        LinearLayout.LayoutParams tLp = Ui.lp(0, -2, 1f);
        tLp.setMarginStart(p16);
        topBar.addView(title, tLp);

        // Segmented channel pill (L | LR | R)
        LinearLayout chPill = new LinearLayout(this);
        chPill.setBackground(Ui.rect(this, Ui.BG_CH_PILL, 24));
        chPill.setGravity(Gravity.CENTER_VERTICAL);
        int p4 = Ui.dp(this, 4);
        chPill.setPadding(p4, p4, p4, p4);
        btnChannelL = makeChChip("L", 13f, CHANNEL_MODE_LEFT);
        btnChannelLR = makeChChip("LR", 12f, CHANNEL_MODE_BOTH);
        btnChannelR = makeChChip("R", 13f, CHANNEL_MODE_RIGHT);
        chPill.addView(btnChannelL);
        chPill.addView(btnChannelLR);
        chPill.addView(btnChannelR);
        topBar.addView(chPill, Ui.lp(-2, Ui.dp(this, 44)));

        btnSwap = new ImageButton(this);
        updateSwapButton();
        int p10 = Ui.dp(this, 10);
        btnSwap.setPadding(p10, p10, p10, p10);
        btnSwap.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        btnSwap.setOnClickListener(v -> swapLeftRight());
        LinearLayout.LayoutParams swLp = Ui.lp(Ui.dp(this, 44), Ui.dp(this, 44));
        swLp.setMarginStart(Ui.dp(this, 6));
        topBar.addView(btnSwap, swLp);
        root.addView(topBar);

        // Scrollable content
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(p16, p4, p16, Ui.dp(this, 24));

        // Preset Card
        LinearLayout presetCard = new LinearLayout(this);
        presetCard.setBackground(Ui.rect(this, Ui.BG_CARD, 20));
        presetCard.setGravity(Gravity.CENTER_VERTICAL);
        presetCard.setPadding(Ui.dp(this, 18), 0, p16, 0);
        presetCard.setOnClickListener(v -> { openingPresets = true; startActivity(new Intent(this, PresetActivity.class)); });

        ImageView eqIc = new ImageView(this);
        eqIc.setImageDrawable(Ui.icon(Ui.IC_EQ_BARS, Ui.ACCENT));
        presetCard.addView(eqIc, Ui.lp(Ui.dp(this, 24), Ui.dp(this, 24)));

        LinearLayout presetTexts = new LinearLayout(this);
        presetTexts.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams ptLp = Ui.lp(0, -2, 1f);
        ptLp.setMarginStart(p16);
        TextView presetLbl = new TextView(this);
        presetLbl.setText("Preset");
        presetLbl.setTextColor(Ui.TEXT_SEC);
        presetLbl.setTextSize(12f);
        textSelectedPreset = new TextView(this);
        textSelectedPreset.setTextColor(Ui.TEXT_PRI);
        textSelectedPreset.setTextSize(16f);
        textSelectedPreset.setSingleLine(true);
        presetTexts.addView(presetLbl);
        presetTexts.addView(textSelectedPreset);
        presetCard.addView(presetTexts, ptLp);

        ImageView chev = new ImageView(this);
        chev.setImageDrawable(Ui.icon(Ui.IC_CHEVRON, Ui.TEXT_SEC));
        presetCard.addView(chev, Ui.lp(Ui.dp(this, 20), Ui.dp(this, 20)));
        content.addView(presetCard, Ui.lp(-1, Ui.dp(this, 68)));

        content.addView(Ui.space(this, 14));

        // Panel 1: Gain & Threshold
        LinearLayout dynCard = makeCard();
        addSliderRow(dynCard, gainRow, "Gain", MIN_DB, MAX_DB, "-16", "+16", false, val -> {
            SharedPreferences.Editor ed = prefs.edit();
            writeMasterGain(ed, val);
            ed.apply();
            applyAndEnsureBackgroundService();
        });
        dynCard.addView(Ui.space(this, 12));
        addSliderRow(dynCard, thresholdRow, "Threshold", MIN_CEILING_DB, MAX_CEILING_DB, "-16", "0", false, val -> {
            SharedPreferences.Editor ed = prefs.edit();
            writeCeiling(ed, val);
            ed.apply();
            applyAndEnsureBackgroundService();
        });
        content.addView(dynCard, Ui.lp(-1, -2));

        content.addView(Ui.space(this, 14));

        // Panel 2: 5-Band EQ
        LinearLayout eqCard = makeCard();

        for (int b = 0; b < BAND_COUNT; b++) {
            if (b > 0) eqCard.addView(Ui.space(this, 12));
            bandRows[b] = new RowHolder();
            final int idx = b;
            addSliderRow(eqCard, bandRows[b], BAND_LABELS[b], MIN_DB, MAX_DB, "-16", "+16", true, val -> {
                SharedPreferences.Editor ed = prefs.edit();
                writeBand(ed, idx, val);
                ed.apply();
                applyAndEnsureBackgroundService();
            });
        }
        content.addView(eqCard, Ui.lp(-1, -2));



        scroll.addView(content, new ViewGroup.LayoutParams(-1, -2));
        root.addView(scroll, Ui.lp(-1, 0, 1f));
        setContentView(root);

        currentChannelMode = prefs.getInt(KEY_SELECTED_CHANNEL_MODE, CHANNEL_MODE_BOTH);
        updateChannelChips();
    }

    private LinearLayout makeCard() {
        int p16 = Ui.dp(this, 16);
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(Ui.rect(this, Ui.BG_CARD, 20));
        card.setPadding(p16, p16, p16, p16);
        return card;
    }

    private TextView makeChChip(String label, float sp, int mode) {
        TextView tv = new TextView(this);
        tv.setText(label);
        tv.setTextSize(sp);
        tv.setTypeface(null, Typeface.BOLD);
        tv.setGravity(Gravity.CENTER);
        int sz = Ui.dp(this, 36);
        tv.setLayoutParams(Ui.lp(sz, sz));
        tv.setOnClickListener(v -> {
            if (currentChannelMode == mode) return;
            currentChannelMode = mode;
            prefs.edit().putInt(KEY_SELECTED_CHANNEL_MODE, mode).commit();
            updateChannelChips();
            refreshUiForCurrentChannel();
        });
        return tv;
    }

    private void updateChannelChips() {
        styleCh(btnChannelL, currentChannelMode == CHANNEL_MODE_LEFT);
        styleCh(btnChannelLR, currentChannelMode == CHANNEL_MODE_BOTH);
        styleCh(btnChannelR, currentChannelMode == CHANNEL_MODE_RIGHT);
    }

    private void styleCh(TextView tv, boolean active) {
        tv.setBackground(active ? Ui.oval(Ui.ACCENT) : null);
        tv.setTextColor(active ? Ui.CH_DARK : Ui.TEXT_CH_OFF);
    }

    private interface IntConsumer {
        void accept(int val);
    }

    private void addSliderRow(
            LinearLayout parent,
            RowHolder h,
            String label,
            int min,
            int max,
            String minStr,
            String maxStr,
            boolean isBand,
            IntConsumer onSave
    ) {
        LinearLayout top = new LinearLayout(this);
        top.setGravity(Gravity.CENTER_VERTICAL);

        TextView tvLabel = new TextView(this);
        tvLabel.setText(label);
        tvLabel.setTextColor(Ui.TEXT_PRI);
        tvLabel.setTextSize(15f);
        top.addView(tvLabel, Ui.lp(0, -2, 1f));

        LinearLayout pill = new LinearLayout(this);
        pill.setGravity(Gravity.CENTER);
        pill.setMinimumWidth(Ui.dp(this, 52));
        pill.setPadding(Ui.dp(this, 10), 0, Ui.dp(this, 10), 0);

        EditText edit = new EditText(this);
        edit.setBackground(null);
        edit.setGravity(Gravity.END);
        edit.setHint("0");
        edit.setImeOptions(EditorInfo.IME_ACTION_DONE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            edit.setImportantForAutofill(EditText.IMPORTANT_FOR_AUTOFILL_NO);
        }
        edit.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_SIGNED);
        edit.setFilters(new InputFilter[]{new InputFilter.LengthFilter(3)});
        edit.setPadding(0, 0, 0, 0);
        edit.setSingleLine(true);
        edit.setTextSize(12f);

        TextView unit = new TextView(this);
        unit.setText("dB");
        unit.setTextSize(12f);
        LinearLayout.LayoutParams uLp = Ui.lp(-2, -2);
        uLp.setMarginStart(Ui.dp(this, 3));
        pill.addView(edit);
        pill.addView(unit, uLp);
        top.addView(pill, Ui.lp(-2, Ui.dp(this, 24)));
        parent.addView(top);

        LinearLayout slRow = new LinearLayout(this);
        slRow.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams slRowLp = Ui.lp(-1, -2);
        slRowLp.topMargin = Ui.dp(this, 4);

        int w26 = Ui.dp(this, 26);
        TextView tvMin = new TextView(this);
        tvMin.setText(minStr);
        tvMin.setTextColor(Ui.TEXT_SEC);
        tvMin.setTextSize(12f);
        tvMin.setGravity(Gravity.START);
        slRow.addView(tvMin, Ui.lp(w26, -2));

        PillSliderView slider = new PillSliderView(this);
        slider.setRange(min, max);
        slRow.addView(slider, Ui.lp(0, -2, 1f));

        TextView tvMax = new TextView(this);
        tvMax.setText(maxStr);
        tvMax.setTextColor(Ui.TEXT_SEC);
        tvMax.setTextSize(12f);
        tvMax.setGravity(Gravity.END);
        slRow.addView(tvMax, Ui.lp(w26, -2));

        parent.addView(slRow, slRowLp);

        h.slider = slider;
        h.pill = pill;
        h.edit = edit;
        h.unit = unit;

        slider.setOnValueChangeListener((value, fromUser) -> {
            if (h.updating || !fromUser) return;
            int clamped = Math.max(min, Math.min(max, value));
            onSave.accept(clamped);
            setRowUi(h, clamped, false);
        });

        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {
                if (h.updating) return;
                Integer parsed = parseDbInput(s.toString());
                if (parsed != null) {
                    int clamped = Math.max(min, Math.min(max, parsed));
                    h.updating = true;
                    slider.setValue(clamped);
                    if (clamped != parsed) {
                        String t = formatDb(clamped);
                        edit.setText(t);
                        edit.setSelection(t.length());
                    }
                    updatePill(h, clamped);
                    onSave.accept(clamped);
                    h.updating = false;
                }
            }
        });

        Runnable normalize = () -> {
            Integer p = parseDbInput(edit.getText().toString());
            int v = (p != null) ? Math.max(min, Math.min(max, p)) : Math.max(min, Math.min(max, slider.getValue()));
            setRowUi(h, v, true);
            onSave.accept(v);
        };
        edit.setOnEditorActionListener((v, actionId, ev) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                normalize.run();
                edit.clearFocus();
            }
            return false;
        });
        edit.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) normalize.run();
        });
    }

    private void setRowUi(RowHolder h, int val, boolean updateSlider) {
        h.updating = true;
        if (updateSlider) h.slider.setValue(val);
        String txt = formatDb(val);
        h.edit.setText(txt);
        h.edit.setSelection(txt.length());
        updatePill(h, val);
        h.updating = false;
    }

    private void updatePill(RowHolder h, int val) {
        boolean active = (val != 0);
        h.pill.setBackground(Ui.rect(this, active ? Ui.BG_PILL_ACT : Ui.BG_PILL, 14));
        int tc = active ? Ui.TEXT_PILL_ACT : Ui.TEXT_SEC;
        h.edit.setTextColor(tc);
        h.unit.setTextColor(tc);
    }

    private void writeBand(SharedPreferences.Editor ed, int b, int v) {
        if (currentChannelMode == CHANNEL_MODE_LEFT) ed.putInt(BAND_KEYS_LEFT[b], v);
        else if (currentChannelMode == CHANNEL_MODE_RIGHT) ed.putInt(BAND_KEYS_RIGHT[b], v);
        else {
            ed.putInt(BAND_KEYS[b], v);
            ed.putInt(BAND_KEYS_LEFT[b], v);
            ed.putInt(BAND_KEYS_RIGHT[b], v);
        }
    }

    private void writeMasterGain(SharedPreferences.Editor ed, int v) {
        if (currentChannelMode == CHANNEL_MODE_LEFT) ed.putInt(KEY_MASTER_GAIN_DB_LEFT, v);
        else if (currentChannelMode == CHANNEL_MODE_RIGHT) ed.putInt(KEY_MASTER_GAIN_DB_RIGHT, v);
        else {
            ed.putInt(KEY_MASTER_GAIN_DB, v);
            ed.putInt(KEY_MASTER_GAIN_DB_LEFT, v);
            ed.putInt(KEY_MASTER_GAIN_DB_RIGHT, v);
        }
    }

    private void writeCeiling(SharedPreferences.Editor ed, int v) {
        if (currentChannelMode == CHANNEL_MODE_LEFT) ed.putInt(KEY_CEILING_DB_LEFT, v);
        else if (currentChannelMode == CHANNEL_MODE_RIGHT) ed.putInt(KEY_CEILING_DB_RIGHT, v);
        else {
            ed.putInt(KEY_CEILING_DB, v);
            ed.putInt(KEY_CEILING_DB_LEFT, v);
            ed.putInt(KEY_CEILING_DB_RIGHT, v);
        }
    }

    private void swapLeftRight() {
        SharedPreferences.Editor ed = prefs.edit();
        int mgL = prefs.getInt(KEY_MASTER_GAIN_DB_LEFT, 0);
        int mgR = prefs.getInt(KEY_MASTER_GAIN_DB_RIGHT, 0);
        ed.putInt(KEY_MASTER_GAIN_DB_LEFT, mgR).putInt(KEY_MASTER_GAIN_DB_RIGHT, mgL);
        int cdL = prefs.getInt(KEY_CEILING_DB_LEFT, 0);
        int cdR = prefs.getInt(KEY_CEILING_DB_RIGHT, 0);
        ed.putInt(KEY_CEILING_DB_LEFT, cdR).putInt(KEY_CEILING_DB_RIGHT, cdL);
        for (int i = 0; i < BAND_COUNT; i++) {
            int bL = prefs.getInt(BAND_KEYS_LEFT[i], 0);
            int bR = prefs.getInt(BAND_KEYS_RIGHT[i], 0);
            ed.putInt(BAND_KEYS_LEFT[i], bR).putInt(BAND_KEYS_RIGHT[i], bL);
        }
        String pL = prefs.getString(KEY_SELECTED_PRESET_LEFT, "Neutral");
        String pR = prefs.getString(KEY_SELECTED_PRESET_RIGHT, "Neutral");
        ed.putString(KEY_SELECTED_PRESET_LEFT, pR).putString(KEY_SELECTED_PRESET_RIGHT, pL);
        ed.putBoolean(KEY_SWAP_ACTIVE, !prefs.getBoolean(KEY_SWAP_ACTIVE, false));
        ed.apply();
        updateSwapButton();
        refreshUiForCurrentChannel();
        applyAndEnsureBackgroundService();
    }

    private void updateSwapButton() {
        if (btnSwap == null) return;
        boolean on = prefs.getBoolean(KEY_SWAP_ACTIVE, false);
        btnSwap.setBackground(Ui.oval(on ? Ui.ACCENT : Ui.BG_CH_PILL));
        btnSwap.setImageDrawable(Ui.icon(Ui.IC_SWAP, on ? Ui.CH_DARK : Ui.TEXT_CH_OFF));
    }

    private void refreshUiForCurrentChannel() {
        String pKey = (currentChannelMode == CHANNEL_MODE_LEFT) ? KEY_SELECTED_PRESET_LEFT
                : (currentChannelMode == CHANNEL_MODE_RIGHT) ? KEY_SELECTED_PRESET_RIGHT : KEY_SELECTED_PRESET_BOTH;
        textSelectedPreset.setText(prefs.getString(pKey, prefs.getString(KEY_SELECTED_PRESET_BOTH, "Neutral")));

        int mgFb = clampDb(prefs.getInt(KEY_MASTER_GAIN_DB, 0));
        int mg = (currentChannelMode == CHANNEL_MODE_LEFT) ? clampDb(prefs.getInt(KEY_MASTER_GAIN_DB_LEFT, mgFb))
                : (currentChannelMode == CHANNEL_MODE_RIGHT) ? clampDb(prefs.getInt(KEY_MASTER_GAIN_DB_RIGHT, mgFb)) : mgFb;
        setRowUi(gainRow, mg, true);

        int cdFb = clampCeilingDb(prefs.getInt(KEY_CEILING_DB, 0));
        int cd = (currentChannelMode == CHANNEL_MODE_LEFT) ? clampCeilingDb(prefs.getInt(KEY_CEILING_DB_LEFT, cdFb))
                : (currentChannelMode == CHANNEL_MODE_RIGHT) ? clampCeilingDb(prefs.getInt(KEY_CEILING_DB_RIGHT, cdFb)) : cdFb;
        setRowUi(thresholdRow, cd, true);

        for (int b = 0; b < BAND_COUNT; b++) {
            int fb = clampDb(prefs.getInt(BAND_KEYS[b], 0));
            int val = (currentChannelMode == CHANNEL_MODE_LEFT) ? clampDb(prefs.getInt(BAND_KEYS_LEFT[b], fb))
                    : (currentChannelMode == CHANNEL_MODE_RIGHT) ? clampDb(prefs.getInt(BAND_KEYS_RIGHT[b], fb)) : fb;
            setRowUi(bandRows[b], val, true);
        }
    }

    private void ensureChannelPrefsInitialized() {
        SharedPreferences.Editor ed = prefs.edit();
        boolean changed = false;
        for (int b = 0; b < BAND_COUNT; b++) {
            int base = clampDb(prefs.getInt(BAND_KEYS[b], 0));
            if (!prefs.contains(BAND_KEYS_LEFT[b])) { ed.putInt(BAND_KEYS_LEFT[b], base); changed = true; }
            if (!prefs.contains(BAND_KEYS_RIGHT[b])) { ed.putInt(BAND_KEYS_RIGHT[b], base); changed = true; }
        }
        int mg = clampDb(prefs.getInt(KEY_MASTER_GAIN_DB, 0));
        if (!prefs.contains(KEY_MASTER_GAIN_DB_LEFT)) { ed.putInt(KEY_MASTER_GAIN_DB_LEFT, mg); changed = true; }
        if (!prefs.contains(KEY_MASTER_GAIN_DB_RIGHT)) { ed.putInt(KEY_MASTER_GAIN_DB_RIGHT, mg); changed = true; }
        int cd = clampCeilingDb(prefs.getInt(KEY_CEILING_DB, 0));
        if (!prefs.contains(KEY_CEILING_DB_LEFT)) { ed.putInt(KEY_CEILING_DB_LEFT, cd); changed = true; }
        if (!prefs.contains(KEY_CEILING_DB_RIGHT)) { ed.putInt(KEY_CEILING_DB_RIGHT, cd); changed = true; }
        if (changed) ed.apply();
    }

    private void requestBatteryOptimizationExemptionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                    Intent i = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                }
            } catch (Exception ignored) {}
        }
    }

    static void syncToBinary(android.content.Context c, SharedPreferences p) {
        int[] gL = new int[BAND_COUNT], gR = new int[BAND_COUNT];
        for (int i = 0; i < BAND_COUNT; i++) {
            int fb = clampDb(p.getInt(BAND_KEYS[i], 0));
            gL[i] = clampDb(p.getInt(BAND_KEYS_LEFT[i], fb));
            gR[i] = clampDb(p.getInt(BAND_KEYS_RIGHT[i], fb));
        }
        int mgFb = clampDb(p.getInt(KEY_MASTER_GAIN_DB, 0));
        int mgL = clampDb(p.getInt(KEY_MASTER_GAIN_DB_LEFT, mgFb));
        int mgR = clampDb(p.getInt(KEY_MASTER_GAIN_DB_RIGHT, mgFb));
        int cdFb = clampCeilingDb(p.getInt(KEY_CEILING_DB, 0));
        int cdL = clampCeilingDb(p.getInt(KEY_CEILING_DB_LEFT, cdFb));
        int cdR = clampCeilingDb(p.getInt(KEY_CEILING_DB_RIGHT, cdFb));
        ToneConfig.save(c, gL, gR, mgL, mgR, cdL, cdR);
    }

    private void applyAndEnsureBackgroundService() {
        syncToBinary(this, prefs);
        ToneControlService.startOrUpdateService(this, null);
    }

    private static String formatDb(int v) { return v > 0 ? "+" + v : String.valueOf(v); }

    private static Integer parseDbInput(String raw) {
        String s = raw.trim();
        if (s.isEmpty() || s.equals("-") || s.equals("+")) return null;
        try { return Integer.parseInt(s); } catch (NumberFormatException e) { return null; }
    }

    public static int clampDb(int v) { return Math.max(MIN_DB, Math.min(MAX_DB, v)); }

    public static int clampCeilingDb(int v) { return Math.max(MIN_CEILING_DB, Math.min(MAX_CEILING_DB, v)); }
}
