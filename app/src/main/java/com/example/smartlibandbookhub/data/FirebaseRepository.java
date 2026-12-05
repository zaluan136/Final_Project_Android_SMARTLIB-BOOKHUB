package com.example.smartlibandbookhub.data;

import com.example.smartlibandbookhub.BuildConfig;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.FirebaseFunctionsException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class FirebaseRepository implements FirebaseDataSource {
  private static final java.util.concurrent.ExecutorService LOCAL_EXECUTOR = java.util.concurrent.Executors
      .newSingleThreadExecutor();
  private final FirebaseAuth auth = FirebaseAuth.getInstance();
  private final FirebaseFirestore database = FirebaseFirestore.getInstance();

  public OnlineSession user() {
    FirebaseUser user = auth.getCurrentUser();
    return user == null ? null : new OnlineSession(user.getUid(), user.isEmailVerified());
  }

  public void signOut() {
    auth.signOut();
  }

  public Task<Void> signIn(String email, String password) {
    return asVoid(auth.signInWithEmailAndPassword(email, password));
  }

  public Task<Void> register(String email, String password) {
    return asVoid(auth.createUserWithEmailAndPassword(email, password));
  }

  public Task<Void> resetPassword(String email) {
    return auth.sendPasswordResetEmail(email);
  }

  public Task<Void> sendVerification() {
    return auth.getCurrentUser().sendEmailVerification();
  }

  public Task<Void> refreshUser() {
    FirebaseUser current = auth.getCurrentUser();
    return asVoid(current.reload().continueWithTask(task -> {
      checkTask(task);
      return current.getIdToken(true);
    }));
  }

  public Task<String> token() {
    return auth.getCurrentUser().getIdToken(true).continueWith(task -> {
      checkTask(task);
      Object role = task.getResult().getClaims().get("role");
      return role instanceof String ? (String) role : "reader";
    });
  }

  private static void checkTask(Task<?> task) throws Exception {
    if (task.isCanceled())
      throw new java.util.concurrent.CancellationException();
    if (!task.isSuccessful()) {
      Exception error = task.getException();
      if (error != null)
        throw error;
      throw new IllegalStateException("Firebase task failed");
    }
  }

  private Task<Void> asVoid(Task<?> source) {
    return source.continueWith(task -> {
      checkTask(task);
      return null;
    });
  }

  public Task<List<OnlineBook>> books() {
    return database.collection("books").whereEqualTo("archived", false).limit(100)
        .get(Source.SERVER).continueWith(task -> {
          checkTask(task);
          List<OnlineBook> books = new ArrayList<>();
          for (DocumentSnapshot book : task.getResult().getDocuments()) {
            OnlineBook item = new OnlineBook(book.getId(), book.getString("title"),
                book.getString("author"), book.getString("shelf"), book.getLong("available"));
            item.isbn = book.getString("isbn");
            item.category = book.getString("category");
            item.coverUrl = book.getString("coverUrl");
            item.description = book.getString("description");
            item.pageCount = book.getLong("pageCount");
            books.add(item);
          }
          return books;
        });
  }

  public Task<List<OnlineLoan>> loans(boolean staff, String userId) {
    Query query = staff ? database.collection("loans")
        : database.collection("loans").whereEqualTo("readerId", userId);
    return query.limit(100).get(Source.SERVER).continueWith(task -> {
      checkTask(task);
      List<OnlineLoan> loans = new ArrayList<>();
      for (DocumentSnapshot loan : task.getResult().getDocuments()) {
        OnlineLoan item = new OnlineLoan(loan.getId(), loan.getString("title"),
            loan.getString("status"), loan.getLong("dueDay"));
        item.readerId = loan.getString("readerId");
        item.bookId = loan.getString("bookId");
        item.pickupDay = loan.getLong("pickupDay");
        item.returnDay = loan.getLong("returnDay");
        item.approvedDay = loan.getLong("approvedDay");
        item.checkoutDay = loan.getLong("checkoutDay");
        item.createdAt = loan.getDate("createdAt");
        loans.add(item);
      }
      return loans;
    });
  }

  public Task<Void> command(Map<String, Object> data) {
    if (BuildConfig.DEBUG) {
      return auth.getCurrentUser().getIdToken(false).continueWithTask(tokenTask -> {
        checkTask(tokenTask);
        String token = tokenTask.getResult().getToken();
        return Tasks.call(LOCAL_EXECUTOR, () -> {
          java.net.HttpURLConnection connection = (java.net.HttpURLConnection) new java.net.URL(
              "http://127.0.0.1:4174/bookhub").openConnection();
          try {
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(5000);
            connection.setReadTimeout(30000);
            connection.setRequestProperty("Authorization", "Bearer " + token);
            connection.setRequestProperty("Content-Type", "application/json");
            connection.setDoOutput(true);
            try (java.io.OutputStream out = connection.getOutputStream()) {
              out.write(new org.json.JSONObject(data).toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            int status = connection.getResponseCode();
            if (status != 200) {
              String message = "Không thể xử lý yêu cầu.";
              try (java.io.InputStream in = connection.getErrorStream()) {
                if (in != null) {
                  java.util.Scanner scanner = new java.util.Scanner(in, StandardCharsets.UTF_8.name())
                      .useDelimiter("\\A");
                  if (scanner.hasNext())
                    message = new org.json.JSONObject(scanner.next()).optString("error", message);
                }
              }
              throw new OnlineCommandException(message, status == 400, null);
            }
            return null;
          } finally {
            connection.disconnect();
          }
        });
      });
    }
    return FirebaseFunctions.getInstance("asia-southeast1").getHttpsCallable("bookhub").call(data)
        .continueWith(task -> {
          if (!task.isSuccessful()) {
            Exception cause = task.getException();
            boolean precondition = cause instanceof FirebaseFunctionsException
                && ((FirebaseFunctionsException) cause)
                    .getCode() == FirebaseFunctionsException.Code.FAILED_PRECONDITION;
            throw new OnlineCommandException(cause == null ? null : cause.getMessage(), precondition, cause);
          }
          return null;
        });
  }
}
