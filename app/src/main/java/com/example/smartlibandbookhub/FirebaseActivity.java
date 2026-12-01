package com.example.smartlibandbookhub;

import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.datepicker.CalendarConstraints;
import com.google.android.material.datepicker.CompositeDateValidator;
import com.google.android.material.datepicker.DateValidatorPointBackward;
import com.google.android.material.datepicker.DateValidatorPointForward;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.firebase.FirebaseApp;
import com.example.smartlibandbookhub.data.FirebaseRepository;
import com.example.smartlibandbookhub.data.OnlineBook;
import com.example.smartlibandbookhub.data.OnlineLoan;
import java.util.HashMap;
import java.util.Map;

public final class FirebaseActivity extends AppCompatActivity {
  private LinearLayout content;
  private FirebaseViewModel viewModel;
  private boolean busy;
  private String renderedScreen;
  private EditText emailField;
  private String restoredEmail;

  @Override
  public void onCreate(Bundle state) {
    super.onCreate(state);
    EdgeToEdge.enable(this);
    setContentView(R.layout.activity_firebase);
    restoredEmail = state == null ? "" : state.getString("email", "");
    ViewCompat.setOnApplyWindowInsetsListener(
        findViewById(R.id.firebase_root),
        (v, i) -> {
          Insets b = i.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
          v.setPadding(b.left, b.top, b.right, b.bottom);
          return i;
        });
    content = findViewById(R.id.firebase_content);
    findViewById(R.id.firebase_back).setOnClickListener(v -> finish());
    if (FirebaseApp.getApps(this).isEmpty()) {
      label("Thư viện trực tuyến", 28);
      label("Chưa kết nối thư viện", 20);
      label("Thư viện trực tuyến chưa sẵn sàng. Vui lòng liên hệ quản trị viên.", 16);
      return;
    }
    viewModel = new ViewModelProvider(this,
        new FirebaseViewModelFactory(new FirebaseRepository())).get(FirebaseViewModel.class);
    viewModel.getState().observe(this, this::render);
    viewModel.getEvent().observe(this, event -> {
      if (event == null)
        return;
      if (event.retry == null) {
        viewModel.consumeEvent();
        message(event.text);
      } else {
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
            .setTitle("Chưa hoàn tất").setMessage(event.text)
            .setNegativeButton("Đóng", (d, w) -> viewModel.consumeEvent())
            .setPositiveButton("Thử lại", (d, w) -> {
              viewModel.consumeEvent();
              viewModel.send(event.retry);
            }).create();
        dialog.setOnCancelListener(d -> viewModel.consumeEvent());
        dialog.show();
      }
    });
  }

