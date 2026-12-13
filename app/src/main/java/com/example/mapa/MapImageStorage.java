package com.example.mapa;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.graphics.Bitmap;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import androidx.annotation.RequiresApi;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;

final class MapImageStorage {
    private static final String PNG_MIME_TYPE = "image/png";

    private MapImageStorage() {
    }

    static void save(Context context, Bitmap image) throws IOException {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            saveToMediaStore(context.getContentResolver(), image);
        } else {
            saveToPicturesDirectory(context, image);
        }
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private static void saveToMediaStore(ContentResolver resolver, Bitmap image) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.Images.Media.DISPLAY_NAME, "Mapa_" + System.currentTimeMillis() + ".png");
        values.put(MediaStore.Images.Media.MIME_TYPE, PNG_MIME_TYPE);
        values.put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES);
        values.put(MediaStore.Images.Media.IS_PENDING, 1);

        Uri gallery = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        Uri imageUri = resolver.insert(gallery, values);
        if (imageUri == null) {
            throw new IOException("Could not create an image in MediaStore");
        }

        try {
            try (OutputStream output = resolver.openOutputStream(imageUri)) {
                writePng(image, output);
            }

            ContentValues published = new ContentValues();
            published.put(MediaStore.Images.Media.IS_PENDING, 0);
            if (resolver.update(imageUri, published, null, null) != 1) {
                throw new IOException("Could not publish the image in MediaStore");
            }
        } catch (IOException | RuntimeException error) {
            try {
                resolver.delete(imageUri, null, null);
            } catch (RuntimeException cleanupError) {
                error.addSuppressed(cleanupError);
            }
            throw error;
        }
    }

    private static void saveToPicturesDirectory(Context context, Bitmap image) throws IOException {
        File directory = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES);
        Files.createDirectories(directory.toPath());
        File file = File.createTempFile("Mapa_", ".png", directory);

        try (OutputStream output = new FileOutputStream(file)) {
            writePng(image, output);
        } catch (IOException | RuntimeException error) {
            try {
                Files.deleteIfExists(file.toPath());
            } catch (IOException | RuntimeException cleanupError) {
                error.addSuppressed(cleanupError);
            }
            throw error;
        }

        MediaScannerConnection.scanFile(
                context, new String[]{file.getAbsolutePath()}, new String[]{PNG_MIME_TYPE}, null
        );
    }

    private static void writePng(Bitmap image, OutputStream output) throws IOException {
        if (output == null || !image.compress(Bitmap.CompressFormat.PNG, 100, output)) {
            throw new IOException("Could not write the map PNG");
        }
    }
}
