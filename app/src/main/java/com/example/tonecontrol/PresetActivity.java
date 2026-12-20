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
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class PresetActivity extends Activity {

    private static final class ToneTemplate {
        String name;
        final int[] gains, gainsL, gainsR;
        int mg, mgL, mgR, cd, cdL, cdR;
        final boolean hasLR, builtIn;

        ToneTemplate(String name, int[] g, boolean builtIn) {
            this(name, g, g, g, 0, 0, 0, 0, 0, 0, false, builtIn);
        }

        ToneTemplate(String name, int[] g, int[] gL, int[] gR, int mg, int mgL, int mgR, int cd, int cdL, int cdR, boolean hasLR, boolean builtIn) {
            this.name = name;
            this.gains = new int[MainActivity.BAND_COUNT];
            this.gainsL = new int[MainActivity.BAND_COUNT];
            this.gainsR = new int[MainActivity.BAND_COUNT];
            for (int i = 0; i < MainActivity.BAND_COUNT; i++) {
                int b = (g != null && i < g.length) ? MainActivity.clampDb(g[i]) : 0;
                this.gains[i] = b;
                this.gainsL[i] = (gL != null && i < gL.length) ? MainActivity.clampDb(gL[i]) : b;
                this.gainsR[i] = (gR != null && i < gR.length) ? MainActivity.clampDb(gR[i]) : b;
            }
            this.mg = MainActivity.clampDb(mg);
            this.mgL = MainActivity.clampDb(mgL);
            this.mgR = MainActivity.clampDb(mgR);
            this.cd = MainActivity.clampCeilingDb(cd);
            this.cdL = MainActivity.clampCeilingDb(cdL);
            this.cdR = MainActivity.clampCeilingDb(cdR);
            this.hasLR = hasLR;
            this.builtIn = builtIn;
        }
    }

    private SharedPreferences prefs;
    private int mode;
    private final List<ToneTemplate> templates = new ArrayList<>();
    private LinearLayout listContainer;
    private boolean finishingToMain = false;

    @Override
    public void finish() {
        finishingToMain = true;
        super.finish();
    }

    @Override
    protected void onStop() {
        super.onStop();
        if (!finishingToMain && !isChangingConfigurations()) {
            finishingToMain = true;
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
                finishAndRemoveTask();
            } else {
                finishAffinity();
            }
            android.os.Process.killProcess(android.os.Process.myPid());
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            getWindow().setStatusBarColor(Ui.BG_SCREEN);
            getWindow().setNavigationBarColor(Ui.BG_SCREEN);
        }

        prefs = getSharedPreferences(MainActivity.PREFS_NAME, MODE_PRIVATE);
        mode = prefs.getInt(MainActivity.KEY_SELECTED_CHANNEL_MODE, MainActivity.CHANNEL_MODE_BOTH);

        buildUi();
        loadTemplates();
        renderList();
    }

    private void buildUi() {
        int p16 = Ui.dp(this, 16);
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Ui.BG_SCREEN);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);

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
        title.setText("Preset");
        title.setTextColor(Ui.TEXT_PRI);
        title.setTextSize(21f);
        LinearLayout.LayoutParams tLp = Ui.lp(-2, -2);
        tLp.setMarginStart(p16);
        topBar.addView(title, tLp);
        col.addView(topBar);

        ScrollView scroll = new ScrollView(this);
        scroll.setClipToPadding(false);
        scroll.setPadding(p16, Ui.dp(this, 4), p16, Ui.dp(this, 96));
        listContainer = new LinearLayout(this);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer, new ViewGroup.LayoutParams(-1, -2));
        col.addView(scroll, Ui.lp(-1, 0, 1f));
        root.addView(col, new FrameLayout.LayoutParams(-1, -1));

        ImageButton fab = new ImageButton(this);
        fab.setBackground(Ui.rect(this, Ui.BG_FAB, 16));
        fab.setImageDrawable(Ui.icon(Ui.IC_ADD, Ui.TEXT_PRI));
        fab.setPadding(p16, p16, p16, p16);
        fab.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            fab.setElevation(Ui.dp(this, 6));
        }
        fab.setOnClickListener(v -> showNameDialog(null));
        FrameLayout.LayoutParams fabLp = new FrameLayout.LayoutParams(Ui.dp(this, 56), Ui.dp(this, 56), Gravity.BOTTOM | Gravity.END);
        fabLp.setMargins(0, 0, p16, Ui.dp(this, 20));
        root.addView(fab, fabLp);

        setContentView(root);
    }

    private String getSelectedName() {
        String key = (mode == MainActivity.CHANNEL_MODE_LEFT) ? MainActivity.KEY_SELECTED_PRESET_LEFT
                : (mode == MainActivity.CHANNEL_MODE_RIGHT) ? MainActivity.KEY_SELECTED_PRESET_RIGHT
                : MainActivity.KEY_SELECTED_PRESET_BOTH;
        return prefs.getString(key, prefs.getString(MainActivity.KEY_SELECTED_PRESET_BOTH, "Neutral"));
    }

    private void loadTemplates() {
        templates.clear();
        templates.add(new ToneTemplate("Neutral", new int[]{0, 0, 0, 0, 0}, true));
        templates.add(new ToneTemplate("FixMuddy", new int[]{0, -4, 0, 0, 0}, true));
        templates.add(new ToneTemplate("FixSharp", new int[]{0, 0, 0, -4, 0}, true));
        templates.add(new ToneTemplate("FixBoth", new int[]{0, -4, 0, -4, 0}, true));

        List<ToneTemplate> custom = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(prefs.getString(MainActivity.KEY_CUSTOM_TEMPLATES, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String name = o.optString("name", "").trim();
                if (name.isEmpty()) continue;
                int[] g = new int[MainActivity.BAND_COUNT], gL = new int[MainActivity.BAND_COUNT], gR = new int[MainActivity.BAND_COUNT];
                JSONArray gA = o.optJSONArray("gains"), lA = o.optJSONArray("gains_l"), rA = o.optJSONArray("gains_r");
                for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
                    g[b] = gA != null ? MainActivity.clampDb(gA.optInt(b, 0)) : 0;
                    gL[b] = lA != null ? MainActivity.clampDb(lA.optInt(b, g[b])) : g[b];
                    gR[b] = rA != null ? MainActivity.clampDb(rA.optInt(b, g[b])) : g[b];
                }
                int mg = MainActivity.clampDb(o.optInt("master_gain", 0));
                int cd = MainActivity.clampCeilingDb(o.optInt("ceiling_db", 0));
                custom.add(new ToneTemplate(name, g, gL, gR, mg,
                        MainActivity.clampDb(o.optInt("master_gain_l", mg)),
                        MainActivity.clampDb(o.optInt("master_gain_r", mg)),
                        cd,
                        MainActivity.clampCeilingDb(o.optInt("ceiling_db_l", cd)),
                        MainActivity.clampCeilingDb(o.optInt("ceiling_db_r", cd)),
                        lA != null && rA != null, false));
            }
        } catch (JSONException ignored) {}
        Collections.sort(custom, (a, b) -> a.name.compareToIgnoreCase(b.name));
        templates.addAll(custom);
    }

    private void saveCustomTemplates() {
        List<ToneTemplate> builtIn = new ArrayList<>(), custom = new ArrayList<>();
        for (ToneTemplate t : templates) (t.builtIn ? builtIn : custom).add(t);
        Collections.sort(custom, (a, b) -> a.name.compareToIgnoreCase(b.name));
        templates.clear();
        templates.addAll(builtIn);
        templates.addAll(custom);

        JSONArray arr = new JSONArray();
        for (ToneTemplate t : custom) {
            try {
                JSONObject o = new JSONObject();
                o.put("name", t.name);
                JSONArray gA = new JSONArray(), lA = new JSONArray(), rA = new JSONArray();
                for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
                    gA.put(t.gains[b]);
                    lA.put(t.gainsL[b]);
                    rA.put(t.gainsR[b]);
                }
                o.put("gains", gA); o.put("gains_l", lA); o.put("gains_r", rA);
                o.put("master_gain", t.mg); o.put("master_gain_l", t.mgL); o.put("master_gain_r", t.mgR);
                o.put("ceiling_db", t.cd); o.put("ceiling_db_l", t.cdL); o.put("ceiling_db_r", t.cdR);
                arr.put(o);
            } catch (JSONException ignored) {}
        }
        prefs.edit().putString(MainActivity.KEY_CUSTOM_TEMPLATES, arr.toString()).commit();
    }

    private void renderList() {
        listContainer.removeAllViews();
        String sel = getSelectedName();
        int h58 = Ui.dp(this, 58), m10 = Ui.dp(this, 10), p18 = Ui.dp(this, 18), p16 = Ui.dp(this, 16), ic20 = Ui.dp(this, 20);

        for (ToneTemplate t : templates) {
            boolean isSel = t.name.equals(sel);
            LinearLayout row = new LinearLayout(this);
            row.setBackground(Ui.rect(this, isSel ? Ui.BG_CARD_SEL : Ui.BG_CARD, 20));
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(p18, 0, m10, 0);
            LinearLayout.LayoutParams rLp = Ui.lp(-1, h58);
            rLp.bottomMargin = m10;

            ImageView bars = new ImageView(this);
            bars.setImageDrawable(Ui.icon(Ui.IC_PRESET_BARS, Ui.TEXT_CH_OFF));
            row.addView(bars, Ui.lp(ic20, ic20));

            TextView tv = new TextView(this);
            tv.setText(t.name);
            tv.setTextColor(Ui.TEXT_PRI);
            tv.setTextSize(15f);
            tv.setSingleLine(true);
            LinearLayout.LayoutParams tvLp = Ui.lp(0, -2, 1f);
            tvLp.setMarginStart(p16);
            row.addView(tv, tvLp);

            if (isSel) {
                ImageView chk = new ImageView(this);
                chk.setImageDrawable(Ui.icon(Ui.IC_CHECK, Ui.TEXT_PRI));
                LinearLayout.LayoutParams cLp = Ui.lp(ic20, ic20);
                cLp.setMarginEnd(Ui.dp(this, 8));
                row.addView(chk, cLp);
            }

            if (!t.builtIn) {
                ImageButton more = new ImageButton(this);
                more.setBackground(null);
                more.setImageDrawable(Ui.icon(Ui.IC_MORE, Ui.TEXT_PRI));
                int p8 = Ui.dp(this, 8);
                more.setPadding(p8, p8, p8, p8);
                more.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
                more.setOnClickListener(v -> showPopupMenu(more, t));
                row.addView(more, Ui.lp(Ui.dp(this, 36), Ui.dp(this, 36)));
            }

            row.setOnClickListener(v -> applyTemplate(t));
            listContainer.addView(row, rLp);
        }
    }

    private void applyTemplate(ToneTemplate t) {
        SharedPreferences.Editor ed = prefs.edit();
        if (mode == MainActivity.CHANNEL_MODE_BOTH) {
            ed.putString(MainActivity.KEY_SELECTED_PRESET_BOTH, t.name);
            ed.putString(MainActivity.KEY_SELECTED_PRESET_LEFT, t.name);
            ed.putString(MainActivity.KEY_SELECTED_PRESET_RIGHT, t.name);
        } else {
            ed.putString(mode == MainActivity.CHANNEL_MODE_LEFT ? MainActivity.KEY_SELECTED_PRESET_LEFT : MainActivity.KEY_SELECTED_PRESET_RIGHT, t.name);
        }

        for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
            if (mode == MainActivity.CHANNEL_MODE_LEFT) ed.putInt(MainActivity.BAND_KEYS_LEFT[b], t.hasLR ? t.gainsL[b] : t.gains[b]);
            else if (mode == MainActivity.CHANNEL_MODE_RIGHT) ed.putInt(MainActivity.BAND_KEYS_RIGHT[b], t.hasLR ? t.gainsR[b] : t.gains[b]);
            else {
                ed.putInt(MainActivity.BAND_KEYS[b], t.gains[b]);
                ed.putInt(MainActivity.BAND_KEYS_LEFT[b], t.hasLR ? t.gainsL[b] : t.gains[b]);
                ed.putInt(MainActivity.BAND_KEYS_RIGHT[b], t.hasLR ? t.gainsR[b] : t.gains[b]);
            }
        }
        if (mode == MainActivity.CHANNEL_MODE_LEFT) {
            ed.putInt(MainActivity.KEY_MASTER_GAIN_DB_LEFT, t.hasLR ? t.mgL : t.mg);
            ed.putInt(MainActivity.KEY_CEILING_DB_LEFT, t.hasLR ? t.cdL : t.cd);
        } else if (mode == MainActivity.CHANNEL_MODE_RIGHT) {
            ed.putInt(MainActivity.KEY_MASTER_GAIN_DB_RIGHT, t.hasLR ? t.mgR : t.mg);
            ed.putInt(MainActivity.KEY_CEILING_DB_RIGHT, t.hasLR ? t.cdR : t.cd);
        } else {
            ed.putInt(MainActivity.KEY_MASTER_GAIN_DB, t.mg);
            ed.putInt(MainActivity.KEY_MASTER_GAIN_DB_LEFT, t.hasLR ? t.mgL : t.mg);
            ed.putInt(MainActivity.KEY_MASTER_GAIN_DB_RIGHT, t.hasLR ? t.mgR : t.mg);
            ed.putInt(MainActivity.KEY_CEILING_DB, t.cd);
            ed.putInt(MainActivity.KEY_CEILING_DB_LEFT, t.hasLR ? t.cdL : t.cd);
            ed.putInt(MainActivity.KEY_CEILING_DB_RIGHT, t.hasLR ? t.cdR : t.cd);
        }
        ed.commit();
        MainActivity.syncToBinary(this, prefs);
        ToneControlService.startOrUpdateService(this, null);
        renderList();
    }

    private void showPopupMenu(View anchor, ToneTemplate t) {
        LinearLayout menu = new LinearLayout(this);
        menu.setOrientation(LinearLayout.VERTICAL);
        menu.setBackground(Ui.rect(this, Ui.BG_SCREEN, 16));
        menu.setMinimumWidth(Ui.dp(this, 188));
        int p8 = Ui.dp(this, 8);
        menu.setPadding(0, p8, 0, p8);

        final PopupWindow popup = new PopupWindow(menu, -2, -2, true);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) popup.setElevation(12f);

        menu.addView(makeMenuRow(Ui.IC_CHECK, "Overwrite preset", Ui.TEXT_PRI, () -> { popup.dismiss(); overwritePreset(t); }));
        menu.addView(makeMenuRow(Ui.IC_EDIT, "Rename preset", Ui.TEXT_PRI, () -> { popup.dismiss(); showNameDialog(t); }));
        menu.addView(makeMenuRow(Ui.IC_DELETE, "Delete preset", Ui.TEXT_DANGER, () -> {
            popup.dismiss();
            int pos = templates.indexOf(t);
            if (pos < 0) return;
            boolean wasSel = t.name.equals(getSelectedName());
            templates.remove(pos);
            saveCustomTemplates();
            if (wasSel) applyTemplate(templates.get(Math.max(0, Math.min(pos, templates.size() - 1))));
            else renderList();
        }));

        menu.measure(View.MeasureSpec.UNSPECIFIED, View.MeasureSpec.UNSPECIFIED);
        popup.showAsDropDown(anchor, -menu.getMeasuredWidth() + anchor.getWidth(), -anchor.getHeight() - menu.getMeasuredHeight() + 16, Gravity.NO_GRAVITY);
    }

    private LinearLayout makeMenuRow(int ic, String text, int color, Runnable onClick) {
        LinearLayout row = new LinearLayout(this);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(Ui.dp(this, 16), 0, Ui.dp(this, 18), 0);
        row.setLayoutParams(Ui.lp(-1, Ui.dp(this, 46)));
        ImageView iv = new ImageView(this);
        iv.setImageDrawable(Ui.icon(ic, color));
        row.addView(iv, Ui.lp(Ui.dp(this, 20), Ui.dp(this, 20)));
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(14f);
        LinearLayout.LayoutParams lp = Ui.lp(-2, -2);
        lp.setMarginStart(Ui.dp(this, 14));
        row.addView(tv, lp);
        row.setOnClickListener(v -> onClick.run());
        return row;
    }

    private void showNameDialog(ToneTemplate renameTarget) {
        final Dialog dlg = new Dialog(this);
        dlg.requestWindowFeature(Window.FEATURE_NO_TITLE);
        boolean isRename = (renameTarget != null);

        int p24 = Ui.dp(this, 24);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setGravity(Gravity.CENTER_HORIZONTAL);
        root.setBackground(Ui.rect(this, Ui.BG_DLG, 28));
        root.setPadding(p24, p24, p24, p24);
        root.setLayoutParams(new ViewGroup.LayoutParams(Ui.dp(this, 320), -2));

        ImageView ic = new ImageView(this);
        ic.setImageDrawable(Ui.icon(isRename ? Ui.IC_EDIT : Ui.IC_ADD, Ui.TEXT_PRI));
        root.addView(ic, Ui.lp(p24, p24));

        TextView title = new TextView(this);
        title.setText(isRename ? "Rename preset" : "New preset");
        title.setTextColor(Ui.TEXT_PRI);
        title.setTextSize(22f);
        LinearLayout.LayoutParams tLp = Ui.lp(-2, -2);
        tLp.topMargin = Ui.dp(this, 14);
        root.addView(title, tLp);

        FrameLayout fieldWrap = new FrameLayout(this);
        LinearLayout.LayoutParams fwLp = Ui.lp(-1, -2);
        fwLp.topMargin = Ui.dp(this, 18);

        FrameLayout box = new FrameLayout(this);
        box.setPadding(Ui.dp(this, 14), 0, Ui.dp(this, 14), 0);
        FrameLayout.LayoutParams bLp = new FrameLayout.LayoutParams(-1, Ui.dp(this, 52));
        bLp.topMargin = Ui.dp(this, 8);

        EditText edit = new EditText(this);
        edit.setBackground(null);
        edit.setHint("Preset name");
        edit.setHintTextColor(Ui.TEXT_SEC);
        edit.setTextColor(Ui.TEXT_PRI);
        edit.setTextSize(15f);
        edit.setSingleLine(true);
        if (isRename) {
            edit.setText(renameTarget.name);
            edit.setSelection(renameTarget.name.length());
        }
        box.addView(edit, new FrameLayout.LayoutParams(-1, -1));
        fieldWrap.addView(box, bLp);

        TextView flLbl = new TextView(this);
        flLbl.setText("Preset name");
        flLbl.setBackgroundColor(Ui.BG_DLG);
        flLbl.setPadding(Ui.dp(this, 4), 0, Ui.dp(this, 4), 0);
        flLbl.setTextSize(12f);
        FrameLayout.LayoutParams flLp = new FrameLayout.LayoutParams(-2, -2);
        flLp.setMarginStart(Ui.dp(this, 12));
        fieldWrap.addView(flLbl, flLp);
        root.addView(fieldWrap, fwLp);

        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams bsLp = Ui.lp(-1, -2);
        bsLp.topMargin = p24;

        Button btnCancel = new Button(this);
        btnCancel.setBackground(null);
        btnCancel.setText("Cancel");
        btnCancel.setAllCaps(false);
        btnCancel.setTextColor(Ui.ACCENT);
        btnCancel.setTextSize(14f);
        btns.addView(btnCancel, Ui.lp(-2, Ui.dp(this, 40)));

        Button btnOk = new Button(this);
        btnOk.setText("OK");
        btnOk.setSingleLine(true);
        btnOk.setMinWidth(Ui.dp(this, 68));
        btnOk.setAllCaps(false);
        btnOk.setTextSize(14f);
        btnOk.setPadding(Ui.dp(this, 20), 0, Ui.dp(this, 20), 0);
        LinearLayout.LayoutParams okLp = Ui.lp(-2, Ui.dp(this, 40));
        okLp.setMarginStart(Ui.dp(this, 8));
        btns.addView(btnOk, okLp);
        root.addView(btns, bsLp);

        Runnable sync = () -> {
            boolean ok = !edit.getText().toString().trim().isEmpty();
            btnOk.setEnabled(ok);
            btnOk.setBackground(Ui.rect(this, ok ? Ui.ACCENT : Ui.BG_DLG_DIS, 20));
            btnOk.setTextColor(ok ? Ui.BG_SCREEN : 0xFF6C707D);
            boolean showLbl = edit.hasFocus() || !edit.getText().toString().isEmpty();
            flLbl.setVisibility(showLbl ? View.VISIBLE : View.GONE);
            edit.setHint(showLbl ? "" : "Preset name");
            box.setBackground(Ui.outline(this, edit.hasFocus() ? Ui.ACCENT : 0xFF7A7E8C, edit.hasFocus() ? 1.8f : 1.5f, 6));
            flLbl.setTextColor(edit.hasFocus() ? Ui.ACCENT : Ui.TEXT_SEC);
        };
        edit.setOnFocusChangeListener((v, f) -> sync.run());
        edit.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { sync.run(); }
        });
        sync.run();

        btnCancel.setOnClickListener(v -> dlg.dismiss());
        btnOk.setOnClickListener(v -> {
            String name = edit.getText().toString().trim();
            if (name.isEmpty()) return;
            if (isRename) {
                for (ToneTemplate t : templates) if (t != renameTarget && t.name.equalsIgnoreCase(name)) return;
                String old = renameTarget.name;
                renameTarget.name = name;
                saveCustomTemplates();
                SharedPreferences.Editor ed = prefs.edit();
                if (old.equals(prefs.getString(MainActivity.KEY_SELECTED_PRESET_BOTH, ""))) ed.putString(MainActivity.KEY_SELECTED_PRESET_BOTH, name);
                if (old.equals(prefs.getString(MainActivity.KEY_SELECTED_PRESET_LEFT, ""))) ed.putString(MainActivity.KEY_SELECTED_PRESET_LEFT, name);
                if (old.equals(prefs.getString(MainActivity.KEY_SELECTED_PRESET_RIGHT, ""))) ed.putString(MainActivity.KEY_SELECTED_PRESET_RIGHT, name);
                ed.commit();
                renderList();
            } else {
                createPreset(name);
            }
            dlg.dismiss();
        });

        dlg.setContentView(root);
        dlg.show();
        if (dlg.getWindow() != null) {
            dlg.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dlg.getWindow().setLayout(Ui.dp(this, 320), ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void overwritePreset(ToneTemplate target) {
        if (target == null || target.builtIn) return;
        createPreset(target.name);
    }

    private void createPreset(String name) {
        int[] g = new int[MainActivity.BAND_COUNT], gL = new int[MainActivity.BAND_COUNT], gR = new int[MainActivity.BAND_COUNT];
        for (int b = 0; b < MainActivity.BAND_COUNT; b++) {
            int vB = MainActivity.clampDb(prefs.getInt(MainActivity.BAND_KEYS[b], 0));
            gL[b] = MainActivity.clampDb(prefs.getInt(MainActivity.BAND_KEYS_LEFT[b], vB));
            gR[b] = MainActivity.clampDb(prefs.getInt(MainActivity.BAND_KEYS_RIGHT[b], vB));
            g[b] = mode == MainActivity.CHANNEL_MODE_LEFT ? gL[b] : mode == MainActivity.CHANNEL_MODE_RIGHT ? gR[b] : vB;
        }
        int mgB = MainActivity.clampDb(prefs.getInt(MainActivity.KEY_MASTER_GAIN_DB, 0));
        int mgL = MainActivity.clampDb(prefs.getInt(MainActivity.KEY_MASTER_GAIN_DB_LEFT, mgB));
        int mgR = MainActivity.clampDb(prefs.getInt(MainActivity.KEY_MASTER_GAIN_DB_RIGHT, mgB));
        int mg = mode == MainActivity.CHANNEL_MODE_LEFT ? mgL : mode == MainActivity.CHANNEL_MODE_RIGHT ? mgR : mgB;

        int cdB = MainActivity.clampCeilingDb(prefs.getInt(MainActivity.KEY_CEILING_DB, 0));
        int cdL = MainActivity.clampCeilingDb(prefs.getInt(MainActivity.KEY_CEILING_DB_LEFT, cdB));
        int cdR = MainActivity.clampCeilingDb(prefs.getInt(MainActivity.KEY_CEILING_DB_RIGHT, cdB));
        int cd = mode == MainActivity.CHANNEL_MODE_LEFT ? cdL : mode == MainActivity.CHANNEL_MODE_RIGHT ? cdR : cdB;

        ToneTemplate target = null;
        for (ToneTemplate t : templates) {
            if (t.name.equalsIgnoreCase(name)) {
                if (t.builtIn) return;
                target = t;
                break;
            }
        }
        if (target != null) {
            System.arraycopy(g, 0, target.gains, 0, MainActivity.BAND_COUNT);
            System.arraycopy(gL, 0, target.gainsL, 0, MainActivity.BAND_COUNT);
            System.arraycopy(gR, 0, target.gainsR, 0, MainActivity.BAND_COUNT);
            target.mg = mg; target.mgL = mgL; target.mgR = mgR;
            target.cd = cd; target.cdL = cdL; target.cdR = cdR;
        } else {
            target = new ToneTemplate(name, g, gL, gR, mg, mgL, mgR, cd, cdL, cdR, true, false);
            templates.add(target);
        }
        saveCustomTemplates();
        applyTemplate(target);
    }
}
