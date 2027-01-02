package my.sevenboy.seven;

import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Icon;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.os.Build;
import android.view.MenuItem;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.PopupMenu;
import java.util.concurrent.ConcurrentLinkedQueue;

/** The system side of Seven's playback: a media session plus its notification. */
public class MediaBridge {
    private static final String CHANNEL = "seven_playback";
    private static final int NOTIFICATION_ID = 7;
    private static final String ACTION = "my.sevenboy.seven.media.";

    private final ConcurrentLinkedQueue<Integer> events = new ConcurrentLinkedQueue<Integer>();
    private Activity activity;
    private MediaSession session;
    private NotificationManager manager;
    private String title = "";
    private String artist = "";
    private String album = "";
    private long durationMs = 0;
    private Bitmap art = null;
    private boolean playing = false;
    private long positionMs = 0;
    /** When positionMs was true (elapsedRealtime): a state rebuilt later must carry on from the real place. */
    private long positionAt = 0;
    /** The newest position asked for with the seek bar (milliseconds); -1 when none is waiting. */
    private volatile long seekMs = -1;
    /** Repeat mode: 0 off, 1 all, 2 one. */
    private int repeat = 0;
    private boolean liked = false;

    /** Runs on the Java main thread, so the session's callbacks arrive there too. */
    public void init(Activity a) {
        activity = a;
        manager = (NotificationManager) a.getSystemService(Context.NOTIFICATION_SERVICE);
        NotificationChannel channel = new NotificationChannel(CHANNEL, "Playback", NotificationManager.IMPORTANCE_LOW);
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);

