package com.example.tonecontrol;

import android.app.Activity;
import android.app.Dialog;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PresetActivity extends Activity {

    private static class ToneTemplate {
        String name;
        final int[] gains;
        final int[] gainsL;
        final int[] gainsR;
        int masterGain;
        int masterGainL;
        int masterGainR;
        int ceilingDb;
        int ceilingDbL;
        int ceilingDbR;
        final boolean hasSeparateLR;
        final boolean builtIn;

        ToneTemplate(String name, int[] gains, boolean builtIn) {
            this(name, gains, gains, gains, 0, 0, 0, 0, 0, 0, false, builtIn);
        }

        ToneTemplate(
                String name,
                int[] gains,
                int[] gainsL,
                int[] gainsR,
                int masterGain,
                int masterGainL,
                int masterGainR,
                int ceilingDb,
                int ceilingDbL,
                int ceilingDbR,
                boolean hasSeparateLR,
                boolean builtIn
        ) {
            this.name = name;
            this.gains = new int[MainActivity.BAND_COUNT];
            this.gainsL = new int[MainActivity.BAND_COUNT];
            this.gainsR = new int[MainActivity.BAND_COUNT];
            for (int i = 0; i < MainActivity.BAND_COUNT; i++) {
                int base = (gains != null && i < gains.length) ? MainActivity.clampDb(gains[i]) : 0;
                this.gains[i] = base;
                this.gainsL[i] = (gainsL != null && i < gainsL.length) ? MainActivity.clampDb(gainsL[i]) : base;
                this.gainsR[i] = (gainsR != null && i < gainsR.length) ? MainActivity.clampDb(gainsR[i]) : base;
            }
            this.masterGain = MainActivity.clampDb(masterGain);
            this.masterGainL = MainActivity.clampDb(masterGainL);
            this.masterGainR = MainActivity.clampDb(masterGainR);
            this.ceilingDb = MainActivity.clampCeilingDb(ceilingDb);
            this.ceilingDbL = MainActivity.clampCeilingDb(ceilingDbL);
            this.ceilingDbR = MainActivity.clampCeilingDb(ceilingDbR);
            this.hasSeparateLR = hasSeparateLR;
            this.builtIn = builtIn;
        }
    }

    private SharedPreferences prefs;
    private int currentChannelMode = MainActivity.CHANNEL_MODE_BOTH;
    private final List<ToneTemplate> templates = new ArrayList<>();
    private LinearLayout listContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(0xFF18191E);
            getWindow().setNavigationBarColor(0xFF18191E);
        }
        setContentView(R.layout.activity_preset);

        prefs = getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE);
        currentChannelMode = prefs.getInt(MainActivity.KEY_SELECTED_CHANNEL_MODE, MainActivity.CHANNEL_MODE_BOTH);

        listContainer = findViewById(R.id.preset_list_container);
        ImageButton btnBack = findViewById(R.id.btn_preset_back);
        btnBack.setOnClickListener(v -> finish());

        ImageButton fabAdd = findViewById(R.id.fab_add_preset);
        fabAdd.setOnClickListener(v -> showPresetNameDialog(null));

        loadTemplates();
        renderList();
    }

    private String getPresetKeyForCurrentMode() {
        if (currentChannelMode == MainActivity.CHANNEL_MODE_LEFT) {
            return MainActivity.KEY_SELECTED_PRESET_LEFT;
        } else if (currentChannelMode == MainActivity.CHANNEL_MODE_RIGHT) {
            return MainActivity.KEY_SELECTED_PRESET_RIGHT;
        } else {
            return MainActivity.KEY_SELECTED_PRESET_BOTH;
        }
    }

    private String getSelectedPresetName() {
        String fallback = prefs.getString(MainActivity.KEY_SELECTED_PRESET_BOTH, "Neutral");
        return prefs.getString(getPresetKeyForCurrentMode(), fallback);
    }

    private void loadTemplates() {
        templates.clear();
        templates.add(new ToneTemplate("Neutral", new int[]{0, 0, 0, 0, 0}, true));
        templates.add(new ToneTemplate("FixMuddy", new int[]{0, -4, 0, 0, 0}, true));
        templates.add(new ToneTemplate("FixSharp", new int[]{0, 0, 0, -4, 0}, true));
        templates.add(new ToneTemplate("FixBoth", new int[]{0, -4, 0, -4, 0}, true));

        List<ToneTemplate> customList = new ArrayList<>();
        String rawJson = prefs.getString(MainActivity.KEY_CUSTOM_TEMPLATES, "[]");
        try {
            JSONArray array = new JSONArray(rawJson);
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.getJSONObject(i);
                String name = obj.optString("name", "").trim();
                if (!name.isEmpty()) {
                    int[] gains = new int[MainActivity.BAND_COUNT];
                    int[] gainsL = new int[MainActivity.BAND_COUNT];
                    int[] gainsR = new int[MainActivity.BAND_COUNT];
                    JSONArray gainsArr = obj.optJSONArray("gains");
                    if (gainsArr != null) {
                        for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
                            gains[b] = MainActivity.clampDb(gainsArr.optInt(b, 0));
                        }
                    }
                    JSONArray gainsLArr = obj.optJSONArray("gains_l");
                    JSONArray gainsRArr = obj.optJSONArray("gains_r");
                    boolean hasLR = (gainsLArr != null && gainsRArr != null);
                    for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
                        gainsL[b] = (gainsLArr != null) ? MainActivity.clampDb(gainsLArr.optInt(b, gains[b])) : gains[b];
                        gainsR[b] = (gainsRArr != null) ? MainActivity.clampDb(gainsRArr.optInt(b, gains[b])) : gains[b];
                    }

                    int mg = MainActivity.clampDb(obj.optInt("master_gain", 0));
                    int mgL = MainActivity.clampDb(obj.optInt("master_gain_l", mg));
                    int mgR = MainActivity.clampDb(obj.optInt("master_gain_r", mg));
                    int cd = MainActivity.clampCeilingDb(obj.optInt("ceiling_db", 0));
                    int cdL = MainActivity.clampCeilingDb(obj.optInt("ceiling_db_l", cd));
                    int cdR = MainActivity.clampCeilingDb(obj.optInt("ceiling_db_r", cd));

                    customList.add(new ToneTemplate(name, gains, gainsL, gainsR, mg, mgL, mgR, cd, cdL, cdR, hasLR, false));
                }
            }
        } catch (JSONException ignored) {}

        Collections.sort(customList, (a, b) -> a.name.compareToIgnoreCase(b.name));
        templates.addAll(customList);
    }

    private void sortCustomTemplatesInPlace() {
        List<ToneTemplate> builtIns = new ArrayList<>();
        List<ToneTemplate> customs = new ArrayList<>();
        for (ToneTemplate t : templates) {
            if (t.builtIn) {
                builtIns.add(t);
            } else {
                customs.add(t);
            }
        }
        Collections.sort(customs, (a, b) -> a.name.compareToIgnoreCase(b.name));
        templates.clear();
        templates.addAll(builtIns);
        templates.addAll(customs);
    }

    private void saveCustomTemplates() {
        sortCustomTemplatesInPlace();
        JSONArray array = new JSONArray();
        for (ToneTemplate t : templates) {
            if (!t.builtIn) {
                try {
                    JSONObject obj = new JSONObject();
                    obj.put("name", t.name);
                    JSONArray gainsArr = new JSONArray();
                    JSONArray gainsLArr = new JSONArray();
                    JSONArray gainsRArr = new JSONArray();
                    for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
                        gainsArr.put(t.gains[b]);
                        gainsLArr.put(t.gainsL[b]);
                        gainsRArr.put(t.gainsR[b]);
                    }
                    obj.put("gains", gainsArr);
                    obj.put("gains_l", gainsLArr);
                    obj.put("gains_r", gainsRArr);
                    obj.put("master_gain", t.masterGain);
                    obj.put("master_gain_l", t.masterGainL);
                    obj.put("master_gain_r", t.masterGainR);
                    obj.put("ceiling_db", t.ceilingDb);
                    obj.put("ceiling_db_l", t.ceilingDbL);
                    obj.put("ceiling_db_r", t.ceilingDbR);
                    array.put(obj);
                } catch (JSONException ignored) {}
            }
        }
        prefs.edit().putString(MainActivity.KEY_CUSTOM_TEMPLATES, array.toString()).commit();
    }

    private void renderList() {
        listContainer.removeAllViews();
        String selectedName = getSelectedPresetName();
        LayoutInflater inflater = LayoutInflater.from(this);

        for (ToneTemplate t : templates) {
            View row = inflater.inflate(R.layout.item_preset, listContainer, false);
            LinearLayout root = row.findViewById(R.id.preset_item_root);
            TextView tvName = row.findViewById(R.id.text_preset_item_name);
            ImageView imgCheck = row.findViewById(R.id.img_preset_selected);
            ImageButton btnMore = row.findViewById(R.id.btn_preset_more);

            tvName.setText(t.name);
            boolean isSelected = t.name.equals(selectedName);
            root.setBackgroundResource(isSelected ? R.drawable.bg_card_selected : R.drawable.bg_card);
            imgCheck.setVisibility(isSelected ? View.VISIBLE : View.GONE);
            btnMore.setVisibility(t.builtIn ? View.GONE : View.VISIBLE);

            root.setOnClickListener(v -> {
                boolean wasAlreadySelected = t.name.equals(getSelectedPresetName());
                selectAndApplyTemplate(t);
                if (wasAlreadySelected) {
                    Toast.makeText(this, "Reset to " + t.name + " default", Toast.LENGTH_SHORT).show();
                }
            });
            if (!t.builtIn) {
                btnMore.setOnClickListener(v -> showPresetPopupMenu(btnMore, t));
            }
            listContainer.addView(row);
        }
    }

    private void selectAndApplyTemplate(ToneTemplate template) {
        SharedPreferences.Editor editor = prefs.edit();
        if (currentChannelMode == MainActivity.CHANNEL_MODE_BOTH) {
            editor.putString(MainActivity.KEY_SELECTED_PRESET_BOTH, template.name);
            editor.putString(MainActivity.KEY_SELECTED_PRESET_LEFT, template.name);
            editor.putString(MainActivity.KEY_SELECTED_PRESET_RIGHT, template.name);
        } else if (currentChannelMode == MainActivity.CHANNEL_MODE_LEFT) {
            editor.putString(MainActivity.KEY_SELECTED_PRESET_LEFT, template.name);
        } else {
            editor.putString(MainActivity.KEY_SELECTED_PRESET_RIGHT, template.name);
        }

        for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
            if (currentChannelMode == MainActivity.CHANNEL_MODE_LEFT) {
                int valL = MainActivity.clampDb(template.hasSeparateLR ? template.gainsL[b] : template.gains[b]);
                editor.putInt(MainActivity.BAND_KEYS_LEFT[b], valL);
            } else if (currentChannelMode == MainActivity.CHANNEL_MODE_RIGHT) {
                int valR = MainActivity.clampDb(template.hasSeparateLR ? template.gainsR[b] : template.gains[b]);
                editor.putInt(MainActivity.BAND_KEYS_RIGHT[b], valR);
            } else {
                int valBoth = MainActivity.clampDb(template.gains[b]);
                int valL = MainActivity.clampDb(template.hasSeparateLR ? template.gainsL[b] : valBoth);
                int valR = MainActivity.clampDb(template.hasSeparateLR ? template.gainsR[b] : valBoth);
                editor.putInt(MainActivity.BAND_KEYS[b], valBoth);
                editor.putInt(MainActivity.BAND_KEYS_LEFT[b], valL);
                editor.putInt(MainActivity.BAND_KEYS_RIGHT[b], valR);
            }
        }

        if (currentChannelMode == MainActivity.CHANNEL_MODE_LEFT) {
            editor.putInt(MainActivity.KEY_MASTER_GAIN_DB_LEFT, MainActivity.clampDb(template.hasSeparateLR ? template.masterGainL : template.masterGain));
            editor.putInt(MainActivity.KEY_CEILING_DB_LEFT, MainActivity.clampCeilingDb(template.hasSeparateLR ? template.ceilingDbL : template.ceilingDb));
        } else if (currentChannelMode == MainActivity.CHANNEL_MODE_RIGHT) {
            editor.putInt(MainActivity.KEY_MASTER_GAIN_DB_RIGHT, MainActivity.clampDb(template.hasSeparateLR ? template.masterGainR : template.masterGain));
            editor.putInt(MainActivity.KEY_CEILING_DB_RIGHT, MainActivity.clampCeilingDb(template.hasSeparateLR ? template.ceilingDbR : template.ceilingDb));
        } else {
            int mgBoth = MainActivity.clampDb(template.masterGain);
            int mgL = MainActivity.clampDb(template.hasSeparateLR ? template.masterGainL : mgBoth);
            int mgR = MainActivity.clampDb(template.hasSeparateLR ? template.masterGainR : mgBoth);
            editor.putInt(MainActivity.KEY_MASTER_GAIN_DB, mgBoth);
            editor.putInt(MainActivity.KEY_MASTER_GAIN_DB_LEFT, mgL);
            editor.putInt(MainActivity.KEY_MASTER_GAIN_DB_RIGHT, mgR);

            int cdBoth = MainActivity.clampCeilingDb(template.ceilingDb);
            int cdL = MainActivity.clampCeilingDb(template.hasSeparateLR ? template.ceilingDbL : cdBoth);
            int cdR = MainActivity.clampCeilingDb(template.hasSeparateLR ? template.ceilingDbR : cdBoth);
            editor.putInt(MainActivity.KEY_CEILING_DB, cdBoth);
            editor.putInt(MainActivity.KEY_CEILING_DB_LEFT, cdL);
            editor.putInt(MainActivity.KEY_CEILING_DB_RIGHT, cdR);
        }

        editor.commit();
        ToneControlService.applyFromPreferences(this);
        renderList();
    }

    private void showPresetPopupMenu(View anchor, ToneTemplate template) {
        View popupView = LayoutInflater.from(this).inflate(R.layout.popup_preset_menu, null);
        final PopupWindow popup = new PopupWindow(
                popupView,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                true
        );
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            popup.setElevation(12f);
        }

        popupView.findViewById(R.id.menu_rename_preset).setOnClickListener(v -> {
            popup.dismiss();
            showPresetNameDialog(template);
        });

        popupView.findViewById(R.id.menu_delete_preset).setOnClickListener(v -> {
            popup.dismiss();
            deleteTemplate(template);
        });

        popupView.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        int xOff = -popupView.getMeasuredWidth() + anchor.getWidth();
        int yOff = -anchor.getHeight() - popupView.getMeasuredHeight() + 16;
        popup.showAsDropDown(anchor, xOff, yOff, Gravity.NO_GRAVITY);
    }

    private void deleteTemplate(ToneTemplate target) {
        if (target.builtIn) return;
        int pos = templates.indexOf(target);
        if (pos < 0) return;

        String oldSelected = getSelectedPresetName();
        templates.remove(pos);
        saveCustomTemplates();

        if (target.name.equals(oldSelected)) {
            int fallbackPos = Math.max(0, Math.min(pos, templates.size() - 1));
            selectAndApplyTemplate(templates.get(fallbackPos));
        } else {
            renderList();
        }
    }

    private void showPresetNameDialog(ToneTemplate renameTarget) {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_preset_name);
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        }

        ImageView icon = dialog.findViewById(R.id.dialog_icon);
        TextView title = dialog.findViewById(R.id.dialog_title);
        FrameLayout inputBox = dialog.findViewById(R.id.dialog_input_box);
        TextView floatingLabel = dialog.findViewById(R.id.dialog_floating_label);
        EditText editName = dialog.findViewById(R.id.dialog_edit_name);
        Button btnCancel = dialog.findViewById(R.id.dialog_btn_cancel);
        Button btnOk = dialog.findViewById(R.id.dialog_btn_ok);

        boolean isRename = (renameTarget != null);
        icon.setImageResource(isRename ? R.drawable.ic_edit : R.drawable.ic_add);
        title.setText(isRename ? R.string.rename_preset : R.string.new_preset);

        if (isRename) {
            editName.setText(renameTarget.name);
            editName.setSelection(renameTarget.name.length());
        }

        Runnable updateDialogState = () -> {
            String txt = editName.getText().toString().trim();
            boolean hasText = !txt.isEmpty();
            btnOk.setEnabled(hasText);
            btnOk.setBackgroundResource(hasText ? R.drawable.bg_dialog_btn_enabled : R.drawable.bg_dialog_btn_disabled);
            btnOk.setTextColor(hasText ? 0xFF18191E : 0xFF6C707D);
            boolean showLabel = editName.hasFocus() || !editName.getText().toString().isEmpty();
            floatingLabel.setVisibility(showLabel ? View.VISIBLE : View.GONE);
            inputBox.setBackgroundResource(editName.hasFocus() ? R.drawable.bg_input_outline_focused : R.drawable.bg_input_outline);
            floatingLabel.setTextColor(editName.hasFocus() ? 0xFFB7C6ED : 0xFF9EA3B5);
        };

        editName.setOnFocusChangeListener((v, hasFocus) -> updateDialogState.run());
        editName.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {}

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {}

            @Override
            public void afterTextChanged(Editable s) {
                updateDialogState.run();
            }
        });
        updateDialogState.run();

        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnOk.setOnClickListener(v -> {
            String newName = editName.getText().toString().trim();
            if (newName.isEmpty()) return;

            if (isRename) {
                String oldName = renameTarget.name;
                for (ToneTemplate t : templates) {
                    if (t != renameTarget && t.name.equalsIgnoreCase(newName)) {
                        return;
                    }
                }
                renameTarget.name = newName;
                saveCustomTemplates();
                SharedPreferences.Editor editor = prefs.edit();
                if (oldName.equals(prefs.getString(MainActivity.KEY_SELECTED_PRESET_BOTH, ""))) {
                    editor.putString(MainActivity.KEY_SELECTED_PRESET_BOTH, newName);
                }
                if (oldName.equals(prefs.getString(MainActivity.KEY_SELECTED_PRESET_LEFT, ""))) {
                    editor.putString(MainActivity.KEY_SELECTED_PRESET_LEFT, newName);
                }
                if (oldName.equals(prefs.getString(MainActivity.KEY_SELECTED_PRESET_RIGHT, ""))) {
                    editor.putString(MainActivity.KEY_SELECTED_PRESET_RIGHT, newName);
                }
                editor.commit();
                renderList();
            } else {
                createNewPresetFromCurrentGains(newName);
            }
            dialog.dismiss();
        });

        dialog.show();
    }

    private void createNewPresetFromCurrentGains(String name) {
        int[] currentGains = new int[MainActivity.BAND_COUNT];
        int[] currentGainsL = new int[MainActivity.BAND_COUNT];
        int[] currentGainsR = new int[MainActivity.BAND_COUNT];
        for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
            int valB = MainActivity.clampDb(prefs.getInt(MainActivity.BAND_KEYS[b], 0));
            int valL = MainActivity.clampDb(prefs.getInt(MainActivity.BAND_KEYS_LEFT[b], valB));
            int valR = MainActivity.clampDb(prefs.getInt(MainActivity.BAND_KEYS_RIGHT[b], valB));
            currentGains[b] = (currentChannelMode == MainActivity.CHANNEL_MODE_LEFT) ? valL
                    : (currentChannelMode == MainActivity.CHANNEL_MODE_RIGHT) ? valR : valB;
            currentGainsL[b] = valL;
            currentGainsR[b] = valR;
        }

        int mgB = MainActivity.clampDb(prefs.getInt(MainActivity.KEY_MASTER_GAIN_DB, 0));
        int mgL = MainActivity.clampDb(prefs.getInt(MainActivity.KEY_MASTER_GAIN_DB_LEFT, mgB));
        int mgR = MainActivity.clampDb(prefs.getInt(MainActivity.KEY_MASTER_GAIN_DB_RIGHT, mgB));
        int mg = (currentChannelMode == MainActivity.CHANNEL_MODE_LEFT) ? mgL
                : (currentChannelMode == MainActivity.CHANNEL_MODE_RIGHT) ? mgR : mgB;

        int cdB = MainActivity.clampCeilingDb(prefs.getInt(MainActivity.KEY_CEILING_DB, 0));
        int cdL = MainActivity.clampCeilingDb(prefs.getInt(MainActivity.KEY_CEILING_DB_LEFT, cdB));
        int cdR = MainActivity.clampCeilingDb(prefs.getInt(MainActivity.KEY_CEILING_DB_RIGHT, cdB));
        int cd = (currentChannelMode == MainActivity.CHANNEL_MODE_LEFT) ? cdL
                : (currentChannelMode == MainActivity.CHANNEL_MODE_RIGHT) ? cdR : cdB;

        ToneTemplate target = null;
        for (ToneTemplate t : templates) {
            if (t.name.equalsIgnoreCase(name)) {
                if (t.builtIn) return;
                target = t;
                break;
            }
        }
        if (target != null) {
            System.arraycopy(currentGains, 0, target.gains, 0, MainActivity.BAND_COUNT);
            System.arraycopy(currentGainsL, 0, target.gainsL, 0, MainActivity.BAND_COUNT);
            System.arraycopy(currentGainsR, 0, target.gainsR, 0, MainActivity.BAND_COUNT);
            target.masterGain = mg;
            target.masterGainL = mgL;
            target.masterGainR = mgR;
            target.ceilingDb = cd;
            target.ceilingDbL = cdL;
            target.ceilingDbR = cdR;
        } else {
            target = new ToneTemplate(name, currentGains, currentGainsL, currentGainsR, mg, mgL, mgR, cd, cdL, cdR, true, false);
            templates.add(target);
        }

        saveCustomTemplates();
        selectAndApplyTemplate(target);
    }
}
