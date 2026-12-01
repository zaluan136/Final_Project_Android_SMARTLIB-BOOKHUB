package com.example.smartlibandbookhub;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import com.example.smartlibandbookhub.domain.Library;
import com.example.smartlibandbookhub.domain.Library.Book;
import com.example.smartlibandbookhub.domain.Library.Role;

final class BookDialogs {
  static final int DETAIL_REQUEST = 1024;
  private final Context context;
  private final Library library;
  private final Role role;

  BookDialogs(Context context, Library library, Role role) {
    this.context = context;
    this.library = library;
    this.role = role;
  }

  void showDetails(Book book) {
    Intent intent = new Intent(context, BookDetailsActivity.class);
    intent.putExtra("id", book.id);
    intent.putExtra("title", book.title);
    intent.putExtra("author", book.author);
    intent.putExtra("category", book.category);
    intent.putExtra("isbn", book.isbn);
    intent.putExtra("shelf", book.shelf);
    intent.putExtra("description", book.description);
    intent.putExtra("coverUrl", book.coverUrl);
    intent.putExtra("publisher", book.publisher);
    intent.putExtra("publishedDate", book.publishedDate);
    intent.putExtra("language", book.language);
    intent.putExtra("pageCount", book.pageCount);
    intent.putExtra("copies", book.copies);
    intent.putExtra("available", library.available(book.id));
    intent.putExtra("loanDays", library.loanDays);
    intent.putExtra("dailyFine", library.dailyFine);
    intent.putExtra("reader", role == Role.READER);
    ((Activity) context).startActivityForResult(intent, DETAIL_REQUEST);
  }
}
