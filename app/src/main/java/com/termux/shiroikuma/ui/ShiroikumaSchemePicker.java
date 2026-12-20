package com.termux.shiroikuma.ui;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;

import com.termux.R;
import com.termux.shiroikuma.ui.TerminalStyleFiles.Scheme;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.termux.shiroikuma.ui.ShiroikumaIcons.*;
import static com.termux.shiroikuma.ui.ShiroikumaTheme.*;

/**
 * shiroikuma-termux (Phase 4): the colour-scheme picker — the termux-styling schemes plus the
 * house one, each row drawn in that scheme's own foreground on its own background (with a cursor
 * block in its cursor colour), a ✓ on the current one. Picking writes every key of the scheme to
 * ~/.termux/colors.properties.
 *
 * <p>Over the list stands the black-yellow filter head ({@link ShiroikumaFilters}; settled
 * 2026-12-15, applied 2026-12-19): the search field with the count, the share bar of the two
 * exclusive states Dark / Light (by the brightness of the scheme's background), the filter row
 * (the chosen state and a sort that is not the default as tokens; else the pinned chips) with the
 * fold button, and the fold-under — the groups 「State」 and 「Sort by」 — as the list's header, so
 * that it scrolls away with the list. No 族 (the list is not of apps) and no ⋮ (the picker has no
 * other actions). The chosen filters last for the process; the fold state, its size, the chip
 * order and the pins are stored ({@link ShiroikumaFilters}).
 */
public final class ShiroikumaSchemePicker {

    public interface Callback {
        void onPick(@NonNull Scheme scheme);
    }

    private static final String SCREEN = "scheme";
    private static final String GROUP_STATE = "state", GROUP_SORT = "sort";
    private static final String ALL = "all", DARK = "dark", LIGHT = "light";
    private static final String NAME = "name", BRIGHTNESS = "brightness";
    private static final List<String> STATES = Arrays.asList(DARK, LIGHT);
    private static final List<String> SORTS = Arrays.asList(NAME, BRIGHTNESS);
    private static final List<String> DEFAULT_PINS = Arrays.asList(DARK, LIGHT);

    // the chosen filters, kept while the process lives
    private static String sState = ALL;
    private static String sSort = NAME;
    private static boolean sAsc = true;
    private static String sQuery = "";

    private ShiroikumaSchemePicker() {
    }

    public static void show(@NonNull Activity activity, @NonNull Callback callback) {
        new Picker(activity, callback).show();
    }

    private static final class Picker {
        private final Activity mActivity;
        private final Context mCtx;
        private final Callback mCallback;
        private final float mDensity;
        private final List<Scheme> mAll;
        private final Map<String, Boolean> mDark = new HashMap<>();
        private final Map<String, Double> mLuma = new HashMap<>();
        private final List<Scheme> mShown = new ArrayList<>();
        private final String mCurrent;
        private final String mHouseLabel;
        private final int mBase, mColorDark, mColorLight;
        private int mCountDark, mCountLight;

        private AlertDialog mDialog;
        private BaseAdapter mAdapter;
        private ListView mList;
        private EditText mField;
        private ImageView mFieldClear, mClearAll;
        private TextView mCount;
        private ShiroikumaFilters.ShareBar mBar;
        private LinearLayout mRowMiddle;
        private ShiroikumaFilters.FoldButton mFold;
        private LinearLayout mFoldUnder;
        private final Map<String, HorizontalScrollView> mLines = new HashMap<>();

        // dragging: where the hold began, whether the finger moved, what is carried
        private float mDownX, mDownY;
        private boolean mDragActive, mMoved;
        @Nullable private String mDragId;
        @Nullable private String mDragGroup;
        private boolean mDragFromRow;

