package com.example.tonecontrol;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.KeyEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.TextView;

public class MainActivity extends Activity {

    public static final String PREFS_NAME = "tone_control_prefs";
    public static final String KEY_CUSTOM_TEMPLATES = "custom_templates_5band_json";
    public static final String KEY_SELECTED_PRESET_BOTH = "selected_preset_5band_name";
    public static final String KEY_SELECTED_PRESET_LEFT = "selected_preset_5band_name_l";
    public static final String KEY_SELECTED_PRESET_RIGHT = "selected_preset_5band_name_r";
    public static final String KEY_SELECTED_CHANNEL_MODE = "selected_channel_mode";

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
    public static final String[] BAND_KEYS = new String[]{
            "lowest_db",
            "low_db",
            "mid_db",
            "high_db",
            "highest_db"
    };

    public static final String[] BAND_KEYS_LEFT = new String[]{
            "lowest_db_l",
            "low_db_l",
            "mid_db_l",
            "high_db_l",
            "highest_db_l"
    };

    public static final String[] BAND_KEYS_RIGHT = new String[]{
            "lowest_db_r",
            "low_db_r",
            "mid_db_r",
            "high_db_r",
            "highest_db_r"
    };

    public static final float[] BAND_CUTOFF_HZ = new float[]{
            60.0f,
            256.0f,
            1095.0f,
            4680.0f,
            20000.0f
    };

    public static final int MIN_DB = -16;
    public static final int MAX_DB = 16;

    public static final int MIN_CEILING_DB = -16;
    public static final int MAX_CEILING_DB = 0;

    private TextView btnChannelLeft;
    private TextView btnChannelBoth;
    private TextView btnChannelRight;
    private TextView textSelectedPreset;
    private Button btnResetGains;

    private LinearLayout pillMasterGain;
    private EditText editMasterGainDb;
    private TextView unitMasterGain;
    private PillSliderView sliderMasterGain;
    private boolean isUpdatingMasterGain = false;

    private LinearLayout pillCeiling;
    private EditText editCeilingDb;
    private TextView unitCeiling;
    private PillSliderView sliderCeiling;
    private boolean isUpdatingCeiling = false;

    private final PillSliderView[] seekBars = new PillSliderView[BAND_COUNT];
    private final LinearLayout[] pillBands = new LinearLayout[BAND_COUNT];
    private final EditText[] editTexts = new EditText[BAND_COUNT];
    private final TextView[] unitBands = new TextView[BAND_COUNT];
    private final boolean[] isUpdatingBand = new boolean[BAND_COUNT];

