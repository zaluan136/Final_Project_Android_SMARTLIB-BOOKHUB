package com.example.smartlibandbookhub;

import android.app.DatePickerDialog;
import android.content.Context;
import com.example.smartlibandbookhub.domain.Library;
import com.example.smartlibandbookhub.domain.Library.Book;
import com.example.smartlibandbookhub.domain.Library.Role;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import java.util.Calendar;

final class BookDialogs {
  private final Context context;
  private final Library library;
  private final Role role;
  private final LibraryViewModel viewModel;
  private final LoanRowBinder.Confirmation confirmation;

  BookDialogs(Context context, Library library, Role role, LibraryViewModel viewModel,
      LoanRowBinder.Confirmation confirmation) {
    this.context = context;
    this.library = library;
    this.role = role;
    this.viewModel = viewModel;
    this.confirmation = confirmation;
  }

  void showDetails(Book b) {
    android.view.View details = android.view.LayoutInflater.from(context)
        .inflate(R.layout.dialog_book_details, null);
    ((android.widget.TextView) details.findViewById(R.id.detail_cover)).setText(b.title);
    BookCoverLoader.load(details.findViewById(R.id.detail_cover_image), b.coverUrl);
    ((android.widget.TextView) details.findViewById(R.id.detail_title)).setText(b.title);
    ((android.widget.TextView) details.findViewById(R.id.detail_author)).setText(LibraryFormat.displayText(b.author));
    ((android.widget.TextView) details.findViewById(R.id.detail_category)).setText(b.category);
    ((android.widget.TextView) details.findViewById(R.id.detail_description)).setText(
        b.description.trim().isEmpty() ? context.getString(R.string.book_description_empty) : b.description);
    details.findViewById(R.id.detail_publishing_section).setVisibility(android.view.View.VISIBLE);
    ((android.widget.TextView) details.findViewById(R.id.detail_publishing)).setText(
        context.getString(R.string.book_publishing_info,
            LibraryFormat.displayText(b.publisher), LibraryFormat.displayText(b.publishedDate),
            LibraryFormat.displayText(b.language), b.pageCount > 0
                ? String.valueOf(b.pageCount) : context.getString(R.string.metadata_missing)));
    int available = library.available(b.id);
    ((android.widget.TextView) details.findViewById(R.id.detail_availability)).setText(
        available > 0 ? context.getString(R.string.book_availability, available, b.copies)
            : context.getString(R.string.book_unavailable));
    ((android.widget.TextView) details.findViewById(R.id.detail_info)).setText(
        context.getString(R.string.book_detail_info, LibraryFormat.displayText(b.shelf), LibraryFormat.displayText(b.isbn), library.loanDays,
            LibraryFormat.money(library.dailyFine)));
    MaterialAlertDialogBuilder dialog =
        new MaterialAlertDialogBuilder(context)
            .setView(details)
            .setNegativeButton("Đóng", null);
    dialog.setPositiveButton(R.string.reserve_book, (d, w) -> pickup(b));
    androidx.appcompat.app.AlertDialog shown = dialog.create();
    shown.setOnShowListener(ignored -> {
      android.widget.Button action = shown.getButton(android.content.DialogInterface.BUTTON_POSITIVE);
      action.setEnabled(role == Role.READER && available > 0);
      android.widget.TextView reason = details.findViewById(R.id.detail_reservation_reason);
      if (role != Role.READER) {
        reason.setText(R.string.reserve_reader_only);
        reason.setVisibility(android.view.View.VISIBLE);
      } else if (available <= 0) {
        reason.setText(R.string.reserve_out_of_stock);
        reason.setVisibility(android.view.View.VISIBLE);
      }
      if (action.isEnabled() && action instanceof com.google.android.material.button.MaterialButton) {
        com.google.android.material.button.MaterialButton primary =
            (com.google.android.material.button.MaterialButton) action;
        primary.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
            com.google.android.material.color.MaterialColors.getColor(primary,
                androidx.appcompat.R.attr.colorPrimary)));
        primary.setTextColor(com.google.android.material.color.MaterialColors.getColor(primary,
            com.google.android.material.R.attr.colorOnPrimary));
      }
    });
    shown.show();
  }

  private void pickup(Book b) {
    Calendar now = Calendar.getInstance();
    DatePickerDialog picker =
        new DatePickerDialog(
            context,
            (view, y, m, d) -> {
              long day = LibraryFormat.epochDay(y, m, d);
              confirmation.confirm(
                  "Đặt “"
                      + b.title
                      + "” vào "
                      + LibraryFormat.date(day)
                      + "?\n\n"
                      + "Nhận trong ngày hẹn. Phiếu hết hạn khi qua ngày hẹn.",
                  () ->
                      viewModel.reserve(role, b.id, day, LibraryFormat.today()));
            },
            now.get(Calendar.YEAR),
            now.get(Calendar.MONTH),
            now.get(Calendar.DAY_OF_MONTH));
    Calendar min = (Calendar) now.clone();
    min.set(Calendar.HOUR_OF_DAY, 0);
    min.set(Calendar.MINUTE, 0);
    min.set(Calendar.SECOND, 0);
    min.set(Calendar.MILLISECOND, 0);
    picker.getDatePicker().setMinDate(min.getTimeInMillis());
    min.add(Calendar.DAY_OF_MONTH, 7);
    picker.getDatePicker().setMaxDate(min.getTimeInMillis());
    picker.show();
  }

}
