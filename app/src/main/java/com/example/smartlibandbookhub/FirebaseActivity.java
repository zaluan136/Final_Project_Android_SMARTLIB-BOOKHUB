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
    button("Quét mã sách", () -> scanBook(state.books, state.role));
    button("Thẻ thư viện của tôi", () -> showLibraryCard(state.loans));
    if (state.role.equals("admin") || state.role.equals("librarian"))
      button("Quét thẻ để xử lý mượn trả", () -> scanReader(state));
    if ("reader".equals(state.role)) {
      showLoanAlerts(state.loans);
      showRecommendations(state);
    }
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
      button("Xem vị trí: " + book.title, () -> showShelfMap(book, state.books));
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
      if (loan.createdAt != null)
        label(
            "Ngày đặt: "
                + new java.text.SimpleDateFormat("dd/MM/yyyy", new java.util.Locale("vi", "VN")).format(loan.createdAt),
            14);
      if (loan.approvedDay != null && loan.approvedDay > 0)
        label("Ngày duyệt: " + LibraryFormat.date(loan.approvedDay), 14);
      if (loan.checkoutDay != null && loan.checkoutDay > 0)
        label("Ngày nhận sách: " + LibraryFormat.date(loan.checkoutDay), 14);
      if (loan.pickupDay != null && loan.pickupDay > 0)
        label("Ngày hẹn nhận: " + LibraryFormat.date(loan.pickupDay), 14);
      if (loan.returnDay != null && loan.returnDay > 0)
        label("Ngày trả: " + LibraryFormat.date(loan.returnDay), 14);
      Long due = loan.dueDay;
      if (due != null && due > 0) {
        label("Hạn trả: " + LibraryFormat.date(due), 14);
        if ("BORROWED".equals(status)) {
          long today = Math.floorDiv(System.currentTimeMillis() + 7 * 3600000L, 86400000L);
          long remaining = due - today;
          if (remaining < 0)
            label("Đã quá hạn " + (-remaining) + " ngày", 14);
          else if (remaining == 0)
            label("Đến hạn trả hôm nay", 14);
          else if (remaining <= 3)
            label("Còn " + remaining + " ngày đến hạn trả", 14);
        }
      }
      if ("BORROWED".equals(status)) {
        button(staff ? "Xác nhận trả sách" : "Gia hạn",
            () -> loanCommand(staff ? "return" : "renew", loan.id));
      }
      if ("RESERVED".equals(status)) {
        button(staff ? "Duyệt yêu cầu" : "Hủy yêu cầu",
            () -> loanCommand(staff ? "approve" : "cancel", loan.id));
      }
      if (staff && "APPROVED".equals(status))
        button("Xác nhận bàn giao", () -> loanCommand("checkout", loan.id));
    }
  }

  private void showLoanAlerts(java.util.List<OnlineLoan> loans) {
    long today = Math.floorDiv(System.currentTimeMillis() + 7 * 3600000L, 86400000L);
    java.util.List<String> alerts = new java.util.ArrayList<>();
    for (OnlineLoan loan : loans) {
      if ("APPROVED".equals(loan.status) && loan.pickupDay != null && loan.pickupDay >= today) {
        alerts.add(loan.title + ": đã duyệt, nhận ngày " + LibraryFormat.date(loan.pickupDay));
      } else if ("BORROWED".equals(loan.status) && loan.dueDay != null && loan.dueDay > 0) {
        long remaining = loan.dueDay - today;
        if (remaining < 0)
          alerts.add(loan.title + ": quá hạn " + (-remaining) + " ngày");
        else if (remaining == 0)
          alerts.add(loan.title + ": đến hạn trả hôm nay");
        else if (remaining <= 3)
          alerts.add(loan.title + ": còn " + remaining + " ngày đến hạn trả");
      }
    }
    if (!alerts.isEmpty()) {
      label("Thông báo mượn sách", 22);
      for (String alert : alerts)
        label(alert, 15);
    }
  }

  private void showShelfMap(OnlineBook selected, java.util.List<OnlineBook> books) {
    String shelf = selected.shelf == null ? "" : selected.shelf.trim();
    if (shelf.isEmpty()) {
      message("Sách chưa được gán vị trí kệ.");
      return;
    }
    java.util.Set<String> names = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    for (OnlineBook book : books)
      if (book.shelf != null && !book.shelf.trim().isEmpty())
        names.add(book.shelf.trim());
    LinearLayout layout = new LinearLayout(this);
    layout.setOrientation(LinearLayout.VERTICAL);
    int padding = Math.round(16 * getResources().getDisplayMetrics().density);
    layout.setPadding(padding, padding, padding, padding);
    TextView notice = new TextView(this);
    notice.setText("Sơ đồ minh họa theo danh sách kệ, không phản ánh vị trí thực tế.\nKệ của sách: " + shelf);
    layout.addView(notice);
    android.widget.GridLayout grid = new android.widget.GridLayout(this);
    grid.setColumnCount(2);
    for (String name : names) {
      TextView tile = new TextView(this);
      tile.setText(name.equalsIgnoreCase(shelf) ? "● " + name : name);
      tile.setGravity(android.view.Gravity.CENTER);
      tile.setPadding(padding, padding, padding, padding);
      tile.setBackgroundColor(name.equalsIgnoreCase(shelf) ? 0xffb8efdc : 0xffe6ebe7);
      tile.setTextColor(android.graphics.Color.BLACK);
      android.widget.GridLayout.LayoutParams params = new android.widget.GridLayout.LayoutParams();
      params.width = Math.round(130 * getResources().getDisplayMetrics().density);
      params.setMargins(4, 4, 4, 4);
      grid.addView(tile, params);
    }
    layout.addView(grid);
    android.widget.ScrollView scroll = new android.widget.ScrollView(this);
    scroll.addView(layout);
    new MaterialAlertDialogBuilder(this).setTitle("Vị trí sách")
        .setView(scroll).setPositiveButton("Đóng", null).show();
  }

  private void scanBook(java.util.List<OnlineBook> books, String role) {
    com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(this)
        .startScan()
        .addOnSuccessListener(barcode -> {
          String value = barcode.getRawValue();
          if (value == null) {
            message("Không đọc được mã sách.");
            return;
          }
          java.util.List<OnlineBook> matches = new java.util.ArrayList<>();
          for (OnlineBook book : books) {
            if (value.equals(book.id) || (book.isbn != null && !book.isbn.trim().isEmpty()
                && value.replace("-", "").equals(book.isbn.trim().replace("-", ""))))
              matches.add(book);
          }
          if (matches.isEmpty()) {
            message("Không tìm thấy sách có mã này trong danh mục.");
            return;
          }
          String[] names = new String[matches.size()];
          for (int i = 0; i < matches.size(); i++)
            names[i] = matches.get(i).title;
          new MaterialAlertDialogBuilder(this).setTitle("Sách tìm được")
              .setItems(names, (dialog, index) -> {
                OnlineBook book = matches.get(index);
                MaterialAlertDialogBuilder details = new MaterialAlertDialogBuilder(this)
                    .setTitle(book.title)
                    .setMessage("Tác giả: " + LibraryFormat.displayText(book.author)
                        + "\nVị trí: " + LibraryFormat.displayText(book.shelf)
                        + "\nSố bản có sẵn: " + book.available)
                    .setNegativeButton("Đóng", null);
                if ("reader".equals(role))
                  details.setPositiveButton("Đặt lịch", (d, w) -> choosePickupDay(book.id));
                details.show();
              }).setNegativeButton("Đóng", null).show();
        })
        .addOnFailureListener(e -> message("Không thể mở trình quét. Kiểm tra Google Play services và thử lại."));
  }

  private void scanReader(FirebaseViewModel.State state) {
    com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(this).startScan()
        .addOnSuccessListener(card -> {
          String value = card.getRawValue();
          if (value == null || !value.startsWith("smartlib:reader:")) {
            message("Đây không phải thẻ độc giả SmartLib.");
            return;
          }
          String readerId = value.substring("smartlib:reader:".length());
          com.google.mlkit.vision.codescanner.GmsBarcodeScanning.getClient(this).startScan()
              .addOnSuccessListener(code -> {
                String bookCode = code.getRawValue();
                java.util.Set<String> bookIds = new java.util.HashSet<>();
                if (bookCode != null) {
                  for (OnlineBook book : state.books)
                    if (bookCode.equals(book.id) || (book.isbn != null && !book.isbn.trim().isEmpty()
                        && bookCode.replace("-", "").equals(book.isbn.trim().replace("-", ""))))
                      bookIds.add(book.id);
                }
                java.util.List<OnlineLoan> matches = new java.util.ArrayList<>();
                for (OnlineLoan loan : state.loans)
                  if (readerId.equals(loan.readerId) && bookIds.contains(loan.bookId)
                      && ("APPROVED".equals(loan.status) || "BORROWED".equals(loan.status)))
                    matches.add(loan);
                if (matches.isEmpty()) {
                  message("Không tìm thấy phiếu đang xử lý cho thẻ và sách này trong 100 phiếu đã tải.");
                  return;
                }
                String[] choices = new String[matches.size()];
                for (int i = 0; i < matches.size(); i++)
                  choices[i] = matches.get(i).title + " - " + loanStatusLabel(matches.get(i).status);
                new MaterialAlertDialogBuilder(this).setTitle("Chọn phiếu")
                    .setItems(choices, (dialog, index) -> {
                      OnlineLoan loan = matches.get(index);
                      loanCommand("APPROVED".equals(loan.status) ? "checkout" : "return", loan.id);
                    }).setNegativeButton("Hủy", null).show();
              }).addOnFailureListener(e -> message("Không thể quét mã sách."));
        }).addOnFailureListener(e -> message("Không thể quét thẻ độc giả."));
  }

  private void showRecommendations(FirebaseViewModel.State state) {
    java.util.Set<String> categories = new java.util.HashSet<>();
    java.util.Set<String> readIds = new java.util.HashSet<>();
    for (OnlineLoan loan : state.loans)
      if (loan.bookId != null)
        readIds.add(loan.bookId);
    for (OnlineBook book : state.books)
      if (readIds.contains(book.id) && book.category != null && !book.category.trim().isEmpty())
        categories.add(book.category.trim().toLowerCase(java.util.Locale.ROOT));
    java.util.List<OnlineBook> suggestions = new java.util.ArrayList<>();
    for (OnlineBook book : state.books)
      if (!readIds.contains(book.id) && book.category != null
          && categories.contains(book.category.trim().toLowerCase(java.util.Locale.ROOT)))
        suggestions.add(book);
    if (!suggestions.isEmpty()) {
      label("Gợi ý theo thể loại đã mượn", 22);
      for (int i = 0; i < Math.min(3, suggestions.size()); i++) {
        OnlineBook book = suggestions.get(i);
        button(book.title + " - " + book.category, () -> choosePickupDay(book.id));
      }
    }
  }

  private void showLibraryCard(java.util.List<OnlineLoan> loans) {
    com.google.firebase.auth.FirebaseUser user = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser();
    if (user == null) {
      message("Vui lòng đăng nhập lại.");
      return;
    }
    try {
      String value = "smartlib:reader:" + user.getUid();
      com.google.zxing.common.BitMatrix matrix = new com.google.zxing.MultiFormatWriter()
          .encode(value, com.google.zxing.BarcodeFormat.QR_CODE, 600, 600);
      android.graphics.Bitmap bitmap = android.graphics.Bitmap.createBitmap(600, 600,
          android.graphics.Bitmap.Config.RGB_565);
      for (int y = 0; y < 600; y++)
        for (int x = 0; x < 600; x++)
          bitmap.setPixel(x, y, matrix.get(x, y) ? android.graphics.Color.BLACK : android.graphics.Color.WHITE);
      android.widget.ImageView image = new android.widget.ImageView(this);
      image.setImageBitmap(bitmap);
      image.setContentDescription("Mã thẻ thư viện");
      image.setAdjustViewBounds(true);
      int count = 0;
      Long nearest = null;
      for (OnlineLoan loan : loans) {
        if ("BORROWED".equals(loan.status)) {
          count++;
          if (loan.dueDay != null && loan.dueDay > 0 && (nearest == null || loan.dueDay < nearest))
            nearest = loan.dueDay;
        }
      }
      String summary = user.getEmail() + "\nĐang mượn: " + count
          + "\nHạn trả gần nhất: " + (nearest == null ? "Chưa có" : LibraryFormat.date(nearest));
      new MaterialAlertDialogBuilder(this).setTitle("Thẻ thư viện")
          .setMessage(summary).setView(image).setPositiveButton("Đóng", null).show();
    } catch (com.google.zxing.WriterException e) {
      message("Không thể tạo mã thẻ thư viện.");
    }
  }

  private String loanStatusLabel(String status) {
    if (status == null)
      return "Không rõ trạng thái";
    switch (status) {
      case "RESERVED":
        return "Đã đặt lịch";
      case "APPROVED":
        return "Đã duyệt";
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