    private int currentChannelMode = CHANNEL_MODE_BOTH;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(0xFF18191E);
            getWindow().setNavigationBarColor(0xFF18191E);
        }
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS_NAME, MODE_PRIVATE);

        ImageButton btnBack = findViewById(R.id.btn_main_back);
        btnBack.setOnClickListener(v -> finish());

        btnChannelLeft = findViewById(R.id.btn_channel_left);
        btnChannelBoth = findViewById(R.id.btn_channel_both);
        btnChannelRight = findViewById(R.id.btn_channel_right);
        textSelectedPreset = findViewById(R.id.text_selected_preset);
        View cardPreset = findViewById(R.id.card_preset_selector);
        cardPreset.setOnClickListener(v -> startActivity(new Intent(this, PresetActivity.class)));

        btnResetGains = findViewById(R.id.btn_reset_gains);

        pillMasterGain = findViewById(R.id.pill_master_gain);
        editMasterGainDb = findViewById(R.id.edit_master_gain_db);
        unitMasterGain = findViewById(R.id.unit_master_gain);
        sliderMasterGain = findViewById(R.id.slider_master_gain);
        sliderMasterGain.setRange(MIN_DB, MAX_DB);

        pillCeiling = findViewById(R.id.pill_ceiling);
        editCeilingDb = findViewById(R.id.edit_ceiling_db);
        unitCeiling = findViewById(R.id.unit_ceiling);
        sliderCeiling = findViewById(R.id.slider_ceiling);
        sliderCeiling.setRange(MIN_CEILING_DB, MAX_CEILING_DB);

        int[] seekIds = new int[]{
                R.id.seek_lowest,
                R.id.seek_low,
                R.id.seek_mid,
                R.id.seek_high,
                R.id.seek_highest
        };
        int[] pillIds = new int[]{
                R.id.pill_lowest,
                R.id.pill_low,
                R.id.pill_mid,
                R.id.pill_high,
                R.id.pill_highest
        };
        int[] editIds = new int[]{
                R.id.edit_lowest_db,
                R.id.edit_low_db,
                R.id.edit_mid_db,
                R.id.edit_high_db,
                R.id.edit_highest_db
        };
        int[] unitIds = new int[]{
                R.id.unit_lowest,
                R.id.unit_low,
                R.id.unit_mid,
                R.id.unit_high,
                R.id.unit_highest
        };

        for (int i = 0; i < BAND_COUNT; i++) {
            seekBars[i] = findViewById(seekIds[i]);
            seekBars[i].setRange(MIN_DB, MAX_DB);
            pillBands[i] = findViewById(pillIds[i]);
            editTexts[i] = findViewById(editIds[i]);
            unitBands[i] = findViewById(unitIds[i]);
        }

        ensureChannelPrefsInitialized();
        setupChannelControls();
        setupMasterGainControls();
        setupCeilingControls();
        setupBandControls();
        setupResetControl();
        refreshUiForCurrentChannel();
        requestBatteryOptimizationExemptionIfNeeded();
        applyAndEnsureBackgroundService();
    }

    @Override
    protected void onResume() {
        super.onResume();
        currentChannelMode = prefs.getInt(KEY_SELECTED_CHANNEL_MODE, CHANNEL_MODE_BOTH);
        updateChannelButtonText();
        refreshUiForCurrentChannel();
    }

    @Override
    protected void onPause() {
        super.onPause();
        SharedPreferences.Editor editor = prefs.edit();
        for (int b = 0; b < BAND_COUNT; b++) {
            int val = clampDb(seekBars[b].getValue());
            if (currentChannelMode == CHANNEL_MODE_LEFT) {
                editor.putInt(BAND_KEYS_LEFT[b], val);
            } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
                editor.putInt(BAND_KEYS_RIGHT[b], val);
            } else {
                editor.putInt(BAND_KEYS[b], val);
                editor.putInt(BAND_KEYS_LEFT[b], val);
                editor.putInt(BAND_KEYS_RIGHT[b], val);
            }
        }
        int mg = clampDb(sliderMasterGain.getValue());
        int cd = clampCeilingDb(sliderCeiling.getValue());
        if (currentChannelMode == CHANNEL_MODE_LEFT) {
            editor.putInt(KEY_MASTER_GAIN_DB_LEFT, mg);
            editor.putInt(KEY_CEILING_DB_LEFT, cd);
        } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
            editor.putInt(KEY_MASTER_GAIN_DB_RIGHT, mg);
            editor.putInt(KEY_CEILING_DB_RIGHT, cd);
        } else {
            editor.putInt(KEY_MASTER_GAIN_DB, mg);
            editor.putInt(KEY_MASTER_GAIN_DB_LEFT, mg);
            editor.putInt(KEY_MASTER_GAIN_DB_RIGHT, mg);
            editor.putInt(KEY_CEILING_DB, cd);
            editor.putInt(KEY_CEILING_DB_LEFT, cd);
            editor.putInt(KEY_CEILING_DB_RIGHT, cd);
        }
        editor.commit();
    }

    private void ensureChannelPrefsInitialized() {
        SharedPreferences.Editor editor = prefs.edit();
        boolean changed = false;
        for (int b = 0; b < BAND_COUNT; b++) {
            int baseVal = clampDb(prefs.getInt(BAND_KEYS[b], 0));
            if (!prefs.contains(BAND_KEYS_LEFT[b])) {
                editor.putInt(BAND_KEYS_LEFT[b], baseVal);
                changed = true;
            }
            if (!prefs.contains(BAND_KEYS_RIGHT[b])) {
                editor.putInt(BAND_KEYS_RIGHT[b], baseVal);
                changed = true;
            }
        }

        int baseMasterGain = clampDb(prefs.getInt(KEY_MASTER_GAIN_DB, 0));
        if (!prefs.contains(KEY_MASTER_GAIN_DB_LEFT)) {
            editor.putInt(KEY_MASTER_GAIN_DB_LEFT, baseMasterGain);
            changed = true;
        }
        if (!prefs.contains(KEY_MASTER_GAIN_DB_RIGHT)) {
            editor.putInt(KEY_MASTER_GAIN_DB_RIGHT, baseMasterGain);
            changed = true;
        }

        int baseCeilingDb = clampCeilingDb(prefs.getInt(KEY_CEILING_DB, 0));
        if (!prefs.contains(KEY_CEILING_DB_LEFT)) {
            editor.putInt(KEY_CEILING_DB_LEFT, baseCeilingDb);
            changed = true;
        }
        if (!prefs.contains(KEY_CEILING_DB_RIGHT)) {
            editor.putInt(KEY_CEILING_DB_RIGHT, baseCeilingDb);
            changed = true;
        }

        if (changed) {
            editor.apply();
        }
    }

    private void setupChannelControls() {
        currentChannelMode = prefs.getInt(KEY_SELECTED_CHANNEL_MODE, CHANNEL_MODE_BOTH);
        updateChannelButtonText();
        btnChannelLeft.setOnClickListener(v -> selectChannelMode(CHANNEL_MODE_LEFT));
        btnChannelBoth.setOnClickListener(v -> selectChannelMode(CHANNEL_MODE_BOTH));
        btnChannelRight.setOnClickListener(v -> selectChannelMode(CHANNEL_MODE_RIGHT));
    }

    private void selectChannelMode(int mode) {
        if (currentChannelMode == mode) return;
        currentChannelMode = mode;
        prefs.edit().putInt(KEY_SELECTED_CHANNEL_MODE, currentChannelMode).commit();
        updateChannelButtonText();
        refreshUiForCurrentChannel();
    }

    private void updateChannelButtonText() {
        styleChannelChip(btnChannelLeft, currentChannelMode == CHANNEL_MODE_LEFT);
        styleChannelChip(btnChannelBoth, currentChannelMode == CHANNEL_MODE_BOTH);
        styleChannelChip(btnChannelRight, currentChannelMode == CHANNEL_MODE_RIGHT);
    }

    private void styleChannelChip(TextView chip, boolean active) {
        if (active) {
            chip.setBackgroundResource(R.drawable.bg_channel_item_active);
            chip.setTextColor(0xFF2F3146);
        } else {
            chip.setBackground(null);
            chip.setTextColor(0xFF8E93A4);
        }
    }

    private String getPresetKeyForCurrentMode() {
        if (currentChannelMode == CHANNEL_MODE_LEFT) {
            return KEY_SELECTED_PRESET_LEFT;
        } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
            return KEY_SELECTED_PRESET_RIGHT;
        } else {
            return KEY_SELECTED_PRESET_BOTH;
        }
    }

    private int getSavedBandForCurrentMode(int bandIndex) {
        if (currentChannelMode == CHANNEL_MODE_LEFT) {
            int fallback = prefs.getInt(BAND_KEYS[bandIndex], 0);
            return clampDb(prefs.getInt(BAND_KEYS_LEFT[bandIndex], fallback));
        } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
            int fallback = prefs.getInt(BAND_KEYS[bandIndex], 0);
            return clampDb(prefs.getInt(BAND_KEYS_RIGHT[bandIndex], fallback));
        } else {
            int left = prefs.getInt(BAND_KEYS_LEFT[bandIndex], prefs.getInt(BAND_KEYS[bandIndex], 0));
            return clampDb(prefs.getInt(BAND_KEYS[bandIndex], left));
        }
    }

    private int getSavedMasterGainForCurrentMode() {
        int fallback = clampDb(prefs.getInt(KEY_MASTER_GAIN_DB, 0));
        if (currentChannelMode == CHANNEL_MODE_LEFT) {
            return clampDb(prefs.getInt(KEY_MASTER_GAIN_DB_LEFT, fallback));
        } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
            return clampDb(prefs.getInt(KEY_MASTER_GAIN_DB_RIGHT, fallback));
        } else {
            int left = clampDb(prefs.getInt(KEY_MASTER_GAIN_DB_LEFT, fallback));
            return clampDb(prefs.getInt(KEY_MASTER_GAIN_DB, left));
        }
    }

    private int getSavedCeilingDbForCurrentMode() {
        int fallback = clampCeilingDb(prefs.getInt(KEY_CEILING_DB, 0));
        if (currentChannelMode == CHANNEL_MODE_LEFT) {
            return clampCeilingDb(prefs.getInt(KEY_CEILING_DB_LEFT, fallback));
        } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
            return clampCeilingDb(prefs.getInt(KEY_CEILING_DB_RIGHT, fallback));
        } else {
            int left = clampCeilingDb(prefs.getInt(KEY_CEILING_DB_LEFT, fallback));
            return clampCeilingDb(prefs.getInt(KEY_CEILING_DB, left));
        }
    }

    private String formatDbText(int value) {
        if (value > 0) {
            return "+" + value;
        }
        return String.valueOf(value);
    }

    private void updatePillAppearance(LinearLayout pill, EditText edit, TextView unit, int value) {
        boolean active = (value != 0);
        pill.setBackgroundResource(active ? R.drawable.bg_pill_active : R.drawable.bg_pill);
        int textColor = active ? 0xFFD9E2FF : 0xFF9EA3B5;
        edit.setTextColor(textColor);
        unit.setTextColor(textColor);
    }

    private void refreshUiForCurrentChannel() {
        String presetKey = getPresetKeyForCurrentMode();
        String fallbackPreset = prefs.getString(KEY_SELECTED_PRESET_BOTH, "Neutral");
        String savedPreset = prefs.getString(presetKey, fallbackPreset);
        textSelectedPreset.setText(savedPreset);

        int masterGain = getSavedMasterGainForCurrentMode();
        isUpdatingMasterGain = true;
        sliderMasterGain.setValue(masterGain);
        String masterText = formatDbText(masterGain);
        editMasterGainDb.setText(masterText);
        editMasterGainDb.setSelection(masterText.length());
        updatePillAppearance(pillMasterGain, editMasterGainDb, unitMasterGain, masterGain);
        isUpdatingMasterGain = false;

        int ceilingDb = getSavedCeilingDbForCurrentMode();
        isUpdatingCeiling = true;
        sliderCeiling.setValue(ceilingDb);
        String ceilingText = formatDbText(ceilingDb);
        editCeilingDb.setText(ceilingText);
        editCeilingDb.setSelection(ceilingText.length());
        updatePillAppearance(pillCeiling, editCeilingDb, unitCeiling, ceilingDb);
        isUpdatingCeiling = false;

        for (int b = 0; b < BAND_COUNT; b++) {
            int savedVal = getSavedBandForCurrentMode(b);
            isUpdatingBand[b] = true;
            seekBars[b].setValue(savedVal);
            String text = formatDbText(savedVal);
            editTexts[b].setText(text);
            editTexts[b].setSelection(text.length());
            updatePillAppearance(pillBands[b], editTexts[b], unitBands[b], savedVal);
            isUpdatingBand[b] = false;
        }
    }

    private void requestBatteryOptimizationExemptionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            try {
                PowerManager pm = (PowerManager) getSystemService(Context.POWER_SERVICE);
                if (pm != null && !pm.isIgnoringBatteryOptimizations(getPackageName())) {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                }
            } catch (Exception ignored) {}
        }
    }

    private void setupResetControl() {
        btnResetGains.setOnClickListener(v -> {
            SharedPreferences.Editor editor = prefs.edit();
            for (int b = 0; b < BAND_COUNT; b++) {
                if (currentChannelMode == CHANNEL_MODE_LEFT) {
                    editor.putInt(BAND_KEYS_LEFT[b], 0);
                } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
                    editor.putInt(BAND_KEYS_RIGHT[b], 0);
                } else {
                    editor.putInt(BAND_KEYS[b], 0);
                    editor.putInt(BAND_KEYS_LEFT[b], 0);
                    editor.putInt(BAND_KEYS_RIGHT[b], 0);
                }
                isUpdatingBand[b] = true;
                seekBars[b].setValue(0);
                editTexts[b].setText("0");
                editTexts[b].setSelection(1);
                updatePillAppearance(pillBands[b], editTexts[b], unitBands[b], 0);
                isUpdatingBand[b] = false;
            }

            if (currentChannelMode == CHANNEL_MODE_LEFT) {
                editor.putInt(KEY_MASTER_GAIN_DB_LEFT, 0);
                editor.putInt(KEY_CEILING_DB_LEFT, 0);
                editor.putString(KEY_SELECTED_PRESET_LEFT, "Neutral");
            } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
                editor.putInt(KEY_MASTER_GAIN_DB_RIGHT, 0);
                editor.putInt(KEY_CEILING_DB_RIGHT, 0);
                editor.putString(KEY_SELECTED_PRESET_RIGHT, "Neutral");
            } else {
                editor.putInt(KEY_MASTER_GAIN_DB, 0);
                editor.putInt(KEY_MASTER_GAIN_DB_LEFT, 0);
                editor.putInt(KEY_MASTER_GAIN_DB_RIGHT, 0);
                editor.putInt(KEY_CEILING_DB, 0);
                editor.putInt(KEY_CEILING_DB_LEFT, 0);
                editor.putInt(KEY_CEILING_DB_RIGHT, 0);
                editor.putString(KEY_SELECTED_PRESET_BOTH, "Neutral");
                editor.putString(KEY_SELECTED_PRESET_LEFT, "Neutral");
                editor.putString(KEY_SELECTED_PRESET_RIGHT, "Neutral");
            }
            editor.apply();

            isUpdatingMasterGain = true;
            sliderMasterGain.setValue(0);
            editMasterGainDb.setText("0");
            editMasterGainDb.setSelection(1);
            updatePillAppearance(pillMasterGain, editMasterGainDb, unitMasterGain, 0);
            isUpdatingMasterGain = false;

            isUpdatingCeiling = true;
            sliderCeiling.setValue(0);
            editCeilingDb.setText("0");
            editCeilingDb.setSelection(1);
            updatePillAppearance(pillCeiling, editCeilingDb, unitCeiling, 0);
            isUpdatingCeiling = false;

            textSelectedPreset.setText("Neutral");
            applyAndEnsureBackgroundService();
        });
    }

    private void saveAndApplyBand(int bandIndex, int dbValue) {
        int clamped = clampDb(dbValue);
        SharedPreferences.Editor editor = prefs.edit();
        if (currentChannelMode == CHANNEL_MODE_LEFT) {
            editor.putInt(BAND_KEYS_LEFT[bandIndex], clamped);
        } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
            editor.putInt(BAND_KEYS_RIGHT[bandIndex], clamped);
        } else {
            editor.putInt(BAND_KEYS[bandIndex], clamped);
            editor.putInt(BAND_KEYS_LEFT[bandIndex], clamped);
            editor.putInt(BAND_KEYS_RIGHT[bandIndex], clamped);
        }
        editor.apply();
        applyAndEnsureBackgroundService();
    }

    private void saveAndApplyMasterGain(int dbValue) {
        int clamped = clampDb(dbValue);
        SharedPreferences.Editor editor = prefs.edit();
        if (currentChannelMode == CHANNEL_MODE_LEFT) {
            editor.putInt(KEY_MASTER_GAIN_DB_LEFT, clamped);
        } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
            editor.putInt(KEY_MASTER_GAIN_DB_RIGHT, clamped);
        } else {
            editor.putInt(KEY_MASTER_GAIN_DB, clamped);
            editor.putInt(KEY_MASTER_GAIN_DB_LEFT, clamped);
            editor.putInt(KEY_MASTER_GAIN_DB_RIGHT, clamped);
        }
        editor.apply();
        applyAndEnsureBackgroundService();
    }

    private void saveAndApplyCeilingDb(int dbValue) {
        int clamped = clampCeilingDb(dbValue);
        SharedPreferences.Editor editor = prefs.edit();
        if (currentChannelMode == CHANNEL_MODE_LEFT) {
            editor.putInt(KEY_CEILING_DB_LEFT, clamped);
        } else if (currentChannelMode == CHANNEL_MODE_RIGHT) {
            editor.putInt(KEY_CEILING_DB_RIGHT, clamped);
        } else {
            editor.putInt(KEY_CEILING_DB, clamped);
            editor.putInt(KEY_CEILING_DB_LEFT, clamped);
            editor.putInt(KEY_CEILING_DB_RIGHT, clamped);
        }
        editor.apply();
        applyAndEnsureBackgroundService();
    }

    private void applyAndEnsureBackgroundService() {
        ToneControlService.applyFromPreferences(this);
        ToneControlService.startOrUpdateService(this, null);
    }

    private void setupMasterGainControls() {
        sliderMasterGain.setOnValueChangeListener((value, fromUser) -> {
            if (isUpdatingMasterGain || !fromUser) return;
            int dbValue = clampDb(value);
            saveAndApplyMasterGain(dbValue);
            isUpdatingMasterGain = true;
            String text = formatDbText(dbValue);
            editMasterGainDb.setText(text);
            editMasterGainDb.setSelection(text.length());
            updatePillAppearance(pillMasterGain, editMasterGainDb, unitMasterGain, dbValue);
            isUpdatingMasterGain = false;
        });

        editMasterGainDb.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (isUpdatingMasterGain) return;
                Integer parsed = parseDbInput(s.toString());
                if (parsed != null) {
                    int clamped = clampDb(parsed);
                    isUpdatingMasterGain = true;
                    sliderMasterGain.setValue(clamped);
                    if (clamped != parsed) {
                        String clampedText = formatDbText(clamped);
                        editMasterGainDb.setText(clampedText);
                        editMasterGainDb.setSelection(clampedText.length());
                    }
                    updatePillAppearance(pillMasterGain, editMasterGainDb, unitMasterGain, clamped);
                    saveAndApplyMasterGain(clamped);
                    isUpdatingMasterGain = false;
                }
            }
        });

        editMasterGainDb.setOnEditorActionListener((TextView v, int actionId, KeyEvent event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                normalizeMasterGainInputField();
                editMasterGainDb.clearFocus();
            }
            return false;
        });

        editMasterGainDb.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                normalizeMasterGainInputField();
            }
        });
    }

    private void setupCeilingControls() {
        sliderCeiling.setOnValueChangeListener((value, fromUser) -> {
            if (isUpdatingCeiling || !fromUser) return;
            int dbValue = clampCeilingDb(value);
            saveAndApplyCeilingDb(dbValue);
            isUpdatingCeiling = true;
            String text = formatDbText(dbValue);
            editCeilingDb.setText(text);
            editCeilingDb.setSelection(text.length());
            updatePillAppearance(pillCeiling, editCeilingDb, unitCeiling, dbValue);
            isUpdatingCeiling = false;
        });

        editCeilingDb.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                if (isUpdatingCeiling) return;
                Integer parsed = parseDbInput(s.toString());
                if (parsed != null) {
                    int clamped = clampCeilingDb(parsed);
                    isUpdatingCeiling = true;
                    sliderCeiling.setValue(clamped);
                    if (clamped != parsed) {
                        String clampedText = formatDbText(clamped);
                        editCeilingDb.setText(clampedText);
                        editCeilingDb.setSelection(clampedText.length());
                    }
                    updatePillAppearance(pillCeiling, editCeilingDb, unitCeiling, clamped);
                    saveAndApplyCeilingDb(clamped);
                    isUpdatingCeiling = false;
                }
            }
        });

        editCeilingDb.setOnEditorActionListener((TextView v, int actionId, KeyEvent event) -> {
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                normalizeCeilingInputField();
                editCeilingDb.clearFocus();
            }
            return false;
        });

        editCeilingDb.setOnFocusChangeListener((v, hasFocus) -> {
            if (!hasFocus) {
                normalizeCeilingInputField();
            }
        });
    }

    private void setupBandControls() {
        for (int b = 0; b < BAND_COUNT; b++) {
            final int index = b;
            seekBars[index].setOnValueChangeListener((value, fromUser) -> {
                if (isUpdatingBand[index] || !fromUser) return;
                int dbValue = clampDb(value);
                saveAndApplyBand(index, dbValue);
                isUpdatingBand[index] = true;
                String text = formatDbText(dbValue);
                editTexts[index].setText(text);
                editTexts[index].setSelection(text.length());
                updatePillAppearance(pillBands[index], editTexts[index], unitBands[index], dbValue);
                isUpdatingBand[index] = false;
            });

            editTexts[index].addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {}

                @Override
                public void afterTextChanged(Editable s) {
                    if (isUpdatingBand[index]) return;
                    Integer parsed = parseDbInput(s.toString());
                    if (parsed != null) {
                        int clamped = clampDb(parsed);
                        isUpdatingBand[index] = true;
                        seekBars[index].setValue(clamped);
                        if (clamped != parsed) {
                            String clampedText = formatDbText(clamped);
                            editTexts[index].setText(clampedText);
                            editTexts[index].setSelection(clampedText.length());
                        }
                        updatePillAppearance(pillBands[index], editTexts[index], unitBands[index], clamped);
                        saveAndApplyBand(index, clamped);
                        isUpdatingBand[index] = false;
                    }
                }
            });

            editTexts[index].setOnEditorActionListener((TextView v, int actionId, KeyEvent event) -> {
                if (actionId == EditorInfo.IME_ACTION_DONE) {
                    normalizeInputField(index);
                    editTexts[index].clearFocus();
                }
                return false;
            });

            editTexts[index].setOnFocusChangeListener((v, hasFocus) -> {
                if (!hasFocus) {
                    normalizeInputField(index);
                }
            });
        }
    }

    private void normalizeInputField(int index) {
        Integer parsed = parseDbInput(editTexts[index].getText().toString());
        int dbValue = (parsed != null) ? clampDb(parsed) : clampDb(seekBars[index].getValue());
        isUpdatingBand[index] = true;
        seekBars[index].setValue(dbValue);
        String formatted = formatDbText(dbValue);
        editTexts[index].setText(formatted);
        editTexts[index].setSelection(formatted.length());
        updatePillAppearance(pillBands[index], editTexts[index], unitBands[index], dbValue);
        isUpdatingBand[index] = false;
        saveAndApplyBand(index, dbValue);
    }

    private void normalizeMasterGainInputField() {
        Integer parsed = parseDbInput(editMasterGainDb.getText().toString());
        int dbValue = (parsed != null) ? clampDb(parsed) : clampDb(sliderMasterGain.getValue());
        isUpdatingMasterGain = true;
        sliderMasterGain.setValue(dbValue);
        String formatted = formatDbText(dbValue);
        editMasterGainDb.setText(formatted);
        editMasterGainDb.setSelection(formatted.length());
        updatePillAppearance(pillMasterGain, editMasterGainDb, unitMasterGain, dbValue);
        isUpdatingMasterGain = false;
        saveAndApplyMasterGain(dbValue);
    }

    private void normalizeCeilingInputField() {
        Integer parsed = parseDbInput(editCeilingDb.getText().toString());
        int dbValue = (parsed != null) ? clampCeilingDb(parsed) : clampCeilingDb(sliderCeiling.getValue());
        isUpdatingCeiling = true;
        sliderCeiling.setValue(dbValue);
        String formatted = formatDbText(dbValue);
        editCeilingDb.setText(formatted);
        editCeilingDb.setSelection(formatted.length());
        updatePillAppearance(pillCeiling, editCeilingDb, unitCeiling, dbValue);
        isUpdatingCeiling = false;
        saveAndApplyCeilingDb(dbValue);
    }

    private Integer parseDbInput(String raw) {
        String trimmed = raw.trim();
        if (trimmed.isEmpty() || trimmed.equals("-") || trimmed.equals("+")) {
            return null;
        }
        try {
            return Integer.parseInt(trimmed);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    public static int clampDb(int value) {
        return Math.max(MIN_DB, Math.min(MAX_DB, value));
    }

    public static int clampCeilingDb(int value) {
        return Math.max(MIN_CEILING_DB, Math.min(MAX_CEILING_DB, value));
    }
}