  private void render(FirebaseViewModel.State state) {
    busy = state.busy;
    findViewById(R.id.firebase_loading).setVisibility(busy ? View.VISIBLE : View.GONE);
    if ("login".equals(state.screen) && "login".equals(renderedScreen))
      return;
    renderedScreen = state.screen;
    content.removeAllViews();
    if ("login".equals(state.screen)) {
      login();
      return;
    }
    label("Thư viện trực tuyến", 27);
    button("Đăng xuất", viewModel::signOut);
    if ("verify".equals(state.screen)) {
      label("Xác minh địa chỉ email để tiếp tục. Kiểm tra hộp thư và cả mục thư rác.", 16);
      button("Gửi email xác minh", viewModel::sendVerification);
      button("Tôi đã xác minh, kiểm tra lại", viewModel::checkVerification);
      return;
    }
    if (state.busy) {
      label("Đang tải dữ liệu từ máy chủ…", 14);
      return;
    }
    if (state.error != null) {
      label(state.error, 15);
      button("Thử lại", viewModel::refresh);
      return;
    }
    label("Vai trò: " + roleLabel(state.role), 14);
    button("Làm mới dữ liệu", viewModel::refresh);
    label("Danh mục sách", 22);
    if (state.role.equals("admin") || state.role.equals("librarian")) {
      button("Thêm sách", this::addOnlineBook);
    }
    if (state.books.isEmpty())
      label("Thư viện chưa có sách. Quản trị cần nhập danh mục ban đầu.", 15);
    for (OnlineBook book : state.books) {
      showCover(book.coverUrl);
      label(book.title + "\n" + LibraryFormat.displayText(book.author) + "\nVị trí: "
          + LibraryFormat.displayText(book.shelf) + "\nSố bản có sẵn: " + book.available, 16);
      label("ISBN: " + LibraryFormat.displayText(book.isbn) + "\nThể loại: "
          + LibraryFormat.displayText(book.category) + "\nSố trang: "
          + (book.pageCount == null || book.pageCount == 0 ? "—" : book.pageCount)
          + "\nTóm tắt: " + LibraryFormat.displayText(book.description), 14);
      if ("reader".equals(state.role)) {
        button("Chọn ngày nhận sách: " + book.title, () -> choosePickupDay(book.id));
      }
    }
    boolean staff = state.role.equals("admin") || state.role.equals("librarian");
    label(staff ? "Quầy mượn và trả sách (tối đa 100 phiếu)" : "Phiếu của bạn (tối đa 100 phiếu)", 22);
    if (state.loans.isEmpty())
      label("Chưa có phiếu mượn nào.", 15);
    for (OnlineLoan loan : state.loans) {
      String status = loan.status;
      label(loan.title + "\n" + loanStatusLabel(status), 16);
      Long due = loan.dueDay;
      if (due != null && due > 0) {
        label("Hạn trả: " + LibraryFormat.date(due), 14);
      }
      if ("BORROWED".equals(status)) {
        button(staff ? "Xác nhận trả sách" : "Gia hạn",
            () -> loanCommand(staff ? "return" : "renew", loan.id));
      }
      if ("RESERVED".equals(status)) {
        button(staff ? "Xác nhận bàn giao" : "Hủy yêu cầu",
            () -> loanCommand(staff ? "checkout" : "cancel", loan.id));
      }
    }
  }

  private String loanStatusLabel(String status) {
    if (status == null)
      return "Không rõ trạng thái";
    switch (status) {
      case "RESERVED":
        return "Đã đặt lịch";
      case "BORROWED":
        return "Đang mượn";
      case "RETURNED":
        return "Đã trả";
      case "CANCELLED":
        return "Đã hủy";
      case "EXPIRED":
        return "Hết hạn nhận";
      case "WAITING":
        return "Đang chờ sách";
      default:
        return status;
    }
  }

  private String roleLabel(String role) {
    switch (role) {
      case "admin":
        return "Quản trị viên";
      case "librarian":
        return "Thủ thư";
      case "reader":
        return "Độc giả";
      default:
        return role;
    }
  }

