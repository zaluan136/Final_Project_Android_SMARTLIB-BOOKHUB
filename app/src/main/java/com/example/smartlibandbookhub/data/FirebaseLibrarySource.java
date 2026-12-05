package com.example.smartlibandbookhub.data;

import com.example.smartlibandbookhub.domain.Library;
import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FieldPath;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.Source;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

public final class FirebaseLibrarySource implements LibraryDataSource {
  private final FirebaseFirestore database = FirebaseFirestore.getInstance();
  private final FirebaseRepository commands = new FirebaseRepository();

  private static String text(DocumentSnapshot document, String field) {
    String value = document.getString(field);
    return value == null ? "" : value;
  }

  private static long number(DocumentSnapshot document, String field) {
    Long value = document.getLong(field);
    return value == null ? 0L : value;
  }

  private static <T> T await(Task<T> task, long deadline) throws Exception {
    long remaining = deadline - android.os.SystemClock.elapsedRealtime();
    if (remaining <= 0)
      throw new TimeoutException("Không thể tải dữ liệu thư viện trong thời gian cho phép.");
    return Tasks.await(task, remaining, TimeUnit.MILLISECONDS);
  }

  private List<DocumentSnapshot> readAll(Query source, long deadline) throws Exception {
    List<DocumentSnapshot> documents = new ArrayList<>();
    Query query = source.orderBy(FieldPath.documentId()).limit(100);
    DocumentSnapshot cursor = null;
    while (true) {
      QuerySnapshot page = await((cursor == null ? query : query.startAfter(cursor)).get(Source.SERVER), deadline);
      List<DocumentSnapshot> batch = page.getDocuments();
      documents.addAll(batch);
      if (batch.size() < 100)
        return documents;
      cursor = batch.get(batch.size() - 1);
    }
  }

  @Override
  public Library read(long today) throws Exception {
    FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
    if (user == null)
      throw new IllegalStateException("Vui lòng đăng nhập để sử dụng thư viện.");
    if (!user.isEmailVerified())
      throw new IllegalStateException("Vui lòng xác minh email để tiếp tục.");
    long deadline = android.os.SystemClock.elapsedRealtime() + 15000;
    Object claim = await(user.getIdToken(true), deadline).getClaims().get("role");
    boolean staff = "admin".equals(claim) || "librarian".equals(claim);
    Library library = new Library();
    DocumentSnapshot settings = await(database.document("settings/library").get(Source.SERVER), deadline);
    if (settings.exists()) {
      library.maxLoans = (int) number(settings, "maxLoans");
      library.loanDays = (int) number(settings, "loanDays");
      library.renewalDays = (int) number(settings, "renewalDays");
      library.maxRenewals = (int) number(settings, "maxRenewals");
      library.dailyFine = number(settings, "dailyFine");
    }
    Set<String> bookIds = new HashSet<>();
    for (DocumentSnapshot document : readAll(database.collection("books")
        .whereEqualTo("archived", false), deadline)) {
      Library.Book book = new Library.Book(document.getId(), text(document, "title"),
          text(document, "author"), text(document, "category"), text(document, "isbn"),
          text(document, "shelf"), text(document, "description"), (int) number(document, "copies"),
          0xFF20695C);
      book.coverUrl = text(document, "coverUrl");
      book.publisher = text(document, "publisher");
      book.publishedDate = text(document, "publishedDate");
      book.language = text(document, "language");
      book.pageCount = (int) Math.max(0, Math.min(100000, number(document, "pageCount")));
      book.serverAvailable = (int) number(document, "available");
      library.books.add(book);
      bookIds.add(book.id);
    }
    Query query = database.collection("loans");
    if (!staff)
      query = query.whereEqualTo("readerId", user.getUid());
    for (DocumentSnapshot document : readAll(query, deadline)) {
      Library.Loan loan = new Library.Loan();
      loan.id = document.getId();
      loan.bookId = text(document, "bookId");
      String readerId = text(document, "readerId");
      loan.readerId = user.getUid().equals(readerId) ? Library.READER_ID : readerId;
      try {
        loan.status = Library.Status.valueOf(text(document, "status"));
      } catch (IllegalArgumentException ignored) {
        continue;
      }
      loan.pickupDay = number(document, "pickupDay");
      loan.dueDay = number(document, "dueDay");
      loan.returnDay = number(document, "returnDay");
      loan.finePerDay = number(document, "finePerDay");
      loan.renewals = (int) number(document, "renewals");
      if (!loan.bookId.isEmpty() && bookIds.add(loan.bookId)) {
        Library.Book placeholder = new Library.Book(loan.bookId, text(document, "title"), "", "", "", "", "", 0,
            0xFF20695C);
        placeholder.archived = true;
        library.books.add(placeholder);
      }
      library.loans.add(loan);
    }
    return library;
  }

  @Override
  public void command(Map<String, Object> data) throws Exception {
    try {
      Tasks.await(commands.command(data));
    } catch (java.util.concurrent.ExecutionException error) {
      if (error.getCause() instanceof Exception)
        throw (Exception) error.getCause();
      throw error;
    }
  }

}
