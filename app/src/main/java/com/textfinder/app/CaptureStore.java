package com.textfinder.app;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;

final class CaptureStore {
    static Uri save(Context context, Bitmap bitmap) throws IOException {
        String name = "CameraLiveSearch_" + System.currentTimeMillis() + ".jpg";
        if (Build.VERSION.SDK_INT >= 29) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Images.Media.DISPLAY_NAME, name);
            values.put(MediaStore.Images.Media.MIME_TYPE, "image/jpeg");
            values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Camera Live Search");
            values.put(MediaStore.Images.Media.IS_PENDING, 1);
            Uri uri = context.getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values);
            if (uri == null) throw new IOException("Could not create image");
            try {
                try (OutputStream out = context.getContentResolver().openOutputStream(uri)) {
                    if (out == null || !bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) throw new IOException("Could not save image");
                }
                ContentValues ready = new ContentValues();
                ready.put(MediaStore.Images.Media.IS_PENDING, 0);
                context.getContentResolver().update(uri, ready, null, null);
                return uri;
            } catch (IOException | RuntimeException error) {
                context.getContentResolver().delete(uri, null, null);
                throw error;
            }
        }
        File directory = new File(context.getFilesDir(), "captures");
        if (!directory.exists() && !directory.mkdirs()) throw new IOException("Could not create image folder");
        File file = new File(directory, name);
        try (OutputStream out = new FileOutputStream(file)) {
            if (!bitmap.compress(Bitmap.CompressFormat.JPEG, 95, out)) throw new IOException("Could not save image");
        } catch (IOException error) { file.delete(); throw error; }
        return FileProvider.getUriForFile(context, context.getPackageName() + ".files", file);
    }
}