  private void login() {
    View form = getLayoutInflater().inflate(R.layout.view_online_login, content, false);
    content.addView(form);
    EditText email = form.findViewById(R.id.login_email);
    emailField = email;
    email.setText(restoredEmail);
    EditText password = form.findViewById(R.id.login_password);
    form.findViewById(R.id.login_submit).setOnClickListener(v -> {
      if (busy)
        return;
      String e = email.getText().toString().trim();
      String p = password.getText().toString();
      if (e.isEmpty() || p.isEmpty())
        message("Nhập email và mật khẩu.");
      else
        viewModel.signIn(e, p);
    });
    form.findViewById(R.id.login_register).setOnClickListener(v -> {
      if (busy)
        return;
      String e = email.getText().toString().trim();
      String p = password.getText().toString();
      if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches() || p.length() < 12)
        message("Nhập email hợp lệ và mật khẩu ít nhất 12 ký tự.");
      else
        viewModel.register(e, p);
    });
    form.findViewById(R.id.login_reset).setOnClickListener(v -> {
      if (busy)
        return;
      String e = email.getText().toString().trim();
      if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches())
        message("Nhập email hợp lệ trước.");
      else
        viewModel.resetPassword(e);
    });
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    if (emailField != null)
      out.putString("email", emailField.getText().toString());
    super.onSaveInstanceState(out);
  }

  private void addOnlineBook() {
    LinearLayout fields = new LinearLayout(this);
    fields.setOrientation(LinearLayout.VERTICAL);
    int padding = Math.round(24 * getResources().getDisplayMetrics().density);
    fields.setPadding(padding, 0, padding, 0);
    EditText title = bookField(fields, "Tên sách");
    EditText author = bookField(fields, "Tác giả");
    EditText copies = bookField(fields, "Số bản");
    copies.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    EditText isbn = bookField(fields, "ISBN");
    EditText category = bookField(fields, "Thể loại");
    EditText shelf = bookField(fields, "Vị trí kệ");
    EditText coverUrl = bookField(fields, "URL ảnh bìa (https://)");
    coverUrl.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_VARIATION_URI);
    EditText pageCount = bookField(fields, "Số trang");
    pageCount.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
    EditText description = bookField(fields, "Mô tả");
    description.setInputType(android.text.InputType.TYPE_CLASS_TEXT
        | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    description.setMinLines(3);
    description.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);

    android.widget.ScrollView scroll = new android.widget.ScrollView(this);
    scroll.setFillViewport(true);
    scroll.addView(fields);
    androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
        .setTitle("Thêm sách").setView(scroll)
        .setNegativeButton("Hủy", null).setPositiveButton("Thêm", null).create();
    dialog.setOnShowListener(ignored -> dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)
        .setOnClickListener(v -> {
          String name = title.getText().toString().trim();
          String writer = author.getText().toString().trim();
          int count;
          int pages;
          try {
            count = Integer.parseInt(copies.getText().toString());
          } catch (NumberFormatException e) {
            count = 0;
          }
          try {
            pages = pageCount.getText().toString().trim().isEmpty()
                ? 0
                : Integer.parseInt(pageCount.getText().toString().trim());
          } catch (NumberFormatException e) {
            pages = -1;
          }
          String cover = coverUrl.getText().toString().trim();
          if (name.isEmpty() || writer.isEmpty() || count < 1 || count > 999
              || pages < 0 || pages > 100000
              || (!cover.isEmpty() && !android.util.Patterns.WEB_URL.matcher(cover).matches())
              || (!cover.isEmpty() && !cover.startsWith("https://"))) {
            message("Kiểm tra tên sách, tác giả, số bản, số trang và URL bìa https.");
            return;
          }
          Map<String, Object> data = new HashMap<>();
          data.put("title", name);
          data.put("author", writer);
          data.put("copies", count);
          data.put("isbn", isbn.getText().toString().trim());
          data.put("category", category.getText().toString().trim());
          data.put("shelf", shelf.getText().toString().trim());
          data.put("coverUrl", cover);
          data.put("pageCount", pages);
          data.put("description", description.getText().toString().trim());
          dialog.dismiss();
          viewModel.command("addBook", data);
        }));
    dialog.show();
  }

  private EditText bookField(LinearLayout fields, String hint) {
    EditText input = new EditText(this);
    input.setHint(hint);
    fields.addView(input);
    return input;
  }

  private void choosePickupDay(String bookId) {
    long dayMillis = 86400000L;
    long today = Math.floorDiv(System.currentTimeMillis() + 7 * 3600000L, dayMillis) * dayMillis;
    long lastDay = today + 7 * dayMillis;
    CalendarConstraints constraints = new CalendarConstraints.Builder()
        .setStart(today)
        .setEnd(lastDay)
        .setValidator(CompositeDateValidator.allOf(java.util.Arrays.asList(
            DateValidatorPointForward.from(today), DateValidatorPointBackward.before(lastDay + dayMillis))))
        .build();
    MaterialDatePicker<Long> picker = MaterialDatePicker.Builder.datePicker()
        .setTitleText("Chọn ngày đến nhận sách")
        .setSelection(today)
        .setCalendarConstraints(constraints)
        .build();
    picker.addOnPositiveButtonClickListener(selection -> {
      Map<String, Object> data = new HashMap<>();
      data.put("bookId", bookId);
      data.put("pickupDay", Math.floorDiv(selection, dayMillis));
      confirmCommand("reserve", data);
    });
    picker.show(getSupportFragmentManager(), "pickup_day");
  }

  private void loanCommand(String command, String loanId) {
    Map<String, Object> data = new HashMap<>();
    data.put("loanId", loanId);
    confirmCommand(command, data);
  }

  private void confirmCommand(String command, Map<String, Object> data) {
    new MaterialAlertDialogBuilder(this)
        .setTitle("Xác nhận thao tác trực tuyến")
        .setMessage("Thao tác sẽ cập nhật dữ liệu chung của thư viện.")
        .setNegativeButton("Hủy", null)
        .setPositiveButton("Xác nhận", (d, w) -> viewModel.command(command, data))
        .show();
  }

  private void showCover(String url) {
    android.widget.ImageView image = new android.widget.ImageView(this);
    int width = Math.round(100 * getResources().getDisplayMetrics().density);
    int height = Math.round(150 * getResources().getDisplayMetrics().density);
    image.setContentDescription("Bìa sách");
    image.setScaleType(android.widget.ImageView.ScaleType.FIT_CENTER);
    image.setImageResource(R.drawable.ic_book);
    content.addView(image, new LinearLayout.LayoutParams(width, height));
    if (url == null || !url.startsWith("https://")) {
      image.setContentDescription("Chưa có ảnh bìa");
      return;
    }
    new Thread(() -> {
      try {
        java.net.URL address = new java.net.URL(url);
        java.net.HttpURLConnection connection = (java.net.HttpURLConnection) address.openConnection();
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(5000);
        try (java.io.InputStream stream = connection.getInputStream()) {
          android.graphics.BitmapFactory.Options options = new android.graphics.BitmapFactory.Options();
          options.inSampleSize = 4;
          android.graphics.Bitmap bitmap = android.graphics.BitmapFactory.decodeStream(stream, null, options);
          runOnUiThread(() -> {
            if (!isDestroyed() && bitmap != null)
              image.setImageBitmap(bitmap);
          });
        } finally {
          connection.disconnect();
        }
      } catch (Exception ignored) {
      }
    }).start();
  }

  private void message(String text) {
    if (!isDestroyed())
      new MaterialAlertDialogBuilder(this).setMessage(text).setPositiveButton("Đóng", null).show();
  }

  private TextView label(String text, int size) {
    TextView v = new TextView(this);
    v.setText(text);
    v.setTextSize(size);
    v.setTextColor(getColor(R.color.ink));
    int spacing = Math.round(8 * getResources().getDisplayMetrics().density);
    v.setPadding(0, spacing, 0, spacing);
    if (size >= 20)
      v.setTypeface(null, android.graphics.Typeface.BOLD);
    content.addView(v);
    return v;
  }

  private void button(String text, Runnable action) {
    MaterialButton b = new MaterialButton(this, null, com.google.android.material.R.attr.materialButtonTonalStyle);
    b.setText(text);
    b.setMinHeight(Math.round(48 * getResources().getDisplayMetrics().density));
    b.setCornerRadius(Math.round(20 * getResources().getDisplayMetrics().density));
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    int margin = Math.round(6 * getResources().getDisplayMetrics().density);
    lp.topMargin = margin;
    lp.bottomMargin = margin;
    b.setLayoutParams(lp);
    b.setOnClickListener(
        v -> {
          if (!busy)
            action.run();
        });
    content.addView(b);
  }

}
