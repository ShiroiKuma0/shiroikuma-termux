package com.termux.shiroikuma.ui;

import android.content.Context;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;

import com.termux.R;
import com.termux.app.TermuxActivity;
import com.termux.app.TermuxService;
import com.termux.terminal.TerminalSession;

/**
 * shiroikuma-termux: what a long press on a session in the drawer opens (白い熊, 2026-12-20).
 *
 * <p>Upstream's long press went straight to Rename, and the drawer had no way to end a session.
 * Now it opens a small menu in the house pill-menu look ({@link ShiroikumaMenus}): 「Rename」
 * (upstream's own dialog) and 「Kill session」 in the delete colour. Killing asks first, then goes
 * sends SIGKILL to the shell, waits until the emulator has seen it exit, and then goes through
 * upstream's {@code removeFinishedSession}: the session leaves the list, the neighbour becomes
 * current, and with no session left the activity closes — the same path the Enter key on a dead
 * session takes. The red ✕ of every drawer row ({@link ShiroikumaDrawer}) calls
 * {@link #confirmKill} directly.
 *
 * <p>Hooked by one line in {@code TermuxSessionsListViewController.onItemLongClick}.
 */
public final class ShiroikumaSessionMenu {

    private ShiroikumaSessionMenu() {
    }

    public static void show(@NonNull final TermuxActivity activity, @NonNull final TerminalSession session) {
        final Context ctx = activity;
        LinearLayout box = new LinearLayout(ctx);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(0, ShiroikumaDialogs.dp(ctx, 6), 0, ShiroikumaDialogs.dp(ctx, 6));
        box.setBackground(ShiroikumaDialogs.menuBackground(ctx));
        final AlertDialog dialog = ShiroikumaDialogs.panel(activity, box, true);

        View rename = row(ctx, ShiroikumaIcons.ICON_TEXT, ShiroikumaMenus.ROLE_VIEW, false,
            ctx.getString(R.string.shiroikuma_session_rename));
        rename.setOnClickListener(v -> {
            dialog.dismiss();
            activity.getTermuxTerminalSessionClient().renameSession(session);
        });
        box.addView(rename);

        View kill = row(ctx, ShiroikumaIcons.ICON_KILL, ShiroikumaMenus.ROLE_DELETE, true,
            ctx.getString(R.string.shiroikuma_session_kill));
        kill.setOnClickListener(v -> {
            dialog.dismiss();
            confirmKill(activity, session);
        });
        box.addView(kill);

        dialog.show();
    }

    public static void confirmKill(@NonNull final TermuxActivity activity, @NonNull final TerminalSession session) {
        TermuxService service = activity.getTermuxService();
        if (service == null) return;
        int index = service.getIndexOfSession(session);
        if (index < 0) return;

        String name = "[" + (index + 1) + "]";
        if (!TextUtils.isEmpty(session.mSessionName)) name += " " + session.mSessionName;
        StringBuilder body = new StringBuilder(session.isRunning()
            ? activity.getString(R.string.shiroikuma_session_kill_running, session.getPid())
            : activity.getString(R.string.shiroikuma_session_kill_dead));
        if (service.getTermuxSessionsSize() <= 1)
            body.append("\n\n").append(activity.getString(R.string.shiroikuma_session_kill_last));

        ShiroikumaDialogs.confirmDialog(activity, activity.getString(R.string.shiroikuma_session_kill_title, name),
            body, activity.getString(R.string.shiroikuma_session_kill_action), () -> {
                TermuxService s = activity.getTermuxService();
                if (s == null || s.getIndexOfSession(session) < 0) return; // already gone
                kill(activity, session);
            });
    }

    /**
     * SIGKILL to the session's shell, then — once the emulator has seen the process exit — off the
     * list. {@code removeFinishedSession} alone does nothing to a running session
     * ({@code TermuxSession.finish()} returns while the process lives); that was +002's bug. The
     * programs in the shell's foreground are hung up by the kernel when the shell dies.
     */
    private static void kill(@NonNull final TermuxActivity activity, @NonNull final TerminalSession session) {
        session.finishIfRunning();
        final android.os.Handler handler = new android.os.Handler(android.os.Looper.getMainLooper());
        final long until = android.os.SystemClock.uptimeMillis() + 5000;
        handler.post(new Runnable() {
            @Override
            public void run() {
                if (session.isRunning() && android.os.SystemClock.uptimeMillis() < until) {
                    handler.postDelayed(this, 50);
                    return;
                }
                TermuxService s = activity.getTermuxService();
                if (s == null || s.getIndexOfSession(session) < 0) return;
                activity.getTermuxTerminalSessionClient().removeFinishedSession(session);
                activity.termuxSessionListNotifyUpdated();
            }
        });
    }

    /** One action row: an outlined pill across the menu, icon inside at the left (as in the context menu). */
    @NonNull
    private static View row(@NonNull Context ctx, int iconId, int role, boolean destructive, @NonNull CharSequence text) {
        int ink = destructive ? ShiroikumaMenus.roleColor(ctx, ShiroikumaMenus.ROLE_DELETE) : ShiroikumaMenus.text(ctx);
        int iconInk = destructive ? ink : ShiroikumaMenus.roleColor(ctx, role);

        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT,
            ShiroikumaDialogs.dp(ctx, ShiroikumaMenus.ROW_HEIGHT_DP));
        int h = ShiroikumaDialogs.dp(ctx, ShiroikumaMenus.PILL_MARGIN_H_DP);
        int v = ShiroikumaDialogs.dp(ctx, ShiroikumaMenus.PILL_MARGIN_V_DP);
        lp.setMargins(h, v, h, v);
        row.setLayoutParams(lp);
        row.setBackground(ShiroikumaMenus.pill(ctx, ink));

        ImageView icon = new ImageView(ctx);
        icon.setImageDrawable(new ShiroikumaIcons(ctx, iconId, iconInk));
        LinearLayout.LayoutParams iconLp = new LinearLayout.LayoutParams(ShiroikumaDialogs.dp(ctx, 24), ShiroikumaDialogs.dp(ctx, 24));
        iconLp.setMarginStart(ShiroikumaDialogs.dp(ctx, ShiroikumaMenus.ICON_INSET_DP));
        row.addView(icon, iconLp);

        TextView label = new TextView(ctx);
        label.setText(text);
        label.setTextColor(ink);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        labelLp.setMarginStart(ShiroikumaDialogs.dp(ctx, 12));
        labelLp.setMarginEnd(ShiroikumaDialogs.dp(ctx, 8));
        row.addView(label, labelLp);
        return row;
    }
}
