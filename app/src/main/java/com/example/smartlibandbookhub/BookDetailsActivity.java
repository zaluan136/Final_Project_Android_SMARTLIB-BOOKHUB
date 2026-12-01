package com.example.smartlibandbookhub;

import android.app.DatePickerDialog;
import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.example.smartlibandbookhub.data.FirebaseRepository;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Calendar;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class BookDetailsActivity extends AppCompatActivity {
  private MaterialButton reserve;
  private String bookId;
  private String title;
  private String reservationRequestId;
  private long reservationDay = Long.MIN_VALUE;

  @Override
  protected void onCreate(Bundle saved) {
    super.onCreate(saved);
    EdgeToEdge.enable(this);
    setContentView(R.layout.activity_book_details);
    ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.details_root), (view, insets) -> {
      Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars());
      view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
      return WindowInsetsCompat.CONSUMED;
    });
    com.google.android.material.appbar.MaterialToolbar toolbar = findViewById(R.id.details_toolbar);
    toolbar.setNavigationOnClickListener(v -> finish());
    Intent data = getIntent();
    bookId = data.getStringExtra("id");
    title = value(data, "title");
    if (saved != null) {
      reservationRequestId = saved.getString("reservationRequestId");
      reservationDay = saved.getLong("reservationDay", Long.MIN_VALUE);
    }
    if (bookId == null || bookId.isEmpty()) {
      finish();
      return;
    }
    ((TextView) findViewById(R.id.detail_cover)).setText(title);
    BookCoverLoader.load(findViewById(R.id.detail_cover_image), value(data, "coverUrl"));
    ((TextView) findViewById(R.id.detail_title)).setText(title);
    ((TextView) findViewById(R.id.detail_author)).setText(value(data, "author"));
    ((TextView) findViewById(R.id.detail_category)).setText(value(data, "category"));
    String description = value(data, "description");
    ((TextView) findViewById(R.id.detail_description)).setText(
        description.trim().isEmpty() ? getString(R.string.book_description_empty) : description);
    findViewById(R.id.detail_publishing_section).setVisibility(View.VISIBLE);
    int pages = data.getIntExtra("pageCount", 0);
    ((TextView) findViewById(R.id.detail_publishing)).setText(getString(R.string.book_publishing_info,
        display(value(data, "publisher")), display(value(data, "publishedDate")),
        display(value(data, "language")), pages > 0 ? String.valueOf(pages) : getString(R.string.metadata_missing)));
    int available = data.getIntExtra("available", 0);
    int copies = data.getIntExtra("copies", 0);
    ((TextView) findViewById(R.id.detail_availability)).setText(available > 0
        ? getString(R.string.book_availability, available, copies)
        : getString(R.string.book_unavailable));
    ((TextView) findViewById(R.id.detail_info)).setText(getString(R.string.book_detail_info,
        display(value(data, "shelf")), display(value(data, "isbn")), data.getIntExtra("loanDays", 14),
        LibraryFormat.money(data.getLongExtra("dailyFine", 0))));
    boolean reader = data.getBooleanExtra("reader", false);
    reserve = findViewById(R.id.details_reserve);
    reserve.setEnabled(reader && available > 0);
    TextView reason = findViewById(R.id.detail_reservation_reason);
    if (!reader || available <= 0) {
      reason.setText(reader ? R.string.reserve_out_of_stock : R.string.reserve_reader_only);
      reason.setVisibility(View.VISIBLE);
    }
    reserve.setOnClickListener(v -> chooseDate());
  }

  private static String value(Intent data, String key) {
    String value = data.getStringExtra(key);
    return value == null ? "" : value;
  }

  private String display(String text) {
    return text.trim().isEmpty() ? getString(R.string.metadata_missing) : text;
  }

  @Override
  protected void onSaveInstanceState(@androidx.annotation.NonNull Bundle outState) {
    super.onSaveInstanceState(outState);
    outState.putString("reservationRequestId", reservationRequestId);
    outState.putLong("reservationDay", reservationDay);
  }

  private void chooseDate() {
    Calendar now = Calendar.getInstance(java.util.TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
    DatePickerDialog picker = new DatePickerDialog(this, (view, year, month, day) -> {
      long pickup = LibraryFormat.epochDay(year, month, day);
      new MaterialAlertDialogBuilder(this).setTitle("Xác nhận đặt lịch")
          .setMessage("Đặt “" + title + "” vào " + LibraryFormat.date(pickup) + "?")
          .setNegativeButton("Hủy", null)
          .setPositiveButton("Xác nhận", (dialog, which) -> reserve(pickup)).show();
    }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
    Calendar min = Calendar.getInstance();
    min.clear();
    min.set(now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH));
    min.set(Calendar.HOUR_OF_DAY, 0);
    min.set(Calendar.MINUTE, 0);
    min.set(Calendar.SECOND, 0);
    min.set(Calendar.MILLISECOND, 0);
    picker.getDatePicker().setMinDate(min.getTimeInMillis());
    min.add(Calendar.DAY_OF_MONTH, 7);
    picker.getDatePicker().setMaxDate(min.getTimeInMillis());
    picker.show();
  }

  private void reserve(long pickup) {
    reserve.setEnabled(false);
    Map<String, Object> data = new HashMap<>();
    data.put("command", "reserve");
    data.put("bookId", bookId);
    data.put("pickupDay", pickup);
    if (reservationRequestId == null || reservationDay != pickup) {
      reservationDay = pickup;
      reservationRequestId = UUID.randomUUID().toString();
    }
    data.put("requestId", reservationRequestId);
    new FirebaseRepository().command(data).addOnCompleteListener(this, task -> {
      if (task.isSuccessful()) {
        setResult(RESULT_OK);
        finish();
      } else {
        reserve.setEnabled(true);
        Exception error = task.getException();
        String message = error instanceof com.example.smartlibandbookhub.data.OnlineCommandException
            && ((com.example.smartlibandbookhub.data.OnlineCommandException) error).preconditionFailed
                ? error.getMessage()
                : "Chưa xác định được kết quả. Kiểm tra kết nối và thử lại cùng ngày nhận.";
        new MaterialAlertDialogBuilder(this).setTitle("Chưa thể xác nhận")
            .setMessage(message)
            .setPositiveButton("Đóng", null).show();
      }
    });
  }
}