        Picker(@NonNull Activity activity, @NonNull Callback callback) {
            mActivity = activity;
            mCtx = activity;
            mCallback = callback;
            mDensity = mCtx.getResources().getDisplayMetrics().density;
            mAll = TerminalStyleFiles.bundledSchemes(mCtx);
            mCurrent = ShiroikumaTheme.getString(mCtx, TERMINAL_SCHEME);
            mHouseLabel = mCtx.getString(R.string.shiroikuma_ui_terminal_scheme_house);
            mBase = color(mCtx, FILTER_BASE);
            mColorDark = color(mCtx, FILTER_STATE_DARK);
            mColorLight = color(mCtx, FILTER_STATE_LIGHT);
            for (Scheme s : mAll) {
                double y = 0.299 * Color.red(s.background) + 0.587 * Color.green(s.background) + 0.114 * Color.blue(s.background);
                mLuma.put(s.name, y);
                boolean dark = y < 128;
                mDark.put(s.name, dark);
                if (dark) mCountDark++; else mCountLight++;
            }
        }

        private int dp(float v) {
            return Math.round(v * mDensity);
        }

        @NonNull
        private String label(@NonNull Scheme s) {
            return TerminalStyleFiles.HOUSE_SCHEME.equals(s.name) ? mHouseLabel : s.name;
        }

        // ---- the model ------------------------------------------------------------------------

        @NonNull
        private String optLabel(@NonNull String id) {
            switch (id) {
                case ALL:
                    return mCtx.getString(R.string.shiroikuma_filter_all);
                case DARK:
                    return mCtx.getString(R.string.shiroikuma_scheme_dark);
                case LIGHT:
                    return mCtx.getString(R.string.shiroikuma_scheme_light);
                case NAME:
                    return mCtx.getString(R.string.shiroikuma_scheme_sort_name);
                default:
                    return mCtx.getString(R.string.shiroikuma_scheme_sort_brightness);
            }
        }

        /** The label a chip shows: a chosen sort carries its direction. */
        @NonNull
        private String chipLabel(@NonNull String id) {
            String l = optLabel(id);
            return id.equals(sSort) ? l + (sAsc ? " ↑" : " ↓") : l;
        }

        private int optIcon(@NonNull String id) {
            switch (id) {
                case ALL:
                    return ICON_GRID;
                case DARK:
                    return ICON_MOON;
                case LIGHT:
                    return ICON_SUN;
                case NAME:
                    return ICON_TEXT;
                default:
                    return ICON_SLIDERS;
            }
        }

        private int optColor(@NonNull String id) {
            if (DARK.equals(id)) return mColorDark;
            if (LIGHT.equals(id)) return mColorLight;
            return mBase;
        }

        private int optCount(@NonNull String id) {
            if (ALL.equals(id)) return mAll.size();
            if (DARK.equals(id)) return mCountDark;
            if (LIGHT.equals(id)) return mCountLight;
            return -1;
        }

        @NonNull
        private String groupOf(@NonNull String id) {
            return SORTS.contains(id) ? GROUP_SORT : GROUP_STATE;
        }

        private boolean isOn(@NonNull String id) {
            return GROUP_SORT.equals(groupOf(id)) ? id.equals(sSort) : id.equals(sState);
        }

        private boolean sortIsDefault() {
            return NAME.equals(sSort) && sAsc;
        }

        /** What the badge counts: the chosen state and a sort that is not the default. */
        private int thingsOn() {
            return (ALL.equals(sState) ? 0 : 1) + (sortIsDefault() ? 0 : 1);
        }

        private void tap(@NonNull String id) {
            if (GROUP_SORT.equals(groupOf(id))) {
                if (id.equals(sSort)) sAsc = !sAsc;
                else {
                    sSort = id;
                    sAsc = true;
                }
            } else {
                sState = id.equals(sState) ? ALL : id;
            }
            refresh();
        }

        private void off(@NonNull String id) {
            if (GROUP_SORT.equals(groupOf(id))) {
                sSort = NAME;
                sAsc = true;
            } else {
                sState = ALL;
            }
            refresh();
        }

        private void clearAll() {
            sState = ALL;
            sSort = NAME;
            sAsc = true;
            refresh();
        }

        @NonNull
        private List<String> stateOrder() {
            return ShiroikumaFilters.order(mCtx, SCREEN, GROUP_STATE, STATES);
        }

