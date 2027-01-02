package my.sevenboy.seven;

import android.app.Notification;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.net.wifi.WifiManager;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;

/**
 * Keeps Seven a foreground app while music plays. Without it Android, after the app has been
 * out of sight for a while, cuts its network and may freeze it. MediaBridge hands it the
 * playback notification; everything here runs on the main thread.
 */
public class SevenService extends Service {
    private static final int NOTIFICATION_ID = 7;
    /** How long a pause is waited out before the app is let go. */
    private static final long PAUSE_GRACE_MS = 10 * 60 * 1000;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static SevenService live;
    private static Notification card;
    private static boolean playing;
    private static boolean starting;

    private PowerManager.WakeLock wake;
    private WifiManager.WifiLock wifi;
    private boolean leaving;

    private final Runnable letGo = new Runnable() {
        @Override public void run() {
            // The notification stays; the app just stops being held in the foreground.
            stopForeground(Service.STOP_FOREGROUND_DETACH);
            live = null;
            stopSelf();
        }
    };

    public static void update(final Context context, final Notification notification, final boolean isPlaying) {
        final Context app = context.getApplicationContext();
        MAIN.post(new Runnable() {
            @Override public void run() {
                card = notification;
                playing = isPlaying;
                if (live != null) {
                    live.apply();
                } else if (playing && !starting) {
                    try {
                        starting = true;
                        app.startForegroundService(new Intent(app, SevenService.class));
                    } catch (Throwable refused) {
                        // Android refuses a start from the background; the next one in sight works.
                        starting = false;
                    }
                }
            }
        });
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        starting = false;
        live = this;
        if (card == null || !foreground()) {
            live = null;
            stopSelf();
            return START_NOT_STICKY;
        }
        apply();
        return START_NOT_STICKY;
    }

    private boolean foreground() {
        try {
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(NOTIFICATION_ID, card, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
            } else {
                startForeground(NOTIFICATION_ID, card);
            }
            return true;
        } catch (Throwable refused) {
            return false;
        }
    }

    private void apply() {
        if (playing) {
            MAIN.removeCallbacks(letGo);
            leaving = false;
            foreground();
            hold();
        } else {
            release();
            if (!leaving) {
                leaving = true;
                MAIN.postDelayed(letGo, PAUSE_GRACE_MS);
            }
        }
    }

    /** The processor and Wi-Fi stay awake with the screen off, so the next song can load. */
    private void hold() {
        try {
            if (wake == null) {
                PowerManager power = (PowerManager) getSystemService(Context.POWER_SERVICE);
                wake = power.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "seven:playback");
                wake.setReferenceCounted(false);
                WifiManager manager = (WifiManager) getApplicationContext().getSystemService(Context.WIFI_SERVICE);
                wifi = manager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "seven:playback");
                wifi.setReferenceCounted(false);
            }
            wake.acquire();
            wifi.acquire();
        } catch (Throwable ignored) {
        }
    }

    private void release() {
        try {
            if (wake != null && wake.isHeld()) wake.release();
            if (wifi != null && wifi.isHeld()) wifi.release();
        } catch (Throwable ignored) {
        }
    }

    @Override
    public void onTaskRemoved(Intent rootIntent) {
        stopForeground(Service.STOP_FOREGROUND_REMOVE);
        live = null;
        stopSelf();
        // Swiped off Recents: the music stops with the app (see MediaBridge.stopWithScreen).
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    @Override
    public void onDestroy() {
        MAIN.removeCallbacks(letGo);
        release();
        live = null;
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
