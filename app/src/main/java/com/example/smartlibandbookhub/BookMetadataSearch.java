package com.example.smartlibandbookhub;

import android.os.Handler;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.json.JSONArray;
import org.json.JSONObject;

final class BookMetadataSearch {
  interface Callback {
    void complete(List<Result> results, Exception error);
  }

  private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
  private static final Handler MAIN = new Handler(Looper.getMainLooper());

  static final class Result {
    String title = "", authors = "", isbn = "", category = "", coverUrl = "";
    String description = "", publisher = "", publishedDate = "", language = "";
    int pages;

    String label() {
      return title + "\\n" + (authors.isEmpty() ? "Chưa có tác giả" : authors)
          + (language.isEmpty() ? "" : " · " + language)
          + (publishedDate.isEmpty() ? "" : " · " + publishedDate)
          + (isbn.isEmpty() ? "" : " · ISBN " + isbn);
    }
  }

  private BookMetadataSearch() {
  }

  static void search(String term, Callback callback) {
    EXECUTOR.execute(() -> {
      List<Result> results = new ArrayList<>();
      Exception failure = null;
      Set<String> seen = new HashSet<>();
      String compact = term.replaceAll("[\\\\s-]", "");
      String query = compact.matches("(?:97[89][0-9]{10}|[0-9]{9}[0-9Xx])") ? "isbn:" + compact : term;
      boolean success = false;
      for (String language : new String[] { "vi", "en" }) {
        try {
          load(query, language, results, seen);
          success = true;
        } catch (Exception error) {
          failure = error;
        }
      }
      Exception error = success ? null : failure;
      MAIN.post(() -> callback.complete(results, error));
    });
  }

  private static void load(String query, String language, List<Result> results, Set<String> seen)
      throws Exception {
    String url = "https://www.googleapis.com/books/v1/volumes?q="
        + URLEncoder.encode(query, StandardCharsets.UTF_8.name()) + "&maxResults=30&projection=full&langRestrict="
        + language;
    HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
    try {
      connection.setConnectTimeout(7000);
      connection.setReadTimeout(10000);
      if (connection.getResponseCode() != 200)
        throw new java.io.IOException("Metadata unavailable");
      ByteArrayOutputStream out = new ByteArrayOutputStream();
      try (InputStream in = connection.getInputStream()) {
        byte[] buffer = new byte[8192];
        int count;
        while ((count = in.read(buffer)) != -1) {
          if (out.size() + count > 2 * 1024 * 1024)
            throw new java.io.IOException("Response too large");
          out.write(buffer, 0, count);
        }
      }
      JSONArray items = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8)).optJSONArray("items");
      if (items == null)
        return;
      for (int i = 0; i < items.length(); i++) {
        JSONObject item = items.optJSONObject(i);
        if (item == null || !seen.add(item.optString("id")))
          continue;
        JSONObject info = item.optJSONObject("volumeInfo");
        if (info == null)
          continue;
        Result result = new Result();
        result.title = info.optString("title", "");
        if (result.title.isEmpty())
          continue;
        result.authors = join(info.optJSONArray("authors"));
        result.category = join(info.optJSONArray("categories"));
        result.publisher = info.optString("publisher", "");
        result.publishedDate = info.optString("publishedDate", "");
        result.language = info.optString("language", "");
        result.pages = info.optInt("pageCount", 0);
        result.description = android.text.Html.fromHtml(info.optString("description", ""),
            android.text.Html.FROM_HTML_MODE_COMPACT).toString();
        JSONObject images = info.optJSONObject("imageLinks");
        if (images != null)
          result.coverUrl = images.optString("thumbnail", "").replaceFirst("^http:", "https:");
        JSONArray ids = info.optJSONArray("industryIdentifiers");
        if (ids != null)
          for (int j = 0; j < ids.length(); j++) {
            JSONObject id = ids.optJSONObject(j);
            if (id == null)
              continue;
            String type = id.optString("type");
            if ("ISBN_13".equals(type)) {
              result.isbn = id.optString("identifier", "");
              break;
            }
            if ("ISBN_10".equals(type))
              result.isbn = id.optString("identifier", "");
          }
        results.add(result);
      }
    } finally {
      connection.disconnect();
    }
  }

  private static String join(JSONArray values) {
    if (values == null)
      return "";
    List<String> strings = new ArrayList<>();
    for (int i = 0; i < values.length(); i++) {
      String value = values.optString(i, "");
      if (!value.isEmpty())
        strings.add(value);
    }
    return android.text.TextUtils.join(", ", strings);
  }
}
