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
    if (activeForm != null && activeForm.isShowing()) activeForm.getButton(-1).setEnabled(!busy);
  }

  void dismiss() {
    if (activeForm != null) activeForm.dismiss();
  }

  void saveState(Bundle out) {
    if (activeForm == null || !activeForm.isShowing() || formFields == null) return;
    Bundle state = new Bundle();
    state.putString("type", formType);
    state.putString("book_id", formBookId);
    String[] values = new String[formFields.length];
    for (int i = 0; i < formFields.length; i++) values[i] = formFields[i].getText().toString();
    state.putStringArray("values", values);
    out.putBundle("active_form", state);
  }

  void editBook(Book existing) {
    LinearLayout form = form();
    EditText title = field(form, "Tên sách", existing == null ? "" : existing.title, false),
        author = field(form, "Tác giả", existing == null ? "" : existing.author, false),
        categoryInput =
            field(form, "Thể loại", existing == null ? "Văn học" : existing.category, false),
        isbn = field(form, "ISBN-13", existing == null ? "" : existing.isbn, true),
        shelf = field(form, "Vị trí kệ", existing == null ? "" : existing.shelf, false),
        copies =
            field(
                form,
                "Số bản (từ 1 đến 999)",
                existing == null ? "1" : String.valueOf(existing.copies),
                true),
        description = field(form, "Mô tả", existing == null ? "" : existing.description, false),
        coverUrl = field(form, "Đường dẫn ảnh bìa HTTPS", existing == null ? "" : existing.coverUrl, false),
        pageCount = field(form, "Số trang", existing == null || existing.pageCount == 0
            ? "" : String.valueOf(existing.pageCount), true);
    androidx.appcompat.app.AlertDialog d =
        new MaterialAlertDialogBuilder(context)
            .setTitle(existing == null ? "Thêm đầu sách" : "Sửa đầu sách")
            .setView(scrollForm(form))
            .setNegativeButton("Hủy", null)
            .setPositiveButton("Lưu", null)
            .create();
    d.setOnShowListener(
        v ->
            d.getButton(-1)
                .setOnClickListener(
                    w -> {
                      try {
                        Book b =
                            new Book(
                                existing == null ? UUID.randomUUID().toString() : existing.id,
                                value(title),
                                value(author),
                                value(categoryInput),
                                value(isbn),
                                value(shelf),
                                value(description),
                                Integer.parseInt(value(copies)),
                                existing == null ? 0xFF20695C : existing.color);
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
        new EditText[] {title, author, categoryInput, isbn, shelf, copies, description, coverUrl, pageCount});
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
    if (pendingForm == null || library == null) return;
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
        if (book == null) return;
      }
      editBook(book);
    }
    String[] values = form.getStringArray("values");
    if (values != null && formFields != null && values.length == formFields.length) {
      for (int i = 0; i < values.length; i++) formFields[i].setText(values[i]);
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
    TextInputLayout wrap = new TextInputLayout(context, null, com.google.android.material.R.attr.textInputOutlinedStyle);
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
