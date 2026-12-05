package com.example.smartlibandbookhub;

import android.view.View;
import android.widget.TextView;
import com.example.smartlibandbookhub.domain.Library;
import com.example.smartlibandbookhub.domain.Library.Book;
import com.example.smartlibandbookhub.domain.Library.Loan;
import com.example.smartlibandbookhub.domain.Library.Role;
import com.example.smartlibandbookhub.domain.Library.Status;
import com.google.android.material.button.MaterialButton;

final class LoanRowBinder {
  interface Confirmation {
    void confirm(String message, Runnable action);
  }

  private final Library library;
  private final Role role;
  private final LibraryViewModel viewModel;
  private final Confirmation confirmation;

  LoanRowBinder(Library library, Role role, LibraryViewModel viewModel, Confirmation confirmation) {
    this.library = library;
    this.role = role;
    this.viewModel = viewModel;
    this.confirmation = confirmation;
  }

  void bindLoan(View row, Loan loan, boolean desk) {
    Book book = library.book(loan.bookId);
    long today = LibraryFormat.today();
    ((TextView) row.findViewById(R.id.loan_status)).setText(status(loan, today));
    ((TextView) row.findViewById(R.id.loan_title)).setText(book.title);
    String reader = Library.READER_ID.equals(loan.readerId) ? "Bạn" : loan.readerId;
    ((TextView) row.findViewById(R.id.loan_reader))
        .setText("Phiếu #" + loan.id.substring(0, Math.min(loan.id.length(), 8)) + ", " + reader);
    ((TextView) row.findViewById(R.id.loan_date))
        .setText(loan.status == Status.BORROWED || loan.status == Status.RETURNED
            ? "Hạn trả: " + LibraryFormat.date(loan.dueDay) + "\nSố lần gia hạn: " + loan.renewals + " lần"
            : (loan.status == Status.WAITING ? "Ngày dự kiến nhận: " : "Ngày hẹn nhận: ")
                + LibraryFormat.date(loan.pickupDay) + "\nVị trí: " + LibraryFormat.displayText(book.shelf));
    TextView returned = row.findViewById(R.id.loan_return);
    returned.setVisibility(loan.status == Status.RETURNED ? View.VISIBLE : View.GONE);
    returned.setText(loan.status == Status.RETURNED ? "Đã trả: " + LibraryFormat.date(loan.returnDay) : "");
    long fine = library.fine(loan, today);
    TextView fineView = row.findViewById(R.id.loan_fine);
    fineView.setVisibility(fine > 0 ? View.VISIBLE : View.GONE);
    fineView.setText(fine > 0 ? "Phí quá hạn "
        + (loan.status == Status.RETURNED ? "ghi nhận: " : "tạm tính: ") + LibraryFormat.money(fine) : "");
    MaterialButton action = row.findViewById(R.id.loan_action);
    action.setVisibility(View.VISIBLE);
    if (desk && loan.status == Status.RESERVED && loan.pickupDay >= today) {
      action.setText("Duyệt phiếu");
      action.setOnClickListener(v -> confirmation.confirm("Duyệt yêu cầu mượn “" + book.title + "”?",
          () -> viewModel.approve(role, loan.id, LibraryFormat.today())));
    } else if (desk && loan.status == Status.APPROVED && loan.pickupDay == today) {
      action.setText("Xác nhận bàn giao");
      action.setOnClickListener(v -> confirmation.confirm("Bàn giao “" + book.title + "” cho độc giả?",
          () -> viewModel.checkout(role, loan.id, LibraryFormat.today())));
    } else if (desk && loan.status == Status.BORROWED) {
      action.setText("Xác nhận trả sách");
      action.setOnClickListener(v -> confirmation.confirm("Đã nhận lại “" + book.title
          + "”? Phí quá hạn được ghi nhận, chưa phải thanh toán.",
          () -> viewModel.returnBook(role, loan.id, LibraryFormat.today())));
    } else if (!desk && role == Role.READER && loan.status == Status.BORROWED) {
      action.setText("Gia hạn thêm " + library.renewalDays + " ngày");
      action.setOnClickListener(v -> confirmation.confirm("Gia hạn “" + book.title + "”?",
          () -> viewModel.renew(role, loan.id, LibraryFormat.today())));
    } else if (!desk && role == Role.READER
        && (loan.status == Status.RESERVED || loan.status == Status.WAITING)) {
      action.setText("Hủy yêu cầu");
      action.setOnClickListener(v -> confirmation.confirm("Hủy yêu cầu “" + book.title + "”?",
          () -> viewModel.cancel(role, loan.id, LibraryFormat.today())));
    } else {
      action.setVisibility(View.GONE);
      action.setOnClickListener(null);
    }
  }

  static String status(Loan l, long today) {
    switch (l.status) {
      case RESERVED:
        return l.pickupDay < today ? "QUÁ NGÀY NHẬN" : "CHỜ DUYỆT";
      case APPROVED:
        return l.pickupDay < today ? "QUÁ NGÀY NHẬN"
            : l.pickupDay == today ? "SẴN SÀNG NHẬN" : "ĐÃ DUYỆT";
      case WAITING:
        return "ĐANG CHỜ CÓ SÁCH";
      case BORROWED:
        if (l.dueDay < today)
          return "QUÁ HẠN " + (today - l.dueDay) + " NGÀY";
        if (l.dueDay == today)
          return "ĐẾN HẠN HÔM NAY";
        if (l.dueDay - today <= 3)
          return "CÒN " + (l.dueDay - today) + " NGÀY";
        return "ĐANG MƯỢN";
      case RETURNED:
        return "ĐÃ TRẢ";
      case CANCELLED:
        return "ĐÃ HỦY";
      default:
        return "HẾT HẠN NHẬN";
    }
  }
}
