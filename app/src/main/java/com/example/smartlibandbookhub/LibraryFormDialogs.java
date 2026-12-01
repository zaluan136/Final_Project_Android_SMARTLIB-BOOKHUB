package com.example.smartlibandbookhub;

import static com.example.smartlibandbookhub.LibraryFormat.today;

import android.content.Context;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;
import androidx.appcompat.app.AlertDialog;
import com.example.smartlibandbookhub.domain.Library;
import com.example.smartlibandbookhub.domain.Library.Book;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import java.util.UUID;

final class LibraryFormDialogs {
  private final Context context;
  private final LibraryViewModel viewModel;
  private AlertDialog activeForm;
  private EditText[] formFields;
  private String formType;
  private String formBookId;
  private Bundle pendingForm;

  LibraryFormDialogs(Context context, LibraryViewModel viewModel, Bundle saved) {
    this.context = context;
    this.viewModel = viewModel;
    pendingForm = saved == null ? null : saved.getBundle("active_form");
  }

  void setBusy(boolean busy) {
    if (activeForm != null && activeForm.isShowing())
      activeForm.getButton(-1).setEnabled(!busy);
  }

  void dismiss() {
    if (activeForm != null)
      activeForm.dismiss();
  }

  void saveState(Bundle out) {
    if (activeForm == null || !activeForm.isShowing() || formFields == null)
      return;
    Bundle state = new Bundle();
    state.putString("type", formType);
    state.putString("book_id", formBookId);
    String[] values = new String[formFields.length];
    for (int i = 0; i < formFields.length; i++)
      values[i] = formFields[i].getText().toString();
    state.putStringArray("values", values);
    out.putBundle("active_form", state);
  }

  void editBook(Book existing) {
    LinearLayout form = form();
    EditText search = field(form, "Tìm tên sách hoặc ISBN", "", false);
    com.google.android.material.button.MaterialButton lookup = new com.google.android.material.button.MaterialButton(
        context);
    lookup.setText("Tìm thông tin sách");
    form.addView(lookup);
    EditText title = field(form, "Tên sách", existing == null ? "" : existing.title, false),
        author = field(form, "Tác giả", existing == null ? "" : existing.author, false),
        categoryInput = field(form, "Thể loại", existing == null ? "" : existing.category, false),
        isbn = field(form, "ISBN-13", existing == null ? "" : existing.isbn, true),
        shelf = field(form, "Vị trí kệ", existing == null ? "" : existing.shelf, false),
        copies = field(
            form,
            "Số bản (từ 1 đến 999)",
            existing == null ? "1" : String.valueOf(existing.copies),
            true),
        description = field(form, "Mô tả", existing == null ? "" : existing.description, false),
        coverUrl = field(form, "Đường dẫn ảnh bìa HTTPS", existing == null ? "" : existing.coverUrl, false),
        pageCount = field(form, "Số trang", existing == null || existing.pageCount == 0
            ? ""
            : String.valueOf(existing.pageCount), true),
        publisher = field(form, "Nhà xuất bản", existing == null ? "" : existing.publisher, false),
        publishedDate = field(form, "Ngày xuất bản", existing == null ? "" : existing.publishedDate, false),
        language = field(form, "Ngôn ngữ", existing == null ? "" : existing.language, false);
    isbn.setInputType(InputType.TYPE_CLASS_TEXT);
    lookup.setOnClickListener(v -> {
      String term = value(search);
      if (term.isEmpty()) {
        search.setError("Nhập tên sách hoặc ISBN.");
        return;
      }
      lookup.setEnabled(false);
      BookMetadataSearch.search(term, (results, error) -> {
        lookup.setEnabled(true);
        if (!form.isAttachedToWindow() || activeForm == null || !activeForm.isShowing())
          return;
        if (error != null || results.isEmpty()) {
          new MaterialAlertDialogBuilder(context).setMessage(error != null
              ? "Không tải được thông tin sách. Kiểm tra kết nối hoặc nhập thủ công."
              : "Không tìm thấy sách. Thử từ khóa khác hoặc nhập thủ công.")
              .setPositiveButton("Đóng", null).show();
          return;
        }
        String[] labels = new String[results.size()];
        for (int i = 0; i < results.size(); i++)
          labels[i] = results.get(i).label();
        new MaterialAlertDialogBuilder(context).setTitle("Chọn ấn bản")
            .setItems(labels, (dialog, which) -> {
              BookMetadataSearch.Result result = results.get(which);
              title.setText(result.title);
              author.setText(result.authors);
              isbn.setText(result.isbn);
              categoryInput.setText(result.category);
              coverUrl.setText(result.coverUrl);
              description.setText(result.description);
              pageCount.setText(result.pages > 0 ? String.valueOf(result.pages) : "");
              publisher.setText(result.publisher);
              publishedDate.setText(result.publishedDate);
              language.setText(result.language);
            }).setNegativeButton("Hủy", null).show();
      });
    });
    androidx.appcompat.app.AlertDialog d = new MaterialAlertDialogBuilder(context)
        .setTitle(existing == null ? "Thêm đầu sách" : "Sửa đầu sách")
        .setView(scrollForm(form))
        .setNegativeButton("Hủy", null)
        .setPositiveButton("Lưu", null)
        .create();
    d.setOnShowListener(
        v -> d.getButton(-1)
            .setOnClickListener(
                w -> {
                  try {
                    if (value(title).isEmpty()) {
                      title.setError("Nhập tên sách.");
                      return;
                    }
                    if (value(author).isEmpty()) {
                      author.setError("Nhập tác giả.");
                      return;
                    }
                    int count = Integer.parseInt(value(copies));
                    if (count < 1 || count > 999) {
                      copies.setError("Số bản phải từ 1 đến 999.");
                      return;
                    }
                    Book b = new Book(
                        existing == null ? UUID.randomUUID().toString() : existing.id,
                        value(title),
                        value(author),
                        value(categoryInput),
                        value(isbn),
                        value(shelf),
                        value(description),
                        count,
                        existing == null ? 0xFF20695C : existing.color);
                    b.publisher = value(publisher);
                    b.publishedDate = value(publishedDate);
                    b.language = value(language);
                    b.coverUrl = value(coverUrl);
                    if (!b.coverUrl.isEmpty() && !b.coverUrl.startsWith("https://")) {
                      coverUrl.setError("Đường dẫn ảnh phải bắt đầu bằng https://.");
                      return;
                    }
                    try {
                      b.pageCount = value(pageCount).isEmpty() ? 0 : Integer.parseInt(value(pageCount));
                    } catch (NumberFormatException e) {
                      pageCount.setError("Nhập số trang hợp lệ.");
                      return;
                    }
                    if (b.pageCount < 0 || b.pageCount > 100000) {
                      pageCount.setError("Số trang phải từ 0 đến 100.000.");
                      return;
                    }
                    activeForm = d;
                    viewModel.saveBook(viewModel.getState().getValue().role, b, today());
                  } catch (NumberFormatException e) {
                    copies.setError("Nhập số nguyên từ 1 đến 999.");
                  }
                }));
    d.show();
    trackForm(d, "book", existing == null ? null : existing.id,
        new EditText[] { title, author, categoryInput, isbn, shelf, copies, description, coverUrl, pageCount,
            publisher, publishedDate, language, search });
  }

