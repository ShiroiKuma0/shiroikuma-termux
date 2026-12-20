package com.termux.shiroikuma.ui;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.widget.TextViewCompat;

import com.google.android.material.button.MaterialButton;
import com.termux.R;
import com.termux.app.TermuxActivity;

import static com.termux.shiroikuma.ui.ShiroikumaTheme.*;

/**
 * shiroikuma-termux: the sessions drawer in the black-yellow look (白い熊, 2026-12-20).
 *
 * <ul>
 * <li>Header: upstream's bare gear becomes two full-width pills with their icons and › —
 *     「Settings」 (the gear's own click) and 「白い熊 Termux UI」 (until now only the gear's long press).</li>
 * <li>Session rows: a terminal icon at the left, the current session framed (never filled), and a
 *     red ✕ at the right — a tap on it asks, then kills the session
 *     ({@link ShiroikumaSessionMenu#confirmKill}).</li>
 * <li>KEYBOARD / NEW SESSION: outlined pills with icons, not upper-case text; New session is the
 *     main one (3 dp, bold). Upstream's click and long-press handlers stay on the same buttons.</li>
 * <li>The width as dragged at the splitter ({@link ShiroikumaDrawerView}).</li>
 * </ul>
 */
public final class ShiroikumaDrawer {

    private static final String TAG_HEADER = "shiroikuma_drawer_header";

    private ShiroikumaDrawer() {
    }

    /** Runs from {@link ShiroikumaChrome#apply} on every styling pass; idempotent. */
    public static void apply(@NonNull final TermuxActivity activity) {
        final Context c = activity;
        View drawer = activity.findViewById(R.id.left_drawer);
        if (drawer == null) return;
        drawer.setBackgroundColor(color(c, DRAWER_BG));
        if (drawer instanceof ShiroikumaDrawerView) {
            ((ShiroikumaDrawerView) drawer).applyStoredWidth();
            drawer.invalidate();
        }

        // ---- header pills in place of the gear ----
        final ImageButton gear = activity.findViewById(R.id.settings_button);
        if (gear != null && gear.getParent() instanceof LinearLayout) {
            LinearLayout header = (LinearLayout) gear.getParent();
            gear.setVisibility(View.GONE);
            View old = header.findViewWithTag(TAG_HEADER);
            if (old != null) header.removeView(old);
            header.setOrientation(LinearLayout.VERTICAL);
            LinearLayout box = new LinearLayout(c);
            box.setTag(TAG_HEADER);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setPadding(0, dp(c, 4), dp(c, 6), dp(c, 4));
            View settings = headerPill(c, ShiroikumaIcons.ICON_GEAR, DRAWER_ICON_SETTINGS, c.getString(R.string.action_open_settings));
            settings.setOnClickListener(v -> gear.performClick());
            settings.setOnLongClickListener(v -> gear.performLongClick());
            box.addView(settings);
            View ui = headerPill(c, ShiroikumaIcons.ICON_SLIDERS, DRAWER_ICON_UI, c.getString(R.string.action_style_terminal));
            ui.setOnClickListener(v -> ShiroikumaUiActivity.open(activity));
            box.addView(ui);
            header.addView(box, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        }

        // The stock grey hairline between session rows goes; the frame marks the current one.
        android.widget.ListView list = activity.findViewById(R.id.terminal_sessions_list);
        if (list != null) {
            list.setDivider(null);
            list.setDividerHeight(0);
        }

        // ---- KEYBOARD / NEW SESSION ----
        styleBottomPill(c, activity.findViewById(R.id.toggle_keyboard_button), ShiroikumaIcons.ICON_KEYBOARD, DRAWER_ICON_KEYBOARD, false);
        styleBottomPill(c, activity.findViewById(R.id.new_session_button), ShiroikumaIcons.ICON_ADD, DRAWER_ICON_NEW, true);
        View bar = activity.findViewById(R.id.new_session_button);
        // The two stand one above the other, full width like the header pills, so neither label is cut.
        if (bar != null && bar.getParent() instanceof LinearLayout) {
            LinearLayout bottom = (LinearLayout) bar.getParent();
            bottom.setOrientation(LinearLayout.VERTICAL);
            bottom.setPadding(0, dp(c, 4), dp(c, 6), dp(c, 6));
        }
    }

    @NonNull
    private static View headerPill(@NonNull Context c, int iconId, @NonNull String iconRole, @NonNull CharSequence text) {
        int ink = color(c, DRAWER_BUTTON_TEXT);
        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 40));
        lp.setMargins(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
        row.setLayoutParams(lp);
        row.setBackground(ShiroikumaMenus.pill(c, ink));

        ImageView icon = new ImageView(c);
        icon.setImageDrawable(new ShiroikumaIcons(c, iconId, color(c, iconRole)));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(dp(c, 22), dp(c, 22));
        iconLp.setMarginStart(dp(c, 10));
        row.addView(icon, iconLp);

        TextView label = new TextView(c);
        label.setText(text);
        label.setTextColor(ink);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        label.setMaxLines(1);
        // A narrow drawer shrinks the label (down to 10 sp) before it would be cut off.
        TextViewCompat.setAutoSizeTextTypeUniformWithConfiguration(label, 10, 15, 1, TypedValue.COMPLEX_UNIT_SP);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, dp(c, 24), 1f);
        labelLp.setMarginStart(dp(c, 8));
        labelLp.setMarginEnd(dp(c, 4));
        row.addView(label, labelLp);

