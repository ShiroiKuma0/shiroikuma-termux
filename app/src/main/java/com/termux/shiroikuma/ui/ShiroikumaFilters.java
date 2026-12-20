package com.termux.shiroikuma.ui;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.Context;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.termux.R;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.termux.shiroikuma.ui.ShiroikumaTheme.*;

/**
 * shiroikuma-termux: the parts of the black-yellow filter head ("Filters — one look for every
 * list that is narrowed", settled 2026-12-15) — the frame of a chip with its glow, the chip and
 * token, the share bar, the fold button, and the stored arrangement of a screen's filters (order
 * of the chips in each group, the pins in the row, fold-under open and its size).
 *
 * <p>Every measure and colour is a role of the UI page's section 「Filters」. On = a frame of
 * {@link ShiroikumaTheme#FILTER_ON_FRAME_DP} in the filter's colour, bold text and the glow;
 * never a fill. The glow is used here and nowhere else in the app.
 *
 * <p>The arrangement lives in {@code shiroikuma_ui} under {@link ShiroikumaTheme#FILTERS_PREFIX}
 * — so it travels in the export and is kept by 「Reset all to defaults」; 「Reset filter order」
 * ({@link #resetOrder}) restores the default order and pins.
 */
public final class ShiroikumaFilters {

    private ShiroikumaFilters() {
    }

    static int dp(@NonNull Context c, float v) {
        return ShiroikumaDialogs.dp(c, v);
    }

    /** The thin frame of a chip that is off. */
    static float thinPx(@NonNull Context c) {
        return 1.25f * c.getResources().getDisplayMetrics().density;
    }

    static float onPx(@NonNull Context c) {
        return Math.max(1, dp(c, value(c, FILTER_ON_FRAME_DP)));
    }

    static float glowPx(@NonNull Context c) {
        return dp(c, value(c, FILTER_GLOW_DP));
    }

    // ---- the frame: an outlined pill, glowing when on -------------------------------------------

    /**
     * An outlined rounded frame inset by the glow, so that every chip of a line has the same
     * outer size whether it glows or not. Needs a software layer when it glows (a blur mask
     * filter is not drawn by the hardware renderer below API 28).
     */
    static final class Frame extends Drawable {
        private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final float mStrokePx, mInsetPx, mGlowPx, mRadiusPx;

        /** {@code radiusPx} < 0 = a full pill. */
        Frame(int color, float strokePx, float insetPx, float glowPx, float radiusPx) {
            mStrokePx = strokePx;
            mInsetPx = insetPx;
            mGlowPx = glowPx;
            mRadiusPx = radiusPx;
            mStroke.setStyle(Paint.Style.STROKE);
            mStroke.setStrokeWidth(strokePx);
            mStroke.setColor(color);
            mGlow.setStyle(Paint.Style.STROKE);
            mGlow.setStrokeWidth(strokePx * 2);
            mGlow.setColor(ShiroikumaTheme.withAlpha(color, 190));
            if (glowPx > 0) mGlow.setMaskFilter(new BlurMaskFilter(glowPx, BlurMaskFilter.Blur.NORMAL));
        }

        @Override
        public void draw(@NonNull Canvas c) {
            Rect b = getBounds();
            float in = mInsetPx + mStrokePx / 2f;
            mRect.set(b.left + in, b.top + in, b.right - in, b.bottom - in);
            float r = mRadiusPx < 0 ? mRect.height() / 2f : mRadiusPx;
            if (mGlowPx > 0) c.drawRoundRect(mRect, r, r, mGlow);
            c.drawRoundRect(mRect, r, r, mStroke);
        }

        @Override
        public void setAlpha(int alpha) {
        }