  private void trackForm(androidx.appcompat.app.AlertDialog dialog, String type,
      String bookId, EditText[] fields) {
    activeForm = dialog;
    formType = type;
    formBookId = bookId;
    formFields = fields;
    dialog.getButton(-1).setEnabled(!viewModel.getState().getValue().loading);
    dialog.setOnDismissListener(d -> {
      if (activeForm == dialog) {
        activeForm = null;
        formFields = null;
      }
    });
  }

  void restoreForm() {
    Library library = viewModel.getState().getValue().library;
    if (pendingForm == null || library == null)
      return;
    Bundle form = pendingForm;
    pendingForm = null;
    if ("book".equals(form.getString("type"))) {
      String id = form.getString("book_id");
      Book book = null;
      if (id != null) {
        for (Book candidate : library.books) {
          if (id.equals(candidate.id)) {
            book = candidate;
            break;
          }
        }
        if (book == null)
          return;
      }
      editBook(book);
    }
    String[] values = form.getStringArray("values");
    if (values != null && formFields != null && values.length == formFields.length) {
      for (int i = 0; i < values.length; i++)
        formFields[i].setText(values[i]);
    }
  }

  private LinearLayout column() {
    LinearLayout v = new LinearLayout(context);
    v.setOrientation(LinearLayout.VERTICAL);
    v.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
    return v;
  }

  private LinearLayout form() {
    LinearLayout f = column();
    f.setPadding(dp(24), dp(8), dp(24), dp(8));
    return f;
  }

  private View scrollForm(LinearLayout form) {
    android.widget.ScrollView s = new android.widget.ScrollView(context);
    s.addView(form);
    return s;
  }

  private EditText field(LinearLayout parent, String label, String initial, boolean numeric) {
    TextInputLayout wrap = new TextInputLayout(context, null,
        com.google.android.material.R.attr.textInputOutlinedStyle);
    wrap.setHint(label);
    wrap.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
    int r = dp(16);
    wrap.setBoxCornerRadii(r, r, r, r);
    LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
    lp.topMargin = dp(6);
    lp.bottomMargin = dp(6);
    wrap.setLayoutParams(lp);
    TextInputEditText input = new TextInputEditText(context);
    input.setText(initial);
    input.setInputType(
        numeric
            ? InputType.TYPE_CLASS_NUMBER
            : InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
    input.setMaxLines(4);
    wrap.addView(input);
    parent.addView(wrap);
    return input;
  }

  private String value(EditText e) {
    return e.getText().toString().trim();
  }

  private int dp(int n) {
    return Math.round(n * context.getResources().getDisplayMetrics().density);
  }
}