        ImageView chevron = new ImageView(c);
        chevron.setImageDrawable(new ShiroikumaIcons(c, ShiroikumaIcons.ICON_CHEVRON, ink));
        LinearLayout.LayoutParams chevronLp = new LinearLayout.LayoutParams(dp(c, 20), dp(c, 20));
        chevronLp.setMarginEnd(dp(c, 10));
        row.addView(chevron, chevronLp);
        return row;
    }

    private static void styleBottomPill(@NonNull Context c, @Nullable View v, int iconId, @NonNull String iconRole, boolean main) {
        if (!(v instanceof MaterialButton)) return;
        MaterialButton b = (MaterialButton) v;
        int ink = color(c, DRAWER_BUTTON_TEXT);
        b.setAllCaps(false);
        b.setTextColor(ink);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        b.setTypeface(Typeface.DEFAULT, main ? Typeface.BOLD : Typeface.NORMAL);
        b.setMaxLines(1);
        b.setEllipsize(TextUtils.TruncateAt.END);
        b.setBackgroundTintList(ColorStateList.valueOf(Color.TRANSPARENT));
        b.setStrokeColor(ColorStateList.valueOf(ink));
        b.setStrokeWidth(Math.max(1, Math.round((main ? 3f : 1.25f) * c.getResources().getDisplayMetrics().density)));
        b.setCornerRadius(dp(c, 50));
        b.setRippleColor(ColorStateList.valueOf(withAlpha(ink, 0x33)));
        b.setIcon(new ShiroikumaIcons(c, iconId, color(c, iconRole), 18));
        b.setIconTint(null);
        b.setIconSize(dp(c, 18));
        b.setIconPadding(dp(c, 6));
        b.setIconGravity(MaterialButton.ICON_GRAVITY_START);
        b.setGravity(Gravity.START | Gravity.CENTER_VERTICAL);
        b.setInsetTop(0);
        b.setInsetBottom(0);
        b.setMinHeight(dp(c, 40));
        b.setMinimumHeight(dp(c, 40));
        b.setPadding(dp(c, 10), 0, dp(c, 10), 0);
        b.setIconPadding(dp(c, 8));
        ViewGroup.LayoutParams lp = b.getLayoutParams();
        if (lp instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams llp = (LinearLayout.LayoutParams) lp;
            llp.width = ViewGroup.LayoutParams.MATCH_PARENT;
            llp.height = dp(c, 40);
            llp.weight = 0;
            llp.setMargins(dp(c, 8), dp(c, 3), dp(c, 8), dp(c, 3));
            b.setLayoutParams(llp);
        }
    }

    // ---- session rows ----------------------------------------------------------------------------

    /**
     * One session row (hooked at the end of {@code TermuxSessionsListViewController.getView()}):
     * text colour and size, the terminal icon, the frame of the current session, and the ✕ that
     * runs {@code onKill}.
     */
    @SuppressLint("ClickableViewAccessibility")
    public static void styleSessionRow(@NonNull final TextView title, boolean dead, @Nullable final Runnable onKill) {
        Context c = title.getContext();
        int text = color(c, dead ? SESSION_DEAD_TEXT : SESSION_TEXT);
        title.setTextColor(text);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, value(c, SESSION_TEXT_SIZE_SP));
        title.setSingleLine(false);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);

        // The frame of the current session: an outlined rounded box inset from the row edges.
        GradientDrawable frame = new GradientDrawable();
        frame.setColor(Color.TRANSPARENT);
        frame.setStroke(dp(c, 2), color(c, SESSION_SELECTED_FRAME));
        frame.setCornerRadius(dp(c, 10));
        int ih = dp(c, 6), iv = dp(c, 2);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_activated}, new InsetDrawable(frame, ih, iv, dp(c, 18), iv));
        states.addState(new int[0], new ColorDrawable(Color.TRANSPARENT));
        title.setBackground(new RippleDrawable(ColorStateList.valueOf(withAlpha(text, 0x33)), states, null));

        int iconSize = dp(c, 22);
        Drawable icon = new ShiroikumaIcons(c, ShiroikumaIcons.ICON_TERMINAL, dead ? text : color(c, SESSION_ICON), 22);
        icon.setBounds(0, 0, iconSize, iconSize);
        final Drawable kill = onKill == null ? null : new ShiroikumaIcons(c, ShiroikumaIcons.ICON_CANCEL, color(c, SESSION_KILL), 22);
        if (kill != null) kill.setBounds(0, 0, iconSize, iconSize);
        title.setCompoundDrawablesRelative(icon, null, kill, null);
        title.setCompoundDrawablePadding(dp(c, 10));
        // Room at the right for the splitter's grab strip, so the ✕ never sits under it.
        title.setPaddingRelative(dp(c, 14), dp(c, 6), dp(c, 26), dp(c, 6));

        if (kill == null) {
            title.setOnTouchListener(null);
            return;
        }
        // A tap on the ✕ (and a little around it) kills; elsewhere the row behaves as before.
        final int hit = dp(c, 44);
        final boolean[] armed = {false};
        title.setOnTouchListener((v, ev) -> {
            boolean onX = ev.getX() >= v.getWidth() - v.getPaddingEnd() - hit && ev.getX() <= v.getWidth() - dp(c, 14);
            switch (ev.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    armed[0] = onX;
                    return onX;
                case MotionEvent.ACTION_UP:
                    if (armed[0]) {
                        armed[0] = false;
                        if (onX) {
                            v.performHapticFeedback(android.view.HapticFeedbackConstants.VIRTUAL_KEY);
                            onKill.run();
                        }
                        return true;
                    }
                    return false;
                case MotionEvent.ACTION_CANCEL:
                    boolean was = armed[0];
                    armed[0] = false;
                    return was;
                default:
                    return armed[0];
            }
        });
    }

    static int dp(@NonNull Context c, float v) {
        return ShiroikumaDialogs.dp(c, v);
    }

    static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }
}
