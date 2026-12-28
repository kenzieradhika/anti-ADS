package id.wok.antiiklan;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.os.Bundle;
import android.provider.Settings;
import android.graphics.Typeface;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Helps the user configure Android's system Private DNS. Android owns the
 * configuration and sends DNS queries to the provider chosen by the user.
 * This app neither runs a VPN nor modifies any game.
 */
public final class MainActivity extends Activity {
    private static final int BACKGROUND = 0xFF0B1420;
    private static final int ACCENT = 0xFF52E1A8;
    private static final int TEXT = 0xFFF1F6FB;
    private static final int MUTED = 0xFF91A6BA;
    private static final int BUTTON_TEXT = 0xFF06251C;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(dp(24), dp(24), dp(24), dp(24));
        layout.setBackgroundColor(BACKGROUND);
        scroll.addView(layout, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        label(layout, R.string.app_name, 30, ACCENT, true);
        label(layout, R.string.subtitle, 16, MUTED, false);
        label(layout, R.string.tagline, 21, TEXT, true);
        label(layout, R.string.step_copy, 16, TEXT, false);
        TextView hostname = label(layout, R.string.dns_hostname, 18, ACCENT, true);
        hostname.setTextIsSelectable(true);
        button(layout, R.string.copy, this::copyDns);
        label(layout, R.string.step_settings, 16, TEXT, false);
        button(layout, R.string.settings, this::openNetworkSettings);
        label(layout, R.string.step_restart, 16, TEXT, false);
        label(layout, R.string.notice, 15, MUTED, false);
        label(layout, R.string.disclosure, 14, MUTED, false);
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private TextView label(LinearLayout parent, int textId, float size,
                           int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(textId);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setPadding(0, dp(8), 0, dp(8));
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        parent.addView(view, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return view;
    }

    private void button(LinearLayout parent, int textId, Runnable action) {
        Button view = new Button(this);
        view.setText(textId);
        view.setAllCaps(false);
        view.setTextColor(BUTTON_TEXT);
        view.setBackgroundTintList(ColorStateList.valueOf(ACCENT));
        view.setMinHeight(dp(52));
        view.setOnClickListener(v -> action.run());
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(4);
        params.bottomMargin = dp(12);
        parent.addView(view, params);
    }

    private void copyDns() {
        ClipboardManager clipboard = getSystemService(ClipboardManager.class);
        if (clipboard == null) {
            Toast.makeText(this, R.string.copy_failed, Toast.LENGTH_LONG).show();
            return;
        }
        clipboard.setPrimaryClip(ClipData.newPlainText("DNS anti-iklan",
                getString(R.string.dns_hostname)));
        Toast.makeText(this, R.string.copied, Toast.LENGTH_LONG).show();
    }

    private void openNetworkSettings() {
        // Private DNS must be configured with the user's confirmation.
        // OEM settings layouts may differ, so fall back to general settings.
        try {
            startActivity(new Intent(Settings.ACTION_WIRELESS_SETTINGS));
        } catch (ActivityNotFoundException | SecurityException first) {
            try {
                startActivity(new Intent(Settings.ACTION_SETTINGS));
            } catch (ActivityNotFoundException | SecurityException second) {
                Toast.makeText(this, R.string.settings_failed, Toast.LENGTH_LONG).show();
            }
        }
    }
}
