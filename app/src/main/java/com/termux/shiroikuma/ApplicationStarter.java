package com.termux.shiroikuma;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.Binder;
import android.os.Looper;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * shiroikuma-termux: makes sure that Termux's own {@code Application} exists in this process
 * before a content provider of ours does any work.
 *
 * <h3>Why</h3>
 *
 * The shared-UID build of 白い熊 Termux:X11 runs every component in the process named
 * {@code com.termux}. Its accessibility service (KeyInterceptor) is bound by the system the moment
 * the UID's processes die — after an update of any app of the family, after a crash, at boot. The
 * process is then born for {@code com.termux.x11}: its Application is {@code LorieApp}, and
 * {@code TermuxApplication.onCreate()} has NOT run — no {@code TermuxAppSharedProperties}, no shell
 * manager.
 *
 * <p>The framework creates a second package's Application lazily, on that package's first
 * activity, service or receiver — but NOT for a provider: a provider is installed with a bare
 * package context whose {@code getApplicationContext()} is {@code null}. So a provider call that
 * arrives first (自由作業盤's {@code run_command}, 応用管理's {@code describe}) found a Termux that
 * did not exist yet. On +015 that was the "ERROR:cannot start: NullPointerException" of every
 * command request, from the install until Termux's window was opened by hand.
 *
 * <h3>How</h3>
 *
 * {@link #ensure} sends one explicit broadcast to {@link Receiver}, a manifest receiver of ours.
 * Delivering it makes the framework create {@code TermuxApplication} and run its {@code onCreate()}
 * on the main thread; the receiver then releases the waiting Binder thread.
 */
public final class ApplicationStarter {

    /** Long enough for a cold {@code TermuxApplication.onCreate()} behind a busy main thread. */
    private static final long WAIT_SECONDS = 15;

    private static final Object LOCK = new Object();
    @Nullable
    private static volatile CountDownLatch waiting;

    private ApplicationStarter() {
    }

    /**
     * The application context of {@code context}'s package, starting the Application first when
     * this process was born for another package of the shared UID. {@code null} when it could not
     * be started in time — the caller answers "not ready" and the next request tries again. Never
     * throws. Must not be called on the main thread while the Application is missing (it would
     * wait for itself): there it returns {@code null} at once.
     */
    @Nullable
    public static Context ensure(@NonNull Context context) {
        Context app = context.getApplicationContext();
        if (app != null) return app;
        if (Looper.myLooper() == Looper.getMainLooper()) return null;
        synchronized (LOCK) {
            app = context.getApplicationContext();
            if (app != null) return app;
            CountDownLatch latch = new CountDownLatch(1);
            waiting = latch;
            long identity = Binder.clearCallingIdentity();
            try {
                Intent intent = new Intent();
                intent.setClassName(context.getPackageName(), Receiver.class.getName());
                intent.addFlags(Intent.FLAG_RECEIVER_FOREGROUND);
                context.sendBroadcast(intent);
                latch.await(WAIT_SECONDS, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } catch (RuntimeException e) {
                // answered below: still no application
            } finally {
                Binder.restoreCallingIdentity(identity);
                waiting = null;
            }
        }
        return context.getApplicationContext();
    }

    /** By the time this runs, the framework has created the Application and run its onCreate(). */
    public static final class Receiver extends BroadcastReceiver {
        @Override
        public void onReceive(Context context, Intent intent) {
            CountDownLatch latch = waiting;
            if (latch != null) latch.countDown();
        }
    }
}
