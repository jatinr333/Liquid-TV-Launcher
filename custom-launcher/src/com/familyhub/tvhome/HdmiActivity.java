package com.familyhub.tvhome;

import android.app.Activity;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.media.tv.TvInputInfo;
import android.media.tv.TvInputManager;
import android.media.tv.TvView;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * HDMI / tuner input picker and player for Fire TV Edition sets.
 *
 * Fire OS locks input switching to Amazon-signed apps, so — like other
 * Fire TV launchers — inputs are played in this activity's own TvView.
 * Picture, sound and HDR come from the TV input service itself.
 */
public class HdmiActivity extends Activity {

    private LinearLayout listCol;
    private View listView;
    private View playerView;
    private TvView tvView;
    private View firstRow;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        android.widget.FrameLayout root = new android.widget.FrameLayout(this);
        root.setBackgroundColor(Color.BLACK);

        listView = buildListView();
        root.addView(listView, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        android.widget.FrameLayout player = new android.widget.FrameLayout(this);
        player.setBackgroundColor(Color.BLACK);
        tvView = new TvView(this);
        // Default TvView surface type (view-created) is what we want.
        player.addView(tvView, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        TextView hint = makeText(14, Color.parseColor("#B9D2F2"), false);
        hint.setText("BACK returns to inputs");
        android.widget.FrameLayout.LayoutParams hintParams = new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintParams.gravity = Gravity.BOTTOM | Gravity.LEFT;
        hintParams.setMargins(dp(28), 0, 0, dp(24));
        player.addView(hint, hintParams);
        playerView = player;
        playerView.setVisibility(View.GONE);
        root.addView(playerView, new android.widget.FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        setContentView(root);
        populateInputs();
        root.post(new Runnable() {
            @Override public void run() {
                if (firstRow != null) {
                    firstRow.requestFocus();
                }
            }
        });
    }

    private View buildListView() {
        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Color.parseColor("#0A1424"));
        listCol = new LinearLayout(this);
        listCol.setOrientation(LinearLayout.VERTICAL);
        listCol.setPadding(dp(48), dp(36), dp(48), dp(36));
        scroll.addView(listCol, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView title = makeText(28, Color.WHITE, true);
        title.setText("TV Inputs");
        listCol.addView(title);

        TextView sub = makeText(15, Color.parseColor("#AFC9EC"), false);
        sub.setText("Select an input · BACK returns here while watching");
        LinearLayout.LayoutParams subParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        subParams.setMargins(0, dp(6), 0, dp(22));
        sub.setLayoutParams(subParams);
        listCol.addView(sub);
        return scroll;
    }

    private void populateInputs() {
        List<TvInputInfo> inputs = new ArrayList<>();
        try {
            TvInputManager tm = (TvInputManager) getSystemService(Context.TV_INPUT_SERVICE);
            if (tm != null) {
                inputs.addAll(tm.getTvInputList());
            }
        } catch (Exception e) {
            toast("Could not list TV inputs: " + e.getMessage());
            return;
        }
        Collections.sort(inputs, new Comparator<TvInputInfo>() {
            @Override public int compare(TvInputInfo a, TvInputInfo b) {
                return String.CASE_INSENSITIVE_ORDER.compare(labelOf(a), labelOf(b));
            }
        });
        if (inputs.isEmpty()) {
            TextView none = makeText(17, Color.parseColor("#AFC9EC"), false);
            none.setText("No TV inputs found on this TV.");
            listCol.addView(none);
            return;
        }
        for (final TvInputInfo info : inputs) {
            final String label = labelOf(info);
            TextView row = makeText(19, Color.WHITE, false);
            row.setText(label);
            row.setPadding(dp(24), dp(16), dp(24), dp(16));
            row.setFocusable(true);
            row.setBackground(rowBackground());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, 0, dp(12));
            row.setLayoutParams(lp);
            row.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) {
                    playInput(info.getId(), label);
                }
            });
            row.setOnFocusChangeListener(new View.OnFocusChangeListener() {
                @Override public void onFocusChange(View v, boolean hasFocus) {
                    v.animate().scaleX(hasFocus ? 1.03f : 1f)
                            .scaleY(hasFocus ? 1.03f : 1f).setDuration(120).start();
                }
            });
            if (firstRow == null) {
                firstRow = row;
            }
            listCol.addView(row);
        }
    }

    private String labelOf(TvInputInfo info) {
        try {
            CharSequence label = info.loadLabel(this);
            if (label != null && label.length() > 0) {
                return label.toString();
            }
        } catch (Exception ignored) {
        }
        return info.getId();
    }

    private void playInput(String inputId, String label) {
        listView.setVisibility(View.GONE);
        playerView.setVisibility(View.VISIBLE);
        try {
            tvView.tune(inputId, null);
        } catch (Exception e) {
            toast("Could not open " + label);
            backToList();
        }
    }

    private void backToList() {
        try {
            tvView.reset();
        } catch (Exception ignored) {
        }
        playerView.setVisibility(View.GONE);
        listView.setVisibility(View.VISIBLE);
        if (firstRow != null) {
            firstRow.requestFocus();
        }
    }

    @Override
    public boolean onKeyDown(int keyCode, KeyEvent event) {
        if (keyCode == KeyEvent.KEYCODE_BACK && playerView.getVisibility() == View.VISIBLE) {
            backToList();
            return true;
        }
        return super.onKeyDown(keyCode, event);
    }

    @Override
    protected void onDestroy() {
        try {
            tvView.reset();
        } catch (Exception ignored) {
        }
        super.onDestroy();
    }

    private GradientDrawable rowBackground() {
        GradientDrawable g = new GradientDrawable();
        g.setColor(Color.parseColor("#14263F"));
        g.setCornerRadius(dp(16));
        g.setStroke(dp(1), Color.parseColor("#334D7C"));
        return g;
    }

    private TextView makeText(int sp, int color, boolean bold) {
        TextView tv = new TextView(this);
        tv.setTextSize(sp);
        tv.setTextColor(color);
        tv.setShadowLayer(dp(6), 0, dp(2), Color.parseColor("#AA000000"));
        if (bold) {
            tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        }
        return tv;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
