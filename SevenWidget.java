package my.sevenboy.seven;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.RectF;
import android.widget.RemoteViews;
import java.io.File;
import java.io.FileOutputStream;

/**
 * Seven's home screen widgets (wide and compact). They draw from the last state saved in
 * SharedPreferences, so they keep showing the last song even when the app is not running.
 * The buttons send the same broadcasts as the media notification (see MediaBridge).
 */
public class SevenWidget extends AppWidgetProvider {
    private static final String PREFS = "seven_widget";
    private static final String ACTION = "my.sevenboy.seven.media.";
    private static final String ART_FILE = "widget_art.png";
    private static final int TEXT = 0xFFF2F0F5;

    @Override
    public void onUpdate(Context context, AppWidgetManager manager, int[] ids) {
        renderAll(context);
    }

    @Override
    public void onEnabled(Context context) {
        renderAll(context);
    }

    private static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** A new song: names, and its cover (a file path, or empty). */
    public static void track(Context c, String title, String artist, String artPath) {
        saveArt(c, artPath);
        prefs(c).edit().putString("title", title == null ? "" : title).putString("artist", artist == null ? "" : artist).apply();
        renderAll(c);
    }

    public static void playing(Context c, boolean playing) {
        prefs(c).edit().putBoolean("playing", playing).apply();
        renderAll(c);
    }

    public static void liked(Context c, boolean liked, int accent) {
        prefs(c).edit().putBoolean("liked", liked).putInt("accent", accent | 0xFF000000).apply();
        renderAll(c);
    }

    /** The cover, scaled and rounded once here so the widget only has to show a bitmap. */
    private static void saveArt(Context c, String path) {
        File out = new File(c.getFilesDir(), ART_FILE);
        if (path == null || path.length() == 0) {
            out.delete();
            return;
        }
        try {
            Bitmap src = BitmapFactory.decodeFile(path);
            if (src == null) {
                out.delete();
                return;
            }
            int size = 192;
            int side = Math.min(src.getWidth(), src.getHeight());
            Bitmap square = Bitmap.createBitmap(src, (src.getWidth() - side) / 2, (src.getHeight() - side) / 2, side, side);
            Bitmap scaled = Bitmap.createScaledBitmap(square, size, size, true);
            Bitmap round = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888);
            Canvas canvas = new Canvas(round);
            Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            float radius = size * 0.25f;
            canvas.drawRoundRect(new RectF(0, 0, size, size), radius, radius, paint);
            paint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.SRC_IN));
            canvas.drawBitmap(scaled, 0, 0, paint);
            FileOutputStream os = new FileOutputStream(out);
            round.compress(Bitmap.CompressFormat.PNG, 100, os);
            os.close();
        } catch (Throwable e) {
            out.delete();
        }
    }

    public static void renderAll(Context c) {
        try {
            AppWidgetManager m = AppWidgetManager.getInstance(c);
            update(c, m, new ComponentName(c, SevenWidgetWide.class), true);
            update(c, m, new ComponentName(c, SevenWidgetSmall.class), false);
        } catch (Throwable ignored) {
        }
    }

    private static void update(Context c, AppWidgetManager m, ComponentName who, boolean wide) {
        int[] ids = m.getAppWidgetIds(who);
        if (ids == null || ids.length == 0) return;
        m.updateAppWidget(ids, build(c, wide));
    }

    private static int id(Context c, String name, String type) {
        return c.getResources().getIdentifier(name, type, c.getPackageName());
    }

    private static PendingIntent button(Context c, String name, int code) {
        Intent i = new Intent(ACTION + name);
        i.setPackage(c.getPackageName());
        return PendingIntent.getBroadcast(c, 100 + code, i, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    private static RemoteViews build(Context c, boolean wide) {
        SharedPreferences p = prefs(c);
        String title = p.getString("title", "");
        String artist = p.getString("artist", "");
        boolean playing = p.getBoolean("playing", false);
        boolean liked = p.getBoolean("liked", false);
        int accent = p.getInt("accent", 0xFFFA586A);
        RemoteViews v = new RemoteViews(c.getPackageName(), id(c, wide ? "widget_wide" : "widget_small", "layout"));

        v.setTextViewText(id(c, "title", "id"), title.length() > 0 ? title : "Seven Music");
        v.setTextViewText(id(c, "artist", "id"), title.length() > 0 ? artist : "Tap to open");

        File art = new File(c.getFilesDir(), ART_FILE);
        Bitmap cover = art.exists() ? BitmapFactory.decodeFile(art.getPath()) : null;
        int artId = id(c, "art", "id");
        if (cover != null) {
            v.setImageViewBitmap(artId, cover);
        } else {
            v.setImageViewResource(artId, id(c, "widget_cover", "drawable"));
        }

        int playId = id(c, "play", "id");
        v.setImageViewResource(playId, id(c, playing ? "ic_w_pause" : "ic_w_play", "drawable"));
        v.setInt(playId, "setColorFilter", TEXT);
        v.setOnClickPendingIntent(playId, button(c, playing ? "pause" : "play", playing ? 2 : 3));

        int nextId = id(c, "next", "id");
        v.setInt(nextId, "setColorFilter", TEXT);
        v.setOnClickPendingIntent(nextId, button(c, "next", 4));

        // The wide one has play / pause and next only; favourite and previous are the compact's.
        if (!wide) {
            int starId = id(c, "star", "id");
            v.setImageViewResource(starId, id(c, liked ? "ic_w_star_filled" : "ic_w_star", "drawable"));
            v.setInt(starId, "setColorFilter", liked ? accent : TEXT);
            v.setOnClickPendingIntent(starId, button(c, "like", 5));
            int prevId = id(c, "prev", "id");
            v.setInt(prevId, "setColorFilter", TEXT);
            v.setOnClickPendingIntent(prevId, button(c, "prev", 1));
        }

        Intent launch = c.getPackageManager().getLaunchIntentForPackage(c.getPackageName());
        if (launch != null) {
            PendingIntent open = PendingIntent.getActivity(c, 100, launch, PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
            v.setOnClickPendingIntent(id(c, "root", "id"), open);
        }
        return v;
    }
}