        @NonNull
        private List<String> sortOrder() {
            return ShiroikumaFilters.order(mCtx, SCREEN, GROUP_SORT, SORTS);
        }

        @NonNull
        private List<String> pins() {
            List<String> known = new ArrayList<>(STATES);
            known.addAll(SORTS);
            return ShiroikumaFilters.pins(mCtx, SCREEN, known, DEFAULT_PINS);
        }

        // ---- building the dialog ----------------------------------------------------------------

        void show() {
            LinearLayout box = ShiroikumaDialogs.box(mCtx);
            box.setPadding(dp(12), dp(12), dp(12), dp(8));
            TextView title = ShiroikumaDialogs.text(mCtx, mCtx.getString(R.string.shiroikuma_ui_scheme_title), 19, color(mCtx, DIALOG_TITLE), true);
            title.setPadding(dp(8), 0, dp(8), dp(8));
            box.addView(title);

            box.addView(buildField());
            mBar = new ShiroikumaFilters.ShareBar(mCtx,
                new String[]{optLabel(DARK), optLabel(LIGHT)},
                new int[]{ICON_MOON, ICON_SUN},
                new int[]{mColorDark, mColorLight},
                new int[]{mCountDark, mCountLight},
                index -> {
                    sState = index < 0 ? ALL : (index == 0 ? DARK : LIGHT);
                    refresh();
                });
            box.addView(mBar, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            box.addView(buildRow());

            // The panel's ScrollView cannot host a ListView; the dialog gets the list directly and
            // the box a fixed, screen-relative height instead (less the head above it).
            mList = new ListView(mCtx);
            mList.setDivider(null);
            mList.setDividerHeight(dp(4));
            mList.setSelector(android.R.color.transparent);
            mFoldUnder = new LinearLayout(mCtx);
            mFoldUnder.setOrientation(LinearLayout.VERTICAL);
            FrameLayout header = new FrameLayout(mCtx);
            header.addView(mFoldUnder, new FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            mList.addHeaderView(header, null, false);
            mList.setOnDragListener(dragTo(null));
            int screenH = mCtx.getResources().getDisplayMetrics().heightPixels;
            int listH = Math.max(dp(180), Math.round(screenH * 0.6f) - dp(112));
            box.addView(mList, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, listH));

            mDialog = new AlertDialog.Builder(mActivity).setView(wrap(mCtx, box)).create();
            ShiroikumaDialogs.transparentWindow(mDialog);

            mAdapter = new BaseAdapter() {
                @Override
                public int getCount() {
                    return mShown.size();
                }

                @Override
                public Object getItem(int position) {
                    return mShown.get(position);
                }

                @Override
                public long getItemId(int position) {
                    return position;
                }

                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    return schemeRow(mShown.get(position), convertView);
                }
            };
            mList.setAdapter(mAdapter);
            mList.setOnItemClickListener((parent, view, position, id) -> {
                Object item = parent.getItemAtPosition(position);
                if (!(item instanceof Scheme)) return;
                mDialog.dismiss();
                mCallback.onPick((Scheme) item);
            });

            LinearLayout buttons = ShiroikumaDialogs.buttonRow(mCtx);
            buttons.setPadding(0, dp(10), dp(8), 0);
            ShiroikumaDialogs.addPill(buttons, ShiroikumaDialogs.pill(mCtx, mCtx.getString(android.R.string.cancel), v -> mDialog.dismiss()));
            box.addView(buttons);

            refresh();
            buildFoldUnder(true);
            int sel = -1;
            for (int i = 0; i < mShown.size(); i++) {
                if (mShown.get(i).name.equals(mCurrent)) {
                    sel = i;
                    break;
                }
            }
            if (sel > 0) mList.setSelection(mList.getHeaderViewsCount() + Math.max(0, sel - 2));

            mDialog.show();
            if (mDialog.getWindow() != null) {
                mDialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_ALT_FOCUSABLE_IM);
                mDialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                    | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            }
        }

