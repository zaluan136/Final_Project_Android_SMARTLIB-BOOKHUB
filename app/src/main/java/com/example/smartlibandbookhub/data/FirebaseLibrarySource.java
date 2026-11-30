package com.example.smartlibandbookhub.data;

import com.example.smartlibandbookhub.domain.Library;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Query;
import com.google.firebase.firestore.Source;
import java.util.Map;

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

  @Override
  public Library read(long today) throws Exception {
    FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
    if (user == null) throw new IllegalStateException("Vui lòng đăng nhập để sử dụng thư viện.");
    if (!user.isEmailVerified()) throw new IllegalStateException("Vui lòng xác minh email để tiếp tục.");
    Object claim = Tasks.await(user.getIdToken(true)).getClaims().get("role");
    boolean staff = "admin".equals(claim) || "librarian".equals(claim);
    Library library = new Library();
    DocumentSnapshot settings = Tasks.await(database.document("settings/library").get(Source.SERVER));
    if (settings.exists()) {
      library.maxLoans = (int) number(settings, "maxLoans");
      library.loanDays = (int) number(settings, "loanDays");
      library.renewalDays = (int) number(settings, "renewalDays");
      library.maxRenewals = (int) number(settings, "maxRenewals");
      library.dailyFine = number(settings, "dailyFine");
    }
    for (DocumentSnapshot document : Tasks.await(database.collection("books")
        .whereEqualTo("archived", false).limit(100).get(Source.SERVER)).getDocuments()) {
      Library.Book book = new Library.Book(document.getId(), text(document, "title"),
          text(document, "author"), text(document, "category"), text(document, "isbn"),
          text(document, "shelf"), text(document, "description"), (int) number(document, "copies"),
          0xFF20695C);
      book.serverAvailable = (int) number(document, "available");
      library.books.add(book);
    }
    Query query = database.collection("loans");
    if (!staff) query = query.whereEqualTo("readerId", user.getUid());
    for (DocumentSnapshot document : Tasks.await(query.limit(100).get(Source.SERVER)).getDocuments()) {
      Library.Loan loan = new Library.Loan();
      loan.id = document.getId();
      loan.bookId = text(document, "bookId");
      String readerId = text(document, "readerId");
      loan.readerId = user.getUid().equals(readerId) ? Library.READER_ID : readerId;
      try { loan.status = Library.Status.valueOf(text(document, "status")); }
      catch (IllegalArgumentException ignored) { continue; }
      loan.pickupDay = number(document, "pickupDay");
      loan.dueDay = number(document, "dueDay");
      loan.returnDay = number(document, "returnDay");
      loan.finePerDay = number(document, "finePerDay");
      loan.renewals = (int) number(document, "renewals");
      boolean found = false;
      for (Library.Book book : library.books) if (book.id.equals(loan.bookId)) { found = true; break; }
      if (!found && !loan.bookId.isEmpty()) {
        Library.Book placeholder = new Library.Book(loan.bookId, text(document, "title"), "", "", "", "", "", 0, 0xFF20695C);
        placeholder.archived = true;
        library.books.add(placeholder);
      }
      library.loans.add(loan);
    }
    return library;
  }

  public void command(Map<String, Object> data) throws Exception {
    Tasks.await(commands.command(data));
  }

  @Override
  public Library change(long today, LibraryStore.Change change) {
    throw new UnsupportedOperationException("Thao tác này cần gửi đến máy chủ.");
  }
}