        @Override
        public void setColorFilter(@Nullable ColorFilter colorFilter) {
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    // ---- chips and tokens -----------------------------------------------------------------------

    /**
     * A filter chip: icon, label, the count after a thin bar ({@code count} < 0 = none) and,
     * for a token, a ✕ at the right. On = the thick frame, bold text and the glow.
     */
    @NonNull
    static TextView chip(@NonNull Context ctx, @NonNull CharSequence label, int icon, int color,
                         boolean on, int count, boolean xmark) {
        TextView tv = new TextView(ctx);
        SpannableStringBuilder sb = new SpannableStringBuilder(label);
        if (on) sb.setSpan(new StyleSpan(Typeface.BOLD), 0, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        if (count >= 0) {
            int s = sb.length();
            sb.append("  │  ");
            sb.setSpan(new ForegroundColorSpan(ShiroikumaTheme.withAlpha(color, 140)), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            s = sb.length();
            sb.append(String.valueOf(count));
            sb.setSpan(new StyleSpan(Typeface.BOLD), s, sb.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        tv.setText(sb);
        tv.setTextColor(color);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        tv.setSingleLine(true);
        tv.setGravity(Gravity.CENTER_VERTICAL);
        int iconPx = Math.round(tv.getTextSize() * 1.2f);
        Drawable start = ShiroikumaIcons.ofPx(icon, color, iconPx);
        start.setBounds(0, 0, iconPx, iconPx);
        Drawable end = null;
        if (xmark) {
            int x = Math.round(iconPx * 0.8f);
            end = ShiroikumaIcons.ofPx(ShiroikumaIcons.ICON_CANCEL, color, x);
            end.setBounds(0, 0, x, x);
        }
        tv.setCompoundDrawables(start, null, end, null);
        tv.setCompoundDrawablePadding(dp(ctx, 6));
        float glow = glowPx(ctx);
        int inset = Math.round(glow + onPx(ctx));
        tv.setPadding(inset + dp(ctx, 10), inset + dp(ctx, 5), inset + dp(ctx, 12), inset + dp(ctx, 5));
        tv.setBackground(new Frame(color, on ? onPx(ctx) : thinPx(ctx), glow, on ? glow : 0, -1));
        if (on && glow > 0) tv.setLayerType(View.LAYER_TYPE_SOFTWARE, null);
        return tv;
    }

    // ---- the share bar --------------------------------------------------------------------------

    /**
     * The thin bar of rounded segments under the search field, one per exclusive state, each as
     * wide as its share (with a smallest width so a small state can still be hit). A tap chooses
     * a state, a tap on the chosen one goes back to "All"; held, a segment shows a bubble with its
     * icon, name and count. The chosen segment is twice as high and glows, the others dim.
     */
    @SuppressLint("ViewConstructor")
    static final class ShareBar extends View {
        interface Listener {
            /** -1 = back to "All". */
            void onChoose(int index);
        }

        private final String[] mNames;
        private final int[] mIcons;
        private int[] mColors;
        private int[] mCounts;
        private int mChosen = -1;
        private final Listener mListener;
        private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF mRect = new RectF();
        private final float mBar, mGlowPx, mGap, mMin;
        private final int mDimAlpha;
        @Nullable private PopupWindow mBubble;
        private int mDownIndex = -1;
        private final Runnable mLongPress = () -> showBubble(mDownIndex);

        ShareBar(@NonNull Context ctx, @NonNull String[] names, @NonNull int[] icons, @NonNull int[] colors,
                 @NonNull int[] counts, @NonNull Listener listener) {
            super(ctx);
            mNames = names;
            mIcons = icons;
            mColors = colors;
            mCounts = counts;
            mListener = listener;
            mBar = Math.max(1, dp(ctx, value(ctx, FILTER_BAR_DP)));
            mGlowPx = glowPx(ctx);
            mGap = dp(ctx, 4);
            mMin = dp(ctx, 24);
            mDimAlpha = Math.round(255 * Math.max(0, Math.min(100, value(ctx, FILTER_BAR_DIM_PCT))) / 100f);
            if (mGlowPx > 0) mGlow.setMaskFilter(new BlurMaskFilter(mGlowPx, BlurMaskFilter.Blur.NORMAL));
            setLayerType(LAYER_TYPE_SOFTWARE, null);
        }

        void setChosen(int index) {
            if (index != mChosen) {
                mChosen = index;
                invalidate();
            }
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            int h = Math.round(mBar * 2 + mGlowPx * 2 + dp(getContext(), 8));
            setMeasuredDimension(MeasureSpec.getSize(widthSpec), h);
        }

        /** Left and right edge of every segment. */
        @NonNull
        private float[][] segments() {
            int n = mCounts.length;
            float pad = mGlowPx + dp(getContext(), 2);
            float avail = getWidth() - 2 * pad - mGap * (n - 1);
            int total = 0;
            for (int c : mCounts) total += c;
            float[] w = new float[n];
            if (total <= 0) {
                Arrays.fill(w, avail / n);
            } else {
                // the smallest width first, the rest shared by the others in proportion
                boolean[] fixed = new boolean[n];
                for (int pass = 0; pass < n; pass++) {
                    float left = avail;
                    int rest = 0;
                    for (int i = 0; i < n; i++) if (fixed[i]) left -= mMin; else rest += mCounts[i];
                    boolean again = false;
                    for (int i = 0; i < n; i++) {
                        if (fixed[i]) {
                            w[i] = mMin;
                        } else {
                            w[i] = rest > 0 ? left * mCounts[i] / rest : 0;
                            if (w[i] < mMin) {
                                fixed[i] = true;
                                again = true;
                            }
                        }
                    }
                    if (!again) break;
                }
            }
            float[][] out = new float[n][2];
            float x = pad;
            for (int i = 0; i < n; i++) {
                out[i][0] = x;
                out[i][1] = x + w[i];
                x += w[i] + mGap;
            }
            return out;
        }

        @Override
        protected void onDraw(@NonNull Canvas c) {
            float[][] seg = segments();
            float cy = getHeight() / 2f;
            for (int i = 0; i < seg.length; i++) {
                boolean chosen = i == mChosen;
                float h = chosen ? mBar * 2 : mBar;
                mRect.set(seg[i][0], cy - h / 2, seg[i][1], cy + h / 2);
                if (chosen && mGlowPx > 0) {
                    mGlow.setColor(ShiroikumaTheme.withAlpha(mColors[i], 200));
                    c.drawRoundRect(mRect, h / 2, h / 2, mGlow);
                }
                int alpha = mChosen < 0 || chosen ? 255 : mDimAlpha;
                mPaint.setColor(ShiroikumaTheme.withAlpha(mColors[i], Math.round(Color.alpha(mColors[i]) * alpha / 255f)));
                c.drawRoundRect(mRect, h / 2, h / 2, mPaint);
            }
        }

        private int indexAt(float x) {
            float[][] seg = segments();
            for (int i = 0; i < seg.length; i++) {
                if (x >= seg[i][0] - mGap / 2 && x <= seg[i][1] + mGap / 2) return i;
            }
            return x < seg[0][0] ? 0 : seg.length - 1;
        }

        @SuppressLint("ClickableViewAccessibility")
        @Override
        public boolean onTouchEvent(@NonNull MotionEvent e) {
            switch (e.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    mDownIndex = indexAt(e.getX());
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    postDelayed(mLongPress, ViewConfiguration.getLongPressTimeout());
                    return true;
                case MotionEvent.ACTION_MOVE:
                    if (mBubble != null) {
                        int i = indexAt(e.getX());
                        if (i != mDownIndex) {
                            mDownIndex = i;
                            showBubble(i);
                        }
                    }
                    return true;
                case MotionEvent.ACTION_UP:
                    removeCallbacks(mLongPress);
                    if (mBubble != null) {
                        hideBubble();
                    } else if (mDownIndex >= 0) {
                        performClick();
                        mListener.onChoose(mDownIndex == mChosen ? -1 : mDownIndex);
                    }
                    return true;
                case MotionEvent.ACTION_CANCEL:
                    removeCallbacks(mLongPress);
                    hideBubble();
                    return true;
                default:
                    return true;
            }
        }

        @Override
        public boolean performClick() {
            return super.performClick();
        }

        private void showBubble(int i) {
            if (i < 0 || i >= mNames.length) return;
            hideBubble();
            Context ctx = getContext();
            TextView chip = chip(ctx, mNames[i], mIcons[i], mColors[i], false, mCounts[i], false);
            LinearLayout holder = new LinearLayout(ctx);
            holder.setBackgroundColor(color(ctx, DIALOG_BG));
            holder.addView(chip);
            holder.measure(MeasureSpec.UNSPECIFIED, MeasureSpec.UNSPECIFIED);
            int w = holder.getMeasuredWidth(), h = holder.getMeasuredHeight();
            PopupWindow pw = new PopupWindow(holder, w, h, false);
            pw.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            pw.setClippingEnabled(true);
            int[] at = new int[2];
            getLocationOnScreen(at);
            float[][] seg = segments();
            int cx = at[0] + Math.round((seg[i][0] + seg[i][1]) / 2f);
            int x = Math.max(at[0], Math.min(cx - w / 2, at[0] + getWidth() - w));
            pw.showAtLocation(this, Gravity.NO_GRAVITY, x, at[1] - h - dp(ctx, 2));
            mBubble = pw;
            performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
        }

        private void hideBubble() {
            if (mBubble != null) {
                mBubble.dismiss();
                mBubble = null;
            }
        }

        @Override
        protected void onDetachedFromWindow() {
            super.onDetachedFromWindow();
            removeCallbacks(mLongPress);
            hideBubble();
        }
    }

    // ---- the fold button ------------------------------------------------------------------------

    /**
     * Round, with a chevron (down folded, up unfolded; the thick frame and the glow while
     * unfolded) and a small filled badge with the number of things that are on.
     */
    @SuppressLint("ViewConstructor")
    static final class FoldButton extends View {
        private boolean mOpen;
        private int mBadge;
        private final Paint mStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mGlow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mFill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint mText = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int mColor, mBadgeColor, mSize;
        private final float mGlowPx;

        FoldButton(@NonNull Context ctx) {
            super(ctx);
            mColor = color(ctx, FILTER_BASE);
            mBadgeColor = color(ctx, FILTER_BADGE);
            mGlowPx = glowPx(ctx);
            mSize = Math.round(dp(ctx, 40) + 2 * mGlowPx + dp(ctx, 6));
            mStroke.setStyle(Paint.Style.STROKE);
            mStroke.setColor(mColor);
            mGlow.setStyle(Paint.Style.STROKE);
            mGlow.setColor(ShiroikumaTheme.withAlpha(mColor, 190));
            if (mGlowPx > 0) mGlow.setMaskFilter(new BlurMaskFilter(mGlowPx, BlurMaskFilter.Blur.NORMAL));
            mFill.setColor(mBadgeColor);
            mText.setColor(BLACK);
            mText.setTypeface(Typeface.DEFAULT_BOLD);
            mText.setTextAlign(Paint.Align.CENTER);
            mText.setTextSize(dp(ctx, 11));
            setLayerType(LAYER_TYPE_SOFTWARE, null);
            setClickable(true);
            setLongClickable(true);
        }

        void set(boolean open, int badge) {
            mOpen = open;
            mBadge = badge;
            invalidate();
        }

        @Override
        protected void onMeasure(int widthSpec, int heightSpec) {
            setMeasuredDimension(mSize, mSize);
        }

        @Override
        protected void onDraw(@NonNull Canvas c) {
            Context ctx = getContext();
            float stroke = mOpen ? onPx(ctx) : thinPx(ctx);
            float cx = getWidth() / 2f, cy = getHeight() / 2f;
            float r = dp(ctx, 20) - stroke / 2f;
            mStroke.setStrokeWidth(stroke);
            if (mOpen && mGlowPx > 0) {
                mGlow.setStrokeWidth(stroke * 2);
                c.drawCircle(cx, cy, r, mGlow);
            }
            c.drawCircle(cx, cy, r, mStroke);
            int icon = Math.round(r * 1.2f);
            Drawable d = ShiroikumaIcons.ofPx(mOpen ? ShiroikumaIcons.ICON_CHEVRON_UP : ShiroikumaIcons.ICON_CHEVRON_DOWN, mColor, icon);
            d.setBounds(Math.round(cx - icon / 2f), Math.round(cy - icon / 2f), Math.round(cx + icon / 2f), Math.round(cy + icon / 2f));
            d.draw(c);
            if (mBadge > 0) {
                float br = dp(ctx, 8);
                float bx = cx + r * 0.75f, by = cy - r * 0.75f;
                c.drawCircle(bx, by, br, mFill);
                Paint.FontMetrics fm = mText.getFontMetrics();
                c.drawText(String.valueOf(mBadge), bx, by - (fm.ascent + fm.descent) / 2f, mText);
            }
        }
    }

    // ---- "held and let go, it says what it does" --------------------------------------------------

    /** The explanation of one control, with a pill to the 「Filters」 section of the UI page. */
    static void explain(@NonNull final Activity activity, @Nullable final AlertDialog host,
                        @NonNull CharSequence title, @NonNull CharSequence body) {
        LinearLayout box = ShiroikumaDialogs.infoBox(activity, title, body);
        final AlertDialog dialog = ShiroikumaDialogs.panel(activity, box, true);
        LinearLayout buttons = ShiroikumaDialogs.buttonRow(activity);
        ShiroikumaDialogs.addPill(buttons, ShiroikumaDialogs.pill(activity, activity.getString(R.string.shiroikuma_filter_settings), v -> {
            dialog.dismiss();
            if (host != null) host.dismiss();
            if (activity instanceof ShiroikumaUiActivity) ((ShiroikumaUiActivity) activity).reveal(SECTION_KEY);
            else ShiroikumaUiActivity.open(activity, SECTION_KEY);
        }));
        ShiroikumaDialogs.addPill(buttons, ShiroikumaDialogs.mainPill(activity, activity.getString(android.R.string.ok), v -> dialog.dismiss()));
        box.addView(buttons);
        dialog.show();
    }

    static final String SECTION_KEY = "section_filters";

    // ---- the arrangement of a screen's filters ---------------------------------------------------

    @NonNull
    private static String key(@NonNull String screen, @NonNull String what) {
        return FILTERS_PREFIX + screen + "_" + what;
    }

    /** A group's chip order; ids it does not know yet are appended in their default order. */
    @NonNull
    static List<String> order(@NonNull Context ctx, @NonNull String screen, @NonNull String group, @NonNull List<String> defaults) {
        List<String> out = new ArrayList<>();
        String stored = getString(ctx, key(screen, "order_" + group));
        if (!TextUtils.isEmpty(stored)) {
            for (String id : stored.split(",")) if (defaults.contains(id) && !out.contains(id)) out.add(id);
        }
        for (String id : defaults) if (!out.contains(id)) out.add(id);
        return out;
    }

    static void setOrder(@NonNull Context ctx, @NonNull String screen, @NonNull String group, @NonNull List<String> order) {
        setString(ctx, key(screen, "order_" + group), TextUtils.join(",", order));
    }

    /** The pinned filters in their row order; absent = the screen's default pins. */
    @NonNull
    static List<String> pins(@NonNull Context ctx, @NonNull String screen, @NonNull List<String> known, @NonNull List<String> defaults) {
        String stored = getString(ctx, key(screen, "pins"));
        if (stored == null) return new ArrayList<>(defaults);
        List<String> out = new ArrayList<>();
        for (String id : stored.split(",")) if (known.contains(id) && !out.contains(id)) out.add(id);
        return out;
    }

    static void setPins(@NonNull Context ctx, @NonNull String screen, @NonNull List<String> pins) {
        // "" (not absent) = nothing pinned
        setString(ctx, key(screen, "pins"), TextUtils.join(",", pins));
    }

    static boolean isOpen(@NonNull Context ctx, @NonNull String screen) {
        return "1".equals(getString(ctx, key(screen, "open")));
    }

    static void setOpen(@NonNull Context ctx, @NonNull String screen, boolean open) {
        setString(ctx, key(screen, "open"), open ? "1" : "0");
    }

    /** The fold-under's size: true = every chip in view (wrapping), false = one line per group. */
    static boolean isAll(@NonNull Context ctx, @NonNull String screen) {
        return "all".equals(getString(ctx, key(screen, "size")));
    }

    static void setAll(@NonNull Context ctx, @NonNull String screen, boolean all) {
        setString(ctx, key(screen, "size"), all ? "all" : "less");
    }

    /** 「Reset filter order」: every screen's chip order and pins back to the default. */
    static void resetOrder(@NonNull Context ctx) {
        android.content.SharedPreferences p = prefs(ctx);
        android.content.SharedPreferences.Editor e = p.edit();
        for (String k : p.getAll().keySet()) {
            if (k.startsWith(FILTERS_PREFIX) && (k.contains("_order_") || k.endsWith("_pins"))) e.remove(k);
        }
        e.commit();
    }
}