        @NonNull
        private ImageView iconView(int icon, int color, int sizeDp) {
            ImageView iv = new ImageView(mCtx);
            iv.setImageDrawable(new ShiroikumaIcons(mCtx, icon, color, sizeDp));
            iv.setScaleType(ImageView.ScaleType.CENTER);
            return iv;
        }

        /** The search field: always visible; inside it the count, the clear-all ✕ and its own ✕. */
        @NonNull
        private View buildField() {
            LinearLayout field = new LinearLayout(mCtx);
            field.setOrientation(LinearLayout.HORIZONTAL);
            field.setGravity(Gravity.CENTER_VERTICAL);
            field.setBackground(new ShiroikumaFilters.Frame(mBase, ShiroikumaFilters.thinPx(mCtx), 0, 0, -1));
            field.setPadding(dp(12), 0, dp(10), 0);
            field.addView(iconView(ICON_SEARCH, mBase, 20), new LinearLayout.LayoutParams(dp(26), dp(44)));

            mField = new EditText(mCtx);
            mField.setBackground(null);
            mField.setSingleLine(true);
            mField.setTextColor(mBase);
            mField.setHintTextColor(ShiroikumaTheme.withAlpha(mBase, 140));
            mField.setHint(R.string.shiroikuma_filter_search_schemes);
            mField.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            mField.setPadding(dp(8), 0, dp(4), 0);
            mField.setText(sQuery);
            mField.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    sQuery = s.toString();
                    refresh();
                }
            });
            field.addView(mField, new LinearLayout.LayoutParams(0, dp(44), 1));

            mFieldClear = iconView(ICON_CANCEL, mBase, 18);
            mFieldClear.setContentDescription(mCtx.getString(R.string.shiroikuma_filter_clear_text));
            mFieldClear.setOnClickListener(v -> mField.setText(""));
            field.addView(mFieldClear, new LinearLayout.LayoutParams(dp(32), dp(44)));

            mCount = new TextView(mCtx);
            mCount.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
            mCount.setPadding(dp(4), 0, dp(4), 0);
            field.addView(mCount, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

            mClearAll = iconView(ICON_CANCEL, mBase, 13);
            mClearAll.setContentDescription(mCtx.getString(R.string.shiroikuma_filter_clear_all));
            mClearAll.setOnClickListener(v -> clearAll());
            field.addView(mClearAll, new LinearLayout.LayoutParams(dp(24), dp(44)));

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(2), 0, dp(2), 0);
            field.setLayoutParams(lp);
            return field;
        }

        /** The filter row: the tokens or the pinned chips, scrolling sideways; the fold button. */
        @NonNull
        private View buildRow() {
            LinearLayout row = new LinearLayout(mCtx);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            HorizontalScrollView scroll = new HorizontalScrollView(mCtx);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setFillViewport(true);
            mRowMiddle = new LinearLayout(mCtx);
            mRowMiddle.setOrientation(LinearLayout.HORIZONTAL);
            mRowMiddle.setGravity(Gravity.CENTER_VERTICAL);
            mRowMiddle.setOnDragListener(dragTo("row"));
            scroll.addView(mRowMiddle, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT));
            row.addView(scroll, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            mFold = new ShiroikumaFilters.FoldButton(mCtx);
            mFold.setContentDescription(mCtx.getString(R.string.shiroikuma_filter_fold));
            mFold.setOnClickListener(v -> {
                boolean open = !ShiroikumaFilters.isOpen(mCtx, SCREEN);
                ShiroikumaFilters.setOpen(mCtx, SCREEN, open);
                refresh();
                buildFoldUnder(true);
                if (open) mList.setSelection(0);
            });
            mFold.setOnLongClickListener(v -> {
                ShiroikumaFilters.explain(mActivity, mDialog, mCtx.getString(R.string.shiroikuma_filter_fold),
                    mCtx.getString(R.string.shiroikuma_filter_fold_explain));
                return true;
            });
            row.addView(mFold);
            row.setMinimumHeight(dp(44));
            return row;
        }

        /** A chip that a tap switches and a hold explains or carries. */
        @NonNull
        private TextView filterChip(@NonNull final String id, boolean on, int count, boolean fromRow) {
            TextView chip = ShiroikumaFilters.chip(mCtx, chipLabel(id), optIcon(id), optColor(id), on, count, false);
            chip.setTag(id);
            chip.setOnClickListener(v -> tap(id));
            chip.setOnTouchListener((v, e) -> {
                if (e.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    mDownX = e.getRawX();
                    mDownY = e.getRawY();
                }
                return false;
            });
            chip.setOnLongClickListener(v -> {
                if (ALL.equals(id)) {
                    explainChip(id);
                    return true;
                }
                startDrag(v, id, fromRow);
                return true;
            });
            return chip;
        }

        private void explainChip(@NonNull String id) {
            int body;
            switch (id) {
                case ALL:
                    body = R.string.shiroikuma_filter_all_explain;
                    break;
                case DARK:
                    body = R.string.shiroikuma_scheme_dark_explain;
                    break;
                case LIGHT:
                    body = R.string.shiroikuma_scheme_light_explain;
                    break;
                case NAME:
                    body = R.string.shiroikuma_scheme_sort_name_explain;
                    break;
                default:
                    body = R.string.shiroikuma_scheme_sort_brightness_explain;
                    break;
            }
            String text = mCtx.getString(body);
            if (!ALL.equals(id)) text += "\n\n" + mCtx.getString(R.string.shiroikuma_filter_drag_hint);
            ShiroikumaFilters.explain(mActivity, mDialog, optLabel(id), text);
        }

        @NonNull
        private LinearLayout.LayoutParams chipLp() {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(0, 0, dp(2), 0);
            return lp;
        }

        /** Only what is on, as tokens; when nothing is on, the pinned filters as thin chips. */
        private void buildRowMiddle() {
            mRowMiddle.removeAllViews();
            List<String> tokens = new ArrayList<>();
            if (!ALL.equals(sState)) tokens.add(sState);
            if (!sortIsDefault()) tokens.add(sSort);
            if (!tokens.isEmpty()) {
                for (final String id : tokens) {
                    TextView token = ShiroikumaFilters.chip(mCtx, chipLabel(id), optIcon(id), optColor(id), true, -1, true);
                    token.setOnClickListener(v -> off(id));
                    mRowMiddle.addView(token, chipLp());
                }
                return;
            }
            List<String> pins = pins();
            if (pins.isEmpty()) {
                TextView none = ShiroikumaDialogs.text(mCtx, mCtx.getString(R.string.shiroikuma_filter_none_on), 13,
                    ShiroikumaTheme.withAlpha(mBase, 140), false);
                none.setPadding(dp(8), dp(10), dp(8), dp(10));
                mRowMiddle.addView(none);
                return;
            }
            for (String id : pins) mRowMiddle.addView(filterChip(id, false, -1, true), chipLp());
        }

        /** The fold-under: one line per group, then the foot. {@code opening} scrolls to the chosen chips. */
        private void buildFoldUnder(boolean opening) {
            Map<String, Integer> scrolls = new HashMap<>();
            for (Map.Entry<String, HorizontalScrollView> e : mLines.entrySet()) scrolls.put(e.getKey(), e.getValue().getScrollX());
            mLines.clear();
            mFoldUnder.removeAllViews();
            if (!ShiroikumaFilters.isOpen(mCtx, SCREEN)) {
                mFoldUnder.setVisibility(View.GONE);
                return;
            }
            mFoldUnder.setVisibility(View.VISIBLE);
            LinearLayout panel = new LinearLayout(mCtx);
            panel.setOrientation(LinearLayout.VERTICAL);
            panel.setBackground(new ShiroikumaFilters.Frame(mBase, ShiroikumaFilters.thinPx(mCtx), 0, 0, dp(14)));
            panel.setPadding(dp(10), dp(6), dp(8), dp(6));
            boolean all = ShiroikumaFilters.isAll(mCtx, SCREEN);

            List<String> state = new ArrayList<>();
            state.add(ALL);
            state.addAll(stateOrder());
            panel.addView(groupLine(GROUP_STATE, R.string.shiroikuma_filter_group_state, ICON_GRID, state, all));
            panel.addView(groupLine(GROUP_SORT, R.string.shiroikuma_filter_group_sort, ICON_SORT, sortOrder(), all));

            LinearLayout foot = new LinearLayout(mCtx);
            foot.setOrientation(LinearLayout.HORIZONTAL);
            foot.setGravity(Gravity.CENTER_VERTICAL);
            TextView size = ShiroikumaFilters.chip(mCtx, mCtx.getString(all ? R.string.shiroikuma_filter_size_less : R.string.shiroikuma_filter_size_all),
                all ? ICON_CHEVRON_UP : ICON_CHEVRON_DOWN, mBase, false, -1, false);
            size.setOnClickListener(v -> {
                ShiroikumaFilters.setAll(mCtx, SCREEN, !ShiroikumaFilters.isAll(mCtx, SCREEN));
                buildFoldUnder(true);
            });
            foot.addView(size);
            TextView help = ShiroikumaDialogs.text(mCtx, mCtx.getString(R.string.shiroikuma_filter_help), 11, color(mCtx, PAGE_NOTE), false);
            help.setPadding(dp(6), 0, dp(6), 0);
            foot.addView(help, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            TextView clear = ShiroikumaFilters.chip(mCtx, mCtx.getString(R.string.shiroikuma_filter_clear), ICON_CANCEL, mBase, false, -1, false);
            clear.setOnClickListener(v -> clearAll());
            foot.addView(clear);
            panel.addView(foot);

            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMargins(dp(2), dp(2), dp(2), dp(4));
            mFoldUnder.addView(panel, lp);

            for (final Map.Entry<String, HorizontalScrollView> e : mLines.entrySet()) {
                final HorizontalScrollView hsv = e.getValue();
                final Integer old = scrolls.get(e.getKey());
                hsv.post(() -> {
                    if (opening) {
                        View chosen = hsv.findViewWithTag(GROUP_SORT.equals(e.getKey()) ? sSort : sState);
                        if (chosen != null) hsv.scrollTo(Math.max(0, chosen.getLeft() - dp(8)), 0);
                    } else if (old != null) {
                        hsv.scrollTo(old, 0);
                    }
                });
            }
        }

        @NonNull
        private View groupLine(@NonNull String group, int titleRes, int icon, @NonNull List<String> ids, boolean all) {
            LinearLayout line = new LinearLayout(mCtx);
            line.setOrientation(LinearLayout.HORIZONTAL);
            line.setGravity(all ? Gravity.TOP : Gravity.CENTER_VERTICAL);
            line.setPadding(0, dp(2), 0, dp(2));
            TextView heading = ShiroikumaDialogs.text(mCtx, mCtx.getString(titleRes), 14, mBase, true);
            int iconPx = Math.round(heading.getTextSize() * 1.2f);
            android.graphics.drawable.Drawable d = ShiroikumaIcons.ofPx(icon, mBase, iconPx);
            d.setBounds(0, 0, iconPx, iconPx);
            heading.setCompoundDrawables(d, null, null, null);
            heading.setCompoundDrawablePadding(dp(6));
            heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.setMinHeight(dp(40));
            line.addView(heading, new LinearLayout.LayoutParams(dp(104), ViewGroup.LayoutParams.WRAP_CONTENT));

            ViewGroup chips;
            if (all) {
                chips = new ShiroikumaFlowLayout(mCtx, dp(2));
                line.addView(chips, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            } else {
                HorizontalScrollView hsv = new HorizontalScrollView(mCtx);
                hsv.setHorizontalScrollBarEnabled(false);
                LinearLayout ll = new LinearLayout(mCtx);
                ll.setOrientation(LinearLayout.HORIZONTAL);
                ll.setGravity(Gravity.CENTER_VERTICAL);
                hsv.addView(ll);
                chips = ll;
                mLines.put(group, hsv);
                line.addView(hsv, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));
            }
            chips.setOnDragListener(dragTo(group));
            for (String id : ids) {
                TextView chip = filterChip(id, isOn(id), optCount(id), false);
                if (chips instanceof LinearLayout) chips.addView(chip, chipLp());
                else chips.addView(chip);
            }
            return line;
        }

        @NonNull
        private View schemeRow(@NonNull Scheme s, @Nullable View convertView) {
            TextView tv = convertView instanceof TextView ? (TextView) convertView : new TextView(mCtx);
            boolean selected = s.name.equals(mCurrent);
            CharSequence text = (selected ? "✓  " : "") + label(s) + "  ";
            android.text.SpannableStringBuilder sb = new android.text.SpannableStringBuilder(text);
            int start = sb.length();
            sb.append("▮");
            sb.setSpan(new android.text.style.ForegroundColorSpan(s.cursor), start, sb.length(),
                android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            tv.setText(sb);
            tv.setTextColor(s.foreground);
            tv.setTypeface(Typeface.MONOSPACE);
            tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            int p = dp(10);
            tv.setPadding(p + p / 2, p, p + p / 2, p);
            GradientDrawable bg = new GradientDrawable();
            bg.setColor(s.background);
            bg.setStroke(Math.max(1, Math.round(mDensity)), s.foreground);
            bg.setCornerRadius(4 * mDensity);
            tv.setBackground(bg);
            return tv;
        }

        // ---- filtering: live, no "Apply" ----------------------------------------------------------

        private void refresh() {
            String q = sQuery.trim().toLowerCase(Locale.ROOT);
            mShown.clear();
            for (Scheme s : mAll) {
                if (DARK.equals(sState) && !Boolean.TRUE.equals(mDark.get(s.name))) continue;
                if (LIGHT.equals(sState) && Boolean.TRUE.equals(mDark.get(s.name))) continue;
                if (!q.isEmpty() && !s.name.toLowerCase(Locale.ROOT).contains(q) && !label(s).toLowerCase(Locale.ROOT).contains(q)) continue;
                mShown.add(s);
            }
            if (BRIGHTNESS.equals(sSort)) {
                Collections.sort(mShown, new Comparator<Scheme>() {
                    @Override
                    public int compare(Scheme a, Scheme b) {
                        Double ya = mLuma.get(a.name), yb = mLuma.get(b.name);
                        return Double.compare(ya != null ? ya : 0, yb != null ? yb : 0);
                    }
                });
            } // NAME: bundledSchemes is already the house one, then by name
            if (!sAsc) Collections.reverse(mShown);
            if (mAdapter != null) mAdapter.notifyDataSetChanged();

            android.text.SpannableStringBuilder count = new android.text.SpannableStringBuilder();
            count.append(String.valueOf(mShown.size()));
            count.setSpan(new android.text.style.StyleSpan(Typeface.BOLD), 0, count.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            count.setSpan(new android.text.style.ForegroundColorSpan(mBase), 0, count.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            int s0 = count.length();
            count.append(" / ").append(String.valueOf(mAll.size()));
            count.setSpan(new android.text.style.ForegroundColorSpan(ShiroikumaTheme.withAlpha(mBase, 140)), s0, count.length(), android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
            mCount.setText(count);
            mFieldClear.setVisibility(sQuery.isEmpty() ? View.GONE : View.VISIBLE);
            mClearAll.setVisibility(thingsOn() > 0 ? View.VISIBLE : View.GONE);
            mBar.setChosen(DARK.equals(sState) ? 0 : LIGHT.equals(sState) ? 1 : -1);
            mFold.set(ShiroikumaFilters.isOpen(mCtx, SCREEN), thingsOn());
            buildRowMiddle();
            if (mFoldUnder != null && ShiroikumaFilters.isOpen(mCtx, SCREEN) && mFoldUnder.getChildCount() > 0) buildFoldUnder(false);
        }

        // ---- dragging: within a group, up into the row (pin), back down (unpin) -----------------

        private void startDrag(@NonNull View v, @NonNull String id, boolean fromRow) {
            mDragId = id;
            mDragGroup = groupOf(id);
            mDragFromRow = fromRow;
            mDragActive = true;
            mMoved = false;
            v.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS);
            ClipData data = ClipData.newPlainText("filter", id);
            View.DragShadowBuilder shadow = new View.DragShadowBuilder(v);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) v.startDragAndDrop(data, shadow, null, 0);
            else //noinspection deprecation
                v.startDrag(data, shadow, null, 0);
        }

        private void track(@NonNull View v, float x, float y) {
            if (mMoved) return;
            int[] at = new int[2];
            v.getLocationOnScreen(at);
            float dx = at[0] + x - mDownX, dy = at[1] + y - mDownY;
            if (Math.hypot(dx, dy) > dp(12)) mMoved = true;
        }

        /**
         * {@code target}: "row" = the filter row (pins), a group id = that line of the fold-under
         * (order within the group), null = the list below (unpins what came from the row).
         */
        @NonNull
        private View.OnDragListener dragTo(@Nullable final String target) {
            return (v, e) -> {
                switch (e.getAction()) {
                    case DragEvent.ACTION_DRAG_STARTED:
                        return mDragActive;
                    case DragEvent.ACTION_DRAG_LOCATION:
                        track(v, e.getX(), e.getY());
                        return true;
                    case DragEvent.ACTION_DROP:
                        track(v, e.getX(), e.getY());
                        if (!mMoved || mDragId == null) return true;
                        drop(target, (ViewGroup) v, e.getX(), e.getY());
                        return true;
                    case DragEvent.ACTION_DRAG_ENDED:
                        if (mDragActive) {
                            mDragActive = false;
                            String id = mDragId;
                            mDragId = null;
                            if (!mMoved && id != null) explainChip(id);
                        }
                        return true;
                    default:
                        return true;
                }
            };
        }

        private void drop(@Nullable String target, @NonNull ViewGroup over, float x, float y) {
            String id = mDragId;
            if (id == null) return;
            if ("row".equals(target)) {
                List<String> pins = pins();
                pins.remove(id);
                pins.add(Math.min(pins.size(), insertIndex(over, x, y, id)), id);
                ShiroikumaFilters.setPins(mCtx, SCREEN, pins);
            } else if (mDragFromRow) {
                List<String> pins = pins();
                pins.remove(id);
                ShiroikumaFilters.setPins(mCtx, SCREEN, pins);
            } else if (target != null && target.equals(mDragGroup)) {
                List<String> order = GROUP_SORT.equals(target) ? sortOrder() : stateOrder();
                order.remove(id);
                order.add(Math.min(order.size(), insertIndex(over, x, y, id)), id);
                ShiroikumaFilters.setOrder(mCtx, SCREEN, target, order);
            } else {
                return; // another group's line, or the list: a chip moves only within its own group
            }
            mDragId = null;
            refresh();
            buildFoldUnder(false);
        }

        /** Where among the movable chips of {@code group} (not "All", not the carried one) the point falls. */
        private int insertIndex(@NonNull ViewGroup group, float x, float y, @NonNull String carried) {
            int idx = 0;
            for (int i = 0; i < group.getChildCount(); i++) {
                View c = group.getChildAt(i);
                Object tag = c.getTag();
                if (!(tag instanceof String) || ALL.equals(tag) || carried.equals(tag)) continue;
                boolean after = y > c.getBottom() || (y >= c.getTop() && x > (c.getLeft() + c.getRight()) / 2f);
                if (after) idx++;
            }
            return idx;
        }
    }

    /** 10 dp around the box, like ShiroikumaDialogs.panel, but without the ScrollView. */
    private static View wrap(@NonNull Context ctx, @NonNull View box) {
        FrameLayout frame = new FrameLayout(ctx);
        int m = ShiroikumaDialogs.dp(ctx, 10);
        frame.setPadding(m, m, m, m);
        frame.addView(box, new ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return frame;
    }
}
