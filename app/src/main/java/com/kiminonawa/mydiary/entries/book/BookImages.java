package com.kiminonawa.mydiary.entries.book;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * The photos of the book, read in the background (a few are kept in memory so turning back is fast).
 */
public class BookImages {

    private final LruCache<String, Bitmap> cache;
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Set<String> loading = new HashSet<>();
    private final Set<View> views = new HashSet<>();
    private boolean closed;

    public BookImages() {
        int max = (int) Math.min(Runtime.getRuntime().maxMemory() / 6, 64L * 1024 * 1024);
        cache = new LruCache<String, Bitmap>(max) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount();
            }
        };
    }

    /**
     * The pages that are redrawn when a photo is ready.
     */
    public void watch(View view) {
        views.add(view);
    }

    /**
     * The photo if it is ready, else null (it is read and the pages are drawn again).
     */
    public Bitmap get(final String path, final int width, final int height) {
        Bitmap bitmap = cache.get(path);
        if (bitmap != null || closed || loading.contains(path)) {
            return bitmap;
        }
        loading.add(path);
        worker.execute(new Runnable() {
            @Override
            public void run() {
                final Bitmap read = decode(path, Math.max(width, height));
                main.post(new Runnable() {
                    @Override
                    public void run() {
                        loading.remove(path);
                        if (closed || read == null) {
                            return;
                        }
                        cache.put(path, read);
                        for (View view : views) {
                            view.invalidate();
                        }
                    }
                });
            }
        });
        return null;
    }

    private static Bitmap decode(String path, int maxSide) {
        try {
            BitmapFactory.Options bounds = new BitmapFactory.Options();
            bounds.inJustDecodeBounds = true;
            BitmapFactory.decodeFile(path, bounds);
            if (bounds.outWidth <= 0) {
                return null;
            }
            int sample = 1;
            while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) {
                sample *= 2;
            }
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inSampleSize = sample;
            return BitmapFactory.decodeFile(path, options);
        } catch (Throwable e) {
            return null;
        }
    }

    public void close() {
        closed = true;
        views.clear();
        worker.shutdownNow();
        cache.evictAll();
    }
}
