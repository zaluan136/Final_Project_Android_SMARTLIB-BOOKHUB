package com.example.smartlibandbookhub;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.widget.ImageView;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class BookCoverLoader {
  private static final int MAX_BYTES = 2 * 1024 * 1024;
  private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(3);
  private static final Handler MAIN = new Handler(Looper.getMainLooper());
  private static final LruCache<String, Bitmap> CACHE = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
    @Override
    protected int sizeOf(String key, Bitmap bitmap) {
      return bitmap.getByteCount();
    }
  };

  private BookCoverLoader() {
  }

  static void load(ImageView view, String url) {
    view.setTag(url);
    view.setImageDrawable(null);
    view.setVisibility(View.GONE);
    setFallbackVisible(view, true);
    if (url == null || !url.startsWith("https://"))
      return;
    Bitmap cached = CACHE.get(url);
    if (cached != null) {
      view.setImageBitmap(cached);
      view.setVisibility(View.VISIBLE);
      setFallbackVisible(view, false);
      return;
    }
    WeakReference<ImageView> target = new WeakReference<>(view);
    EXECUTOR.execute(() -> {
      Bitmap bitmap = download(url);
      if (bitmap == null)
        return;
      CACHE.put(url, bitmap);
      MAIN.post(() -> {
        ImageView image = target.get();
        if (image != null && url.equals(image.getTag())) {
          image.setImageBitmap(bitmap);
          image.setVisibility(View.VISIBLE);
          setFallbackVisible(image, false);
        }
      });
    });
  }

  private static void setFallbackVisible(ImageView image, boolean visible) {
    if (!(image.getParent() instanceof View))
      return;
    View parent = (View) image.getParent();
    int id = image.getId() == R.id.book_cover_image ? R.id.book_cover : R.id.detail_cover;
    View fallback = parent.findViewById(id);
    if (fallback != null)
      fallback.setVisibility(visible ? View.VISIBLE : View.GONE);
  }

  private static Bitmap download(String url) {
    HttpURLConnection connection = null;
    try {
      URL address = new URL(url);
      for (int redirects = 0;; redirects++) {
        if (!"https".equalsIgnoreCase(address.getProtocol()))
          return null;
        connection = (HttpURLConnection) address.openConnection();
        connection.setInstanceFollowRedirects(false);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        int status = connection.getResponseCode();
        if (status == 200)
          break;
        if (status < 300 || status >= 400 || redirects >= 3)
          return null;
        String location = connection.getHeaderField("Location");
        if (location == null)
          return null;
        address = new URL(address, location);
        connection.disconnect();
        connection = null;
      }
      if (connection.getContentLength() > MAX_BYTES)
        return null;
      ByteArrayOutputStream bytes = new ByteArrayOutputStream();
      try (InputStream stream = connection.getInputStream()) {
        byte[] buffer = new byte[8192];
        int count;
        while ((count = stream.read(buffer)) != -1) {
          if (bytes.size() + count > MAX_BYTES)
            return null;
          bytes.write(buffer, 0, count);
        }
      }
      byte[] data = bytes.toByteArray();
      BitmapFactory.Options options = new BitmapFactory.Options();
      options.inJustDecodeBounds = true;
      BitmapFactory.decodeByteArray(data, 0, data.length, options);
      if (options.outWidth <= 0 || options.outHeight <= 0)
        return null;
      options.inSampleSize = 1;
      while (options.outWidth / options.inSampleSize > 512
          || options.outHeight / options.inSampleSize > 512)
        options.inSampleSize *= 2;
      options.inJustDecodeBounds = false;
      return BitmapFactory.decodeByteArray(data, 0, data.length, options);
    } catch (Exception ignored) {
      return null;
    } finally {
      if (connection != null)
        connection.disconnect();
    }
  }
}
