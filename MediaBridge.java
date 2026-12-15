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
        });
        session.setActive(true);

        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override public void onReceive(Context context, Intent intent) {
                String action = intent.getAction();
                if (action == null) return;
                if (action.equals(ACTION + "play")) events.add(1);
                else if (action.equals(ACTION + "pause")) events.add(2);
                else if (action.equals(ACTION + "next")) events.add(3);
                else if (action.equals(ACTION + "prev")) events.add(4);
                else if (action.equals(ACTION + "like")) events.add(6);
            }
        };
        IntentFilter filter = new IntentFilter();
        filter.addAction(ACTION + "play");
        filter.addAction(ACTION + "pause");
        filter.addAction(ACTION + "next");
        filter.addAction(ACTION + "prev");
        filter.addAction(ACTION + "like");
        if (Build.VERSION.SDK_INT >= 33) {
            a.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
            if (a.checkSelfPermission("android.permission.POST_NOTIFICATIONS") != PackageManager.PERMISSION_GRANTED) {
                a.requestPermissions(new String[] {"android.permission.POST_NOTIFICATIONS"}, 7);
            }
        } else {
            a.registerReceiver(receiver, filter);
        }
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

    /** The next button pressed on the system card or widget: 1 play, 2 pause, 3 next, 4 previous, 5 stop, 6 like; 0 none. */
    public int poll() {
        Integer e = events.poll();
        return e == null ? 0 : e.intValue();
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
        if (session == null) return;
        MediaMetadata.Builder m = new MediaMetadata.Builder();
        m.putString(MediaMetadata.METADATA_KEY_TITLE, title);
        m.putString(MediaMetadata.METADATA_KEY_ARTIST, artist);
        m.putString(MediaMetadata.METADATA_KEY_ALBUM, album);
        if (durationMs > 0) m.putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs);
        if (art != null) m.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, art);
        session.setMetadata(m.build());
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
        try {
            SevenWidget.playing(activity, isPlaying);
        } catch (Throwable ignored) {
        }
        if (session == null) return;
        long actions = PlaybackState.ACTION_PLAY | PlaybackState.ACTION_PAUSE | PlaybackState.ACTION_PLAY_PAUSE
                | PlaybackState.ACTION_SKIP_TO_NEXT | PlaybackState.ACTION_SKIP_TO_PREVIOUS | PlaybackState.ACTION_STOP;
        PlaybackState.Builder b = new PlaybackState.Builder();
        b.setActions(actions);
        b.setState(isPlaying ? PlaybackState.STATE_PLAYING : PlaybackState.STATE_PAUSED, position, isPlaying ? 1.0f : 0.0f);
        session.setPlaybackState(b.build());
        post();
    }

    /** Whether the playing song is a favourite, and the app's accent colour, for the home screen widget. */
    public void liked(boolean isLiked, int accent) {
        try {
            SevenWidget.liked(activity, isLiked, accent);
        } catch (Throwable ignored) {
        }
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
        n.addAction(action(android.R.drawable.ic_media_previous, "Previous", button("prev", 1)));
        if (playing) {
            n.addAction(action(android.R.drawable.ic_media_pause, "Pause", button("pause", 2)));
        } else {
            n.addAction(action(android.R.drawable.ic_media_play, "Play", button("play", 3)));
        }
        n.addAction(action(android.R.drawable.ic_media_next, "Next", button("next", 4)));
        n.setStyle(new Notification.MediaStyle()
                .setMediaSession(session.getSessionToken())
                .setShowActionsInCompactView(0, 1, 2));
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