        session = new MediaSession(a, "Seven");
        session.setCallback(new MediaSession.Callback() {
            @Override public void onPlay() { events.add(1); }
            @Override public void onPause() { events.add(2); }
            @Override public void onSkipToNext() { events.add(3); }
            @Override public void onSkipToPrevious() { events.add(4); }
            @Override public void onStop() { events.add(5); }
            @Override public void onSeekTo(long pos) {
                seekMs = Math.max(0, pos);
                events.add(7);
                // The bar follows the finger at once; the player's own state corrects it later.
                positionMs = Math.max(0, pos);
                positionAt = android.os.SystemClock.elapsedRealtime();
                publishState();
            }
            @Override public void onCustomAction(String action, android.os.Bundle extras) {
                if ("repeat".equals(action)) events.add(8);
                else if ("like".equals(action)) events.add(6);
            }
        });
        session.setActive(true);
        stopWithScreen(a);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (action == null) return;
                if (action.equals(ACTION + "play")) events.add(1);
                else if (action.equals(ACTION + "pause")) events.add(2);
                else if (action.equals(ACTION + "next")) events.add(3);
                else if (action.equals(ACTION + "prev")) events.add(4);
                else if (action.equals(ACTION + "like")) events.add(6);
                else if (action.equals(ACTION + "repeat")) events.add(8);
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION + "play");
        filter.addAction(ACTION + "pause");
        filter.addAction(ACTION + "next");
        filter.addAction(ACTION + "prev");
        filter.addAction(ACTION + "like");
        filter.addAction(ACTION + "repeat");
        if (Build.VERSION.SDK_INT >= 33) {
            a.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            if (a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                a.requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 7);
            }
        } else {
            a.registerReceiver(receiver, filter);
        }
    }

    /**
     * The player lives in native code that cannot be started twice in one process and does not
     * stop when the activity goes (swiped off Recents): left alone it plays on with nothing to
     * control it, and the next launch hangs on a black screen. So the process goes with the
     * activity. Just before destroy, because NativeActivity's own onDestroy waits on the
     * native thread and would never return.
     */
    private void stopWithScreen(final Activity main) {
        main.getApplication().registerActivityLifecycleCallbacks(new android.app.Application.ActivityLifecycleCallbacks() {
            @Override public void onActivityPreDestroyed(Activity a) {
                // Android 10 and later.
                if (a == main && !a.isChangingConfigurations()) quit(a);
            }
            @Override public void onActivityStopped(Activity a) {
                // Older phones have no call before destroy: a closing activity stops first.
                if (Build.VERSION.SDK_INT < 29 && a == main && a.isFinishing()) quit(a);
            }
            @Override public void onActivityCreated(Activity a, android.os.Bundle b) {}
            @Override public void onActivityStarted(Activity a) {}
            @Override public void onActivityResumed(Activity a) {}
            @Override public void onActivityPaused(Activity a) {}
            @Override public void onActivitySaveInstanceState(Activity a, android.os.Bundle b) {}
            @Override public void onActivityDestroyed(Activity a) {}
        });
    }

    /** Takes down the notification and the widget's play state, then ends the app. */
    private void quit(Context context) {
        try {
            SevenWidget.playing(context, false);
        } catch (Throwable ignored) {
        }
        try {
            if (session != null) session.release();
            manager.cancel(NOTIFICATION_ID);
        } catch (Throwable ignored) {
        }
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    private volatile String pasted = null;

    /** Android's own popup menu with "Paste", below the point (x, y) in window pixels. */
    public void showPaste(final int x, final int y) {
        if (activity == null) return;
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    final ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
                    final View anchor = new View(activity);
                    FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(1, 1);
                    lp.leftMargin = Math.max(0, x);
                    lp.topMargin = Math.max(0, y);
                    decor.addView(anchor, lp);
                    PopupMenu menu = new PopupMenu(activity, anchor);
                    menu.getMenu().add(0, 1, 0, "Paste");
                    menu.setOnMenuItemClickListener(new PopupMenu.OnMenuItemClickListener() {
                        @Override public boolean onMenuItemClick(MenuItem item) {
                            readClipboard();
                            return true;
                        }
                    });
                    menu.setOnDismissListener(new PopupMenu.OnDismissListener() {
                        @Override public void onDismiss(PopupMenu m) {
                            decor.removeView(anchor);
                        }
                    });
                    menu.show();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    private void readClipboard() {
        try {
            ClipboardManager cm = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData data = cm.getPrimaryClip();
            if (data != null && data.getItemCount() > 0) {
                CharSequence t = data.getItemAt(0).coerceToText(activity);
                if (t != null) pasted = t.toString();
            }
        } catch (Throwable ignored) {
        }
    }

    /** Opens the file picker (see PickerActivity); false where this build has none. */
    public boolean pick(String mode, String name, String file) {
        if (activity == null) return false;
        try {
            PickerActivity.result = null;
            Intent i = new Intent(activity, PickerActivity.class);
            i.putExtra("mode", mode);
            i.putExtra("name", name);
            i.putExtra("file", file);
            activity.startActivity(i);
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /**
     * Takes the listener to the page where Seven is allowed to write to shared storage (the
     * Download folder and the like): "All files access" on Android 11+, the storage permission
     * prompt below that. True when the page or prompt was opened, or access is already there.
     */
    public boolean askStorage() {
        if (activity == null) return false;
        try {
            if (Build.VERSION.SDK_INT >= 30) {
                if (android.os.Environment.isExternalStorageManager()) return true;
                try {
                    Intent i = new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION",
                            android.net.Uri.parse("package:" + activity.getPackageName()));
                    activity.startActivity(i);
                } catch (Throwable e) {
                    // Some builds lack the per-app page: the general list does the same job.
                    activity.startActivity(new Intent("android.settings.MANAGE_ALL_FILES_ACCESS_PERMISSION"));
                }
            } else {
                activity.requestPermissions(new String[] { "android.permission.WRITE_EXTERNAL_STORAGE" }, 7002);
            }
            return true;
        } catch (Throwable e) {
            return false;
        }
    }

    /** The picker's answer, once; null while it is still up. */
    public String takePick() {
        try {
            String r = PickerActivity.result;
            if (r != null) PickerActivity.result = null;
            return r;
        } catch (Throwable e) {
            return "";
        }
    }

    /** The text chosen with Paste, once; null if none. */
    public String takePaste() {
        String p = pasted;
        pasted = null;
        return p;
    }

    /** The next button pressed on the system card or widget: 1 play, 2 pause, 3 next, 4 previous, 5 stop, 6 like, 7 seek (see takeSeek), 8 repeat; 0 none. */
    public int poll() {
        Integer e = events.poll();
        return e == null ? 0 : e.intValue();
    }

    /** A short system toast, for answers to buttons pressed on the card while the app is out of sight. */
    public void say(final String text) {
        if (activity == null) return;
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                try {
                    android.widget.Toast.makeText(activity, text, android.widget.Toast.LENGTH_SHORT).show();
                } catch (Throwable ignored) {
                }
            }
        });
    }

    /** The position the seek bar was moved to, in milliseconds, once; -1 when none. */
    public long takeSeek() {
        long m = seekMs;
        seekMs = -1;
        return m;
    }

    /** A new song: its names, cover (a file path, or empty) and length. */
    public void track(String t, String ar, String al, String artPath, long duration) {
        title = t;
        artist = ar;
        album = al;
        durationMs = duration;
        art = null;
        if (artPath != null && artPath.length() > 0) {
            try {
                art = BitmapFactory.decodeFile(artPath);
            } catch (Throwable ignored) {
            }
        }
        try {
            SevenWidget.track(activity, title, artist, artPath);
        } catch (Throwable ignored) {
        }
        publishMetadata();
        post();
    }

    private void publishMetadata() {
        if (session == null) return;
        MediaMetadata.Builder m = new MediaMetadata.Builder();
        m.putString(MediaMetadata.METADATA_KEY_TITLE, title);
        m.putString(MediaMetadata.METADATA_KEY_ARTIST, artist);
        m.putString(MediaMetadata.METADATA_KEY_ALBUM, album);
        if (durationMs > 0) m.putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs);
        if (art != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        session.setMetadata(m.build());
    }

    /**
     * The song's real length once the player knows it (a listing often has none, and without a
     * length the system draws a dead seek bar).
     */
    public void duration(long ms) {
        if (ms <= 0 || ms == durationMs) return;
        durationMs = ms;
        publishMetadata();
        post();
    }

    /** Which fade is the newest: an older one that gets cancelled must not have the last word. */
    private int barTurn;
    private android.os.CancellationSignal barCancel;

    /**
     * Fades the status bar and the navigation bar (with its home bar) out or back in, instead
     * of the system's slide. False where the system cannot (before Android 11).
     */
    public boolean bars(final boolean hidden) {
        if (Build.VERSION.SDK_INT < 30 || activity == null) return false;
        activity.runOnUiThread(new Runnable() {
            @Override public void run() {
                fadeBars(hidden);
            }
        });
        return true;
    }

    private void fadeBars(final boolean hidden) {
        final android.view.WindowInsetsController control = activity.getWindow().getDecorView().getWindowInsetsController();
        if (control == null) return;
        final int turn = ++barTurn;
        if (barCancel != null) barCancel.cancel();
        barCancel = new android.os.CancellationSignal();
        control.setSystemBarsBehavior(android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
        final int types = android.view.WindowInsets.Type.systemBars();
        control.controlWindowInsetsAnimation(types, 350, null, barCancel, new android.view.WindowInsetsAnimationControlListener() {
            @Override public void onReady(final android.view.WindowInsetsAnimationController bars, int ready) {
                android.animation.ValueAnimator fade = android.animation.ValueAnimator.ofFloat(0f, 1f);
                fade.setDuration(350);
                fade.addUpdateListener(new android.animation.ValueAnimator.AnimatorUpdateListener() {
                    @Override public void onAnimationUpdate(android.animation.ValueAnimator a) {
                        if (bars.isCancelled() || bars.isFinished()) return;
                        float t = (Float) a.getAnimatedValue();
                        // The bars stand in their place all along; only their strength changes.
                        bars.setInsetsAndAlpha(bars.getShownStateInsets(), hidden ? 1f - t : t, t);
                        if (t >= 1f) bars.finish(!hidden);
                    }
                });
                fade.start();
            }

            @Override public void onFinished(android.view.WindowInsetsAnimationController bars) {
            }

            @Override public void onCancelled(android.view.WindowInsetsAnimationController bars) {
                // Refused or interrupted: the plain way, unless a newer fade has taken over.
                if (turn != barTurn) return;
                if (hidden) control.hide(types);
                else control.show(types);
            }
        });
    }

    /** Play state and position (milliseconds); Android moves the bar along by itself. */
    public void state(boolean isPlaying, long position) {
        playing = isPlaying;
        positionMs = position;
        positionAt = android.os.SystemClock.elapsedRealtime();
        try {
            SevenWidget.playing(activity, isPlaying);
        } catch (Throwable ignored) {
        }
        publishState();
        post();
    }

    /** The session's play state, seek bar and the repeat / favourite buttons. */
    private void publishState() {
        if (session == null) return;
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_STOP
                | PlaybackState.ACTION_SEEK_TO;
        PlaybackState.Builder b = new PlaybackState.Builder();
        b.setActions(actions);
        // The last position reported is old by now while the song plays on (the player reports
        // only jumps, the system moves the bar by itself): rebuilding the state for a favourite
        // or repeat change must not send the bar back to it.
        long now = positionMs;
        if (playing) {
            now += android.os.SystemClock.elapsedRealtime() - positionAt;
            if (durationMs > 0) now = Math.min(now, durationMs);
        }
        b.setState(playing ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, now, playing ? 1.0f : 0.0f);
        int repeatIcon = repeatIcon();
        if (repeatIcon != 0) b.addCustomAction("repeat", repeatLabel(), repeatIcon);
        int likeIcon = likeIcon();
        if (likeIcon != 0) b.addCustomAction("like", liked ? "Unfavourite" : "Favourite", likeIcon);
        session.setPlaybackState(b.build());
    }

    /** An icon of the app's own (drawable/ic_n_*, shipped with the widget resources); 0 where this build has none. */
    private int icon(String name) {
        try {
            return activity.getResources().getIdentifier(name, "drawable", activity.getPackageName());
        } catch (Throwable e) {
            return 0;
        }
    }

    private int repeatIcon() {
        return icon(repeat == 2 ? "ic_n_repeat_one" : repeat == 1 ? "ic_n_repeat_on" : "ic_n_repeat");
    }

    private String repeatLabel() {
        return repeat == 2 ? "Repeat one" : repeat == 1 ? "Repeat all" : "Repeat off";
    }

    private int likeIcon() {
        return icon(liked ? "ic_n_star_on" : "ic_n_star");
    }

    /** Whether the playing song is a favourite, and the app's accent colour, for the home screen widget. */
    public void liked(boolean isLiked, int accent) {
        try {
            SevenWidget.liked(activity, isLiked, accent);
        } catch (Throwable ignored) {
        }
        if (liked != isLiked) {
            liked = isLiked;
            publishState();
            post();
        }
    }

    /** The repeat mode (0 off, 1 all, 2 one), for the card's repeat button. */
    public void repeatMode(int mode) {
        if (repeat == mode) return;
        repeat = mode;
        publishState();
        post();
    }

    private PendingIntent button(String name, int code) {
        Intent i = new Intent(ACTION + name);
        i.setPackage(activity.getPackageName());
        return PendingIntent.getBroadcast(activity, code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private Notification.Action action(int icon, String label, PendingIntent pi) {
        return new Notification.Action.Builder(Icon.createWithResource(activity, icon), label, pi).build();
    }

    private void post() {
        if (manager == null || session == null || title.length() == 0) return;
        Intent launch = activity.getPackageManager().getLaunchIntentForPackage(activity.getPackageName());
        PendingIntent open = PendingIntent.getActivity(activity, 0, launch, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder n = new Notification.Builder(activity, CHANNEL);
        n.setSmallIcon(android.R.drawable.ic_media_play);
        n.setContentTitle(title);
        n.setContentText(artist);
        n.setSubText(album.length() > 0 ? album : null);
        if (art != null) n.setLargeIcon(art);
        n.setContentIntent(open);
        n.setOngoing(playing);
        n.setShowWhen(false);
        n.setVisibility(Notification.VISIBILITY_PUBLIC);
        // Before Android 13 the card is built from these buttons; from 13 on, from the session.
        int repeatIcon = repeatIcon();
        if (repeatIcon != 0) n.addAction(action(repeatIcon, repeatLabel(), button("repeat", 5)));
        n.addAction(action(android.R.drawable.ic_media_previous, "Previous", button("prev", 1)));
        if (playing) {
            n.addAction(action(android.R.drawable.ic_media_pause, "Pause", button("pause", 2)));
        } else {
            n.addAction(action(android.R.drawable.ic_media_play, "Play", button("play", 3)));
        }
        n.addAction(action(android.R.drawable.ic_media_next, "Next", button("next", 4)));
        int likeIcon = likeIcon();
        if (likeIcon != 0) n.addAction(action(likeIcon, liked ? "Unfavourite" : "Favourite", button("like", 6)));
        // Compact view: previous, play / pause, next (shifted by one when the repeat button leads).
        int lead = repeatIcon != 0 ? 1 : 0;
        n.setStyle(new Notification.MediaStyle()
                .setMediaSession(session.getSessionToken())
                .setShowActionsInCompactView(lead, lead + 1, lead + 2));
        Notification card = n.build();
        try {
            manager.notify(NOTIFICATION_ID, card);
        } catch (Throwable ignored) {
        }
        // Holds the app in the foreground while it plays (absent from the plain APK).
        try {
            SevenService.update(activity, card, playing);
        } catch (Throwable ignored) {
        }
    }
}
