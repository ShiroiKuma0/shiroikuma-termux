package com.termux.shiroikuma.ui;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.os.SystemClock;
import android.util.AttributeSet;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import static com.termux.shiroikuma.ui.ShiroikumaTheme.*;

/**
 * shiroikuma-termux: the sessions drawer ({@code @id/left_drawer}) with a splitter at its right
 * edge (白い熊, 2026-12-20, after 白い熊 GNU Jami's two-pane divider).
 *
 * <p>A 1.25 dp line runs down the right edge and a 6 × 72 dp grip sits on it, half-way down, both
 * in the splitter role. A sideways move that starts on the grip drags at once; anywhere else on
 * the edge a long press starts the drag (with the tick), so taps on the rows still go through.
 * The width follows the finger between 160 dp and the screen minus 56 dp and is remembered in
 * {@code shiroikuma_ui} → {@code drawer_width_dp}. Everything is drawn inside the drawer, so
 * with the drawer closed nothing of it is left on the screen.
 */
public class ShiroikumaDrawerView extends LinearLayout {

    public static final int DEFAULT_WIDTH_DP = 240;
    private static final int MIN_WIDTH_DP = 160;
    private static final int KEEP_FREE_DP = 56;

    private final float mDensity;
    private final int mTouchSlop;
    private final float mLineWidth;
    private final float mGripWidth;
    private final float mGripHeight;
    private final int mEdgeGrab;
    private final Paint mPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF mGrip = new RectF();

    private boolean mPending;
    private boolean mPendingOnGrip;
    private boolean mDragging;
    private float mDownRawX;
    private float mDownX;
    private float mDownY;
    private int mStartWidth;

    private final Runnable mLongPress = this::startDrag;

    public ShiroikumaDrawerView(Context context) {
        this(context, null);
    }

    public ShiroikumaDrawerView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mDensity = getResources().getDisplayMetrics().density;
        mTouchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        mLineWidth = 1.25f * mDensity;
        mGripWidth = 6 * mDensity;
        mGripHeight = 72 * mDensity;
        mEdgeGrab = Math.round(14 * mDensity);
        setWillNotDraw(false);
    }

    /** Width in px for the stored dp, kept inside the screen. */
    public int storedWidthPx() {
        int dp = prefs(getContext()).getInt(DRAWER_WIDTH_DP, DEFAULT_WIDTH_DP);
        return clampWidth(Math.round(dp * mDensity));
    }

    /** Applies the stored width (called by ShiroikumaChrome on every styling pass). */
    public void applyStoredWidth() {
        if (mDragging) return;
        setWidthPx(storedWidthPx());
    }

    private int clampWidth(int px) {
        int screen = getResources().getDisplayMetrics().widthPixels;
        View parent = (View) getParent();
        if (parent != null && parent.getWidth() > 0) screen = parent.getWidth();
        int min = Math.round(MIN_WIDTH_DP * mDensity);
        int max = Math.max(min, screen - Math.round(KEEP_FREE_DP * mDensity));
        return Math.max(min, Math.min(max, px));
    }

    private void setWidthPx(int px) {
        ViewGroup.LayoutParams lp = getLayoutParams();
        if (lp == null || lp.width == px) return;
        lp.width = px;
        setLayoutParams(lp);
    }

    private boolean onEdge(float x) {
        return x >= getWidth() - mEdgeGrab;
    }

    private boolean onGrip(float x, float y) {
        return onEdge(x) && Math.abs(y - getHeight() / 2f) <= mGripHeight / 2 + 20 * mDensity;
    }

    private void startDrag() {
        if (!mPending) return;
        removeCallbacks(mLongPress);
        mPending = false;
        mDragging = true;
        mStartWidth = getWidth();
        performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
        if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
        // The rows under the finger lose the gesture, their own long press included.
        long now = SystemClock.uptimeMillis();
        MotionEvent cancel = MotionEvent.obtain(now, now, MotionEvent.ACTION_CANCEL, mDownX, mDownY, 0);
        super.dispatchTouchEvent(cancel);
        cancel.recycle();
        invalidate();
    }

    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                removeCallbacks(mLongPress);
                mDragging = false;
                mPending = onEdge(ev.getX());
                mPendingOnGrip = onGrip(ev.getX(), ev.getY());
                if (mPending) {
                    mDownRawX = ev.getRawX();
                    mDownX = ev.getX();
                    mDownY = ev.getY();
                    // Keep DrawerLayout from taking a sideways move as "close the drawer".
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(true);
                    postDelayed(mLongPress, ViewConfiguration.getLongPressTimeout());
                    super.dispatchTouchEvent(ev);
                    return true;
                }
                break;
            case MotionEvent.ACTION_MOVE:
                if (mDragging) {
                    setWidthPx(clampWidth(Math.round(mStartWidth + ev.getRawX() - mDownRawX)));
                    invalidate();
                    return true;
                }
                if (mPending && mPendingOnGrip && Math.abs(ev.getX() - mDownX) > mTouchSlop
                    && Math.abs(ev.getX() - mDownX) > Math.abs(ev.getY() - mDownY)) {
                    startDrag();
                    setWidthPx(clampWidth(Math.round(mStartWidth + ev.getRawX() - mDownRawX)));
                    return true;
                }
                if (mPending && (Math.abs(ev.getX() - mDownX) > mTouchSlop || Math.abs(ev.getY() - mDownY) > mTouchSlop)) {
                    mPending = false;
                    removeCallbacks(mLongPress);
                    if (getParent() != null) getParent().requestDisallowInterceptTouchEvent(false);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mPending = false;
                removeCallbacks(mLongPress);
                if (mDragging) {
                    mDragging = false;
                    int dp = Math.round(getWidth() / mDensity);
                    prefs(getContext()).edit().putInt(DRAWER_WIDTH_DP, dp).apply();
                    invalidate();
                    return true;
                }
                break;
            default:
                if (mDragging) return true;
        }
        return super.dispatchTouchEvent(ev);
    }

    @Override
    protected void dispatchDraw(@NonNull Canvas canvas) {
        super.dispatchDraw(canvas);
        mPaint.setColor(color(getContext(), DRAWER_SPLITTER));
        float w = getWidth();
        canvas.drawRect(w - mLineWidth, 0, w, getHeight(), mPaint);
        float cy = getHeight() / 2f;
        float grow = mDragging ? 1.5f : 1f; // the grip thickens while it is held
        mGrip.set(w - mGripWidth * grow, cy - mGripHeight / 2, w, cy + mGripHeight / 2);
        canvas.drawRoundRect(mGrip, mGripWidth / 2, mGripWidth / 2, mPaint);
    }
}
