package my.sevenboy.seven;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;

/**
 * A see-through screen that opens Android's file picker and reports back. The app itself
 * cannot hear a picker's answer, so MediaBridge starts this, and Rust asks for the result.
 * "save": the file named by "file" is written to the place the listener picks.
 * "open": the picked file is copied into the app's cache and its path is the result.
 */
public class PickerActivity extends Activity {
    /** null while the picker is up; "" when nothing was chosen or it failed; else the answer. */
    public static volatile String result;

    private static final int PICK = 7001;
    private String mode;
    private String file;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        mode = getIntent().getStringExtra("mode");
        file = getIntent().getStringExtra("file");
        // Turned round or revived: the picker is already up (or its answer is in).
        if (state != null) return;
        try {
            Intent pick;
            if ("save".equals(mode)) {
                pick = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                pick.setType("application/json");
                pick.putExtra(Intent.EXTRA_TITLE, getIntent().getStringExtra("name"));
            } else {
                pick = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                pick.setType("*/*");
            }
            pick.addCategory(Intent.CATEGORY_OPENABLE);
            startActivityForResult(pick, PICK);
        } catch (Throwable e) {
            result = "";
            finish();
        }
    }

    @Override
    protected void onActivityResult(int request, int code, Intent data) {
        String answer = "";
        try {
            if (request == PICK && code == RESULT_OK && data != null && data.getData() != null) {
                Uri uri = data.getData();
                if ("save".equals(mode)) {
                    copy(new FileInputStream(file), getContentResolver().openOutputStream(uri, "wt"));
                    answer = "saved";
                } else {
                    File out = new File(getCacheDir(), "picked-" + System.nanoTime());
                    copy(getContentResolver().openInputStream(uri), new FileOutputStream(out));
                    answer = out.getAbsolutePath();
                }
            }
        } catch (Throwable e) {
            answer = "";
        }
        result = answer;
        finish();
    }

    private static void copy(InputStream in, OutputStream out) throws java.io.IOException {
        try {
            byte[] buffer = new byte[16 * 1024];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
        } finally {
            try { in.close(); } catch (Throwable ignored) { }
            try { out.close(); } catch (Throwable ignored) { }
        }
    }
}
