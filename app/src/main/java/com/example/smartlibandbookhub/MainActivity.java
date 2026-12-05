package com.example.smartlibandbookhub;

import static com.example.smartlibandbookhub.LibraryFormat.today;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.lifecycle.ViewModelProvider;
import com.example.smartlibandbookhub.domain.Library;
import com.example.smartlibandbookhub.LibraryViewModel.SortBy;
import com.example.smartlibandbookhub.data.FirebaseLibrarySource;
import com.example.smartlibandbookhub.domain.Library.*;
import com.google.android.material.navigation.NavigationBarView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import java.util.LinkedHashSet;
import java.util.Set;

public final class MainActivity extends AppCompatActivity {

  private LibraryViewModel viewModel;
  private LibraryFormDialogs formDialogs;
  private Library library;
  private Role role = Role.READER;
  private TextView roleButton;
  private NavigationBarView navigation;
  private View searchBarContainer;
  private EditText searchInput;
  private ImageView searchClear;
  private TextView topTitle;
  private View filterScroll;
  private ChipGroup filterChips;
  private Chip sortChip;
  private Chip availChip;
  private int tab = R.id.nav_explore;
  private String query = "", category = "Tất cả";
  private SortBy sortBy = SortBy.DEFAULT;
  private boolean onlyAvailable = false;
  private boolean busy;
  private boolean refreshing;
  private long loadedDay = Long.MIN_VALUE;
  private static final String[] ROLES = { "Độc giả", "Thủ thư", "Quản trị viên" };

  @Override
  protected void onCreate(Bundle saved) {
    com.google.firebase.auth.FirebaseUser current = com.google.firebase.auth.FirebaseAuth.getInstance()
        .getCurrentUser();
    super.onCreate(current != null && current.isEmailVerified() ? saved : null);
    EdgeToEdge.enable(this);
    if (current == null || !current.isEmailVerified()) {
      showAuthentication();
      return;
    }
    setContentView(R.layout.activity_main);
    viewModel = new ViewModelProvider(this,
        new LibraryViewModelFactory(this, getIntent().getExtras(), getApplication(),
            new FirebaseLibrarySource()))
        .get(LibraryViewModel.class);
    formDialogs = new LibraryFormDialogs(this, viewModel, saved);
    loadedDay = saved == null ? Long.MIN_VALUE : saved.getLong("loaded_day", Long.MIN_VALUE);
    ensureFragment(R.id.explore_container, ExploreFragment.class);
    ensureFragment(R.id.profile_container, ProfileFragment.class);
    ensureFragment(R.id.loans_container, LoansFragment.class);
    ensureFragment(R.id.manage_container, ManageFragment.class);
    ViewCompat.setOnApplyWindowInsetsListener(
        findViewById(R.id.main),
        (v, insets) -> {
          Insets b = insets.getInsets(
              WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
          v.setPadding(b.left, b.top, b.right, b.bottom);
          return WindowInsetsCompat.CONSUMED;
        });
    role = Role.READER;
    com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser().getIdToken(true)
        .addOnSuccessListener(token -> {
          Object claim = token.getClaims().get("role");
          role = "admin".equals(claim) ? Role.ADMIN
              : "librarian".equals(claim) ? Role.LIBRARIAN : Role.READER;
          viewModel.setRole(role);
          roleButton.setText(ROLES[role.ordinal()]);
          render();
        });
    tab = viewModel.getSaved("tab", R.id.nav_explore);
    query = viewModel.getSaved("query", "");
    category = viewModel.getSaved("category", "Tất cả");
    try {
      sortBy = SortBy.valueOf(viewModel.getSaved("sort_by", SortBy.DEFAULT.name()));
    } catch (IllegalArgumentException e) {
      sortBy = SortBy.DEFAULT;
    }
    onlyAvailable = viewModel.getSaved("only_available", false);
    roleButton = findViewById(R.id.role_button);
    navigation = findViewById(R.id.navigation);
    searchBarContainer = findViewById(R.id.search_bar_container);
    searchInput = findViewById(R.id.search_input);
    searchClear = findViewById(R.id.search_clear);
    topTitle = findViewById(R.id.top_title);
    filterScroll = findViewById(R.id.filter_scroll);
    filterChips = findViewById(R.id.filter_chips);
    if (searchInput != null) {
      if (!query.isEmpty())
        searchInput.setText(query);
      if (searchClear != null)
        searchClear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
      searchInput.addTextChangedListener(
          new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            public void onTextChanged(CharSequence s, int start, int before, int count) {
              query = s.toString();
              viewModel.setQuery(query);
              if (searchClear != null) {
                searchClear.setVisibility(query.isEmpty() ? View.GONE : View.VISIBLE);
              }
            }

            public void afterTextChanged(Editable s) {
            }
          });
    }
    if (searchClear != null) {
      searchClear.setOnClickListener(v -> {
        if (searchInput != null)
          searchInput.setText("");
      });
    }
    roleButton.setText(ROLES[role.ordinal()]);
    findViewById(R.id.refresh_button).setOnClickListener(v -> {
      if (!busy) {
        refreshing = true;
        load();
      }
    });
    navigation.setSelectedItemId(tab);
    navigation.setOnItemSelectedListener(
        item -> {
          if (busy)
            return false;
          tab = item.getItemId();
          viewModel.setTab(tab);
          render();
          return true;
        });
    viewModel.getState().observe(this, state -> {
      busy = state.loading;
      findViewById(R.id.refresh_button).setEnabled(!busy);
      if (refreshing && !busy) {
        refreshing = false;
        if (state.error == null)
          notice(getString(R.string.refresh_done));
      }
      findViewById(R.id.loading).setVisibility(busy ? View.VISIBLE : View.GONE);
      formDialogs.setBusy(busy);
      if (library != state.library) {
        library = state.library;
        render();
        formDialogs.restoreForm();
      }
    });
    viewModel.getResult().observe(this, result -> {
      if (result == null)
        return;
      if (result.error == null) {
        viewModel.consumeResult();
        if (result.form)
          formDialogs.dismiss();
        if (result.message != null)
          notice(result.message);
      } else if (!result.form && (result.error instanceof IllegalArgumentException
          || result.error instanceof com.example.smartlibandbookhub.data.OnlineCommandException
              && ((com.example.smartlibandbookhub.data.OnlineCommandException) result.error).preconditionFailed)) {
        viewModel.consumeResult();
        notice(result.error.getMessage());
      } else {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(this);
        if (result.form) {
          builder.setTitle("Chưa thể lưu")
              .setMessage(result.error instanceof IllegalArgumentException
                  || result.error instanceof com.example.smartlibandbookhub.data.OnlineCommandException
                      && ((com.example.smartlibandbookhub.data.OnlineCommandException) result.error).preconditionFailed
                          ? result.error.getMessage()
                          : "Không thể xác nhận thao tác. Kiểm tra kết nối và trạng thái dữ liệu trước khi thử lại.")
              .setPositiveButton("Đã hiểu", (d, w) -> viewModel.consumeResult());
        } else {
          builder.setTitle("Không thể đọc hoặc lưu dữ liệu")
              .setMessage(
                  "Không thể cập nhật dữ liệu. Kiểm tra kết nối, tải lại và kiểm tra trạng thái trước khi thử thao tác lần nữa.")
              .setPositiveButton("Thử lại", (d, w) -> {
                viewModel.consumeResult();
                load();
              })
              .setNegativeButton("Đóng", (d, w) -> viewModel.consumeResult());
        }
        androidx.appcompat.app.AlertDialog dialog = builder.create();
        dialog.setOnCancelListener(d -> viewModel.consumeResult());
        dialog.show();
      }
    });
    if (viewModel.getState().getValue().library == null && !busy)
      load();
  }

  private void showAuthentication() {
    setContentView(R.layout.activity_firebase);
    ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.firebase_root), (view, insets) -> {
      Insets safe = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
      view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
      return WindowInsetsCompat.CONSUMED;
    });
    android.widget.LinearLayout content = findViewById(R.id.firebase_content);
    findViewById(R.id.firebase_back).setVisibility(View.GONE);
    com.google.firebase.auth.FirebaseAuth auth = com.google.firebase.auth.FirebaseAuth.getInstance();
    com.google.firebase.auth.FirebaseUser user = auth.getCurrentUser();
    if (user != null) {
      TextView info = new TextView(this);
      info.setText("Vui lòng xác minh email trước khi tiếp tục.");
      content.addView(info);
      MaterialButton send = new MaterialButton(this);
      send.setText("Gửi email xác minh");
      send.setOnClickListener(v -> user.sendEmailVerification().addOnCompleteListener(
          t -> authMessage(t.isSuccessful() ? "Đã gửi email xác minh." : "Không gửi được email xác minh.")));
      content.addView(send);
      MaterialButton check = new MaterialButton(this);
      check.setText("Tôi đã xác minh");
      check.setOnClickListener(v -> user.reload().addOnCompleteListener(t -> {
        if (t.isSuccessful() && user.isEmailVerified())
          recreate();
        else
          authMessage("Email chưa được xác minh hoặc không thể kết nối.");
      }));
      content.addView(check);
      MaterialButton signOut = new MaterialButton(this);
      signOut.setText("Đăng xuất");
      signOut.setOnClickListener(v -> {
        auth.signOut();
        recreate();
      });
      content.addView(signOut);
      return;
    }
    View form = getLayoutInflater().inflate(R.layout.view_online_login, content, false);
    content.addView(form);
    EditText email = form.findViewById(R.id.login_email);
    EditText password = form.findViewById(R.id.login_password);
    form.findViewById(R.id.login_submit).setOnClickListener(v -> {
      String e = email.getText().toString().trim(), p = password.getText().toString();
      if (e.isEmpty() || p.isEmpty()) {
        authMessage("Nhập email và mật khẩu.");
        return;
      }
      auth.signInWithEmailAndPassword(e, p).addOnCompleteListener(t -> {
        if (t.isSuccessful())
          recreate();
        else
          authMessage("Không thể đăng nhập. Kiểm tra thông tin và kết nối.");
      });
    });
    form.findViewById(R.id.login_register).setOnClickListener(v -> {
      String e = email.getText().toString().trim(), p = password.getText().toString();
      if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches() || p.length() < 12) {
        authMessage("Nhập email hợp lệ và mật khẩu ít nhất 12 ký tự.");
        return;
      }
      auth.createUserWithEmailAndPassword(e, p).addOnCompleteListener(t -> {
        if (t.isSuccessful())
          recreate();
        else
          authMessage("Không thể tạo tài khoản.");
      });
    });
    form.findViewById(R.id.login_reset).setOnClickListener(v -> {
      String e = email.getText().toString().trim();
      if (!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()) {
        authMessage("Nhập email hợp lệ trước.");
        return;
      }
      auth.sendPasswordResetEmail(e)
          .addOnCompleteListener(t -> authMessage("Nếu email đủ điều kiện, hướng dẫn khôi phục sẽ được gửi."));
    });
  }

  private void authMessage(String message) {
    new MaterialAlertDialogBuilder(this).setMessage(message).setPositiveButton("Đóng", null).show();
  }

  private void ensureFragment(int containerId, Class<? extends androidx.fragment.app.Fragment> type) {
    if (getSupportFragmentManager().findFragmentById(containerId) == null) {
      getSupportFragmentManager().beginTransaction().add(containerId, type, null).commitNow();
    }
  }

  @Override
  protected void onSaveInstanceState(Bundle out) {
    super.onSaveInstanceState(out);
    out.putLong("loaded_day", loadedDay);
    out.putString("role", role.name());
    out.putInt("tab", tab);
    out.putString("query", query);
    out.putString("category", category);
    out.putString("sort_by", sortBy.name());
    out.putBoolean("only_available", onlyAvailable);
    if (formDialogs != null)
      formDialogs.saveState(out);
  }

  @Override
  protected void onActivityResult(int requestCode, int resultCode, android.content.Intent data) {
    super.onActivityResult(requestCode, resultCode, data);
    if (requestCode == BookDialogs.DETAIL_REQUEST && resultCode == RESULT_OK && viewModel != null) {
      load();
      notice("Đã ghi nhận yêu cầu đặt sách.");
    }
  }

  @Override
  protected void onResume() {
    super.onResume();
    if (library != null && !busy && loadedDay != today())
      load();
  }

  private void load() {
    loadedDay = today();
    viewModel.load(loadedDay);
  }

  private void render() {
    if (library == null)
      return;
    if (searchBarContainer != null && topTitle != null) {
      if (tab == R.id.nav_explore) {
        searchBarContainer.setVisibility(View.VISIBLE);
        if (filterScroll != null)
          filterScroll.setVisibility(View.VISIBLE);
        topTitle.setVisibility(View.GONE);
      } else {
        searchBarContainer.setVisibility(View.GONE);
        if (filterScroll != null)
          filterScroll.setVisibility(View.GONE);
        topTitle.setVisibility(View.VISIBLE);
        if (tab == R.id.nav_loans)
          topTitle.setText(R.string.loans);
        else if (tab == R.id.nav_manage)
          topTitle.setText(R.string.manage);
        else
          topTitle.setText(R.string.profile);
      }
    }
    setupFilterChips();
    findViewById(R.id.explore_container).setVisibility(tab == R.id.nav_explore ? View.VISIBLE : View.GONE);
    findViewById(R.id.loans_container).setVisibility(tab == R.id.nav_loans ? View.VISIBLE : View.GONE);
    findViewById(R.id.manage_container).setVisibility(tab == R.id.nav_manage ? View.VISIBLE : View.GONE);
    findViewById(R.id.profile_container).setVisibility(tab == R.id.nav_profile ? View.VISIBLE : View.GONE);
  }

  private void setupFilterChips() {
    if (filterChips == null || library == null)
      return;
    filterChips.removeAllViews();

    sortChip = new Chip(this, null, com.google.android.material.R.attr.chipStyle);
    sortChip.setChipIconResource(R.drawable.ic_sort);
    sortChip.setChipIconTintResource(R.color.muted);
    sortChip.setChipIconVisible(true);
    sortChip.setCheckable(true);
    sortChip.setChecked(sortBy != SortBy.DEFAULT);
    sortChip.setEnsureMinTouchTargetSize(true);
    sortChip.setMaxWidth(Math.round(180 * getResources().getDisplayMetrics().density));
    sortChip.setEllipsize(android.text.TextUtils.TruncateAt.END);
    updateSortChipDisplay();
    sortChip.setOnClickListener(
        v -> {
          sortChip.setChecked(sortBy != SortBy.DEFAULT);
          String[] labels = new String[SortBy.values().length];
          for (int i = 0; i < SortBy.values().length; i++)
            labels[i] = SortBy.values()[i].label;
          new MaterialAlertDialogBuilder(this)
              .setTitle("Sắp xếp danh sách")
              .setSingleChoiceItems(
                  labels,
                  sortBy.ordinal(),
                  (d, which) -> {
                    sortBy = SortBy.values()[which];
                    viewModel.setSortBy(sortBy);
                    updateSortChipDisplay();
                    d.dismiss();
                  })
              .setNegativeButton("Đóng", null)
              .show();
        });
    filterChips.addView(sortChip);

    availChip = new Chip(this, null, com.google.android.material.R.attr.chipStyle);
    availChip.setText(R.string.only_available);
    availChip.setCheckable(true);
    availChip.setEnsureMinTouchTargetSize(true);
    availChip.setChecked(onlyAvailable);
    availChip.setOnClickListener(
        v -> {
          onlyAvailable = availChip.isChecked();
          viewModel.setOnlyAvailable(onlyAvailable);
        });
    filterChips.addView(availChip);

    Set<String> categories = new LinkedHashSet<>();
    categories.add("Tất cả");
    for (Book book : library.books) {
      if (book.archived)
        continue;
      for (String part : book.category.split("[,;]")) {
        String name = part.trim();
        if (!name.isEmpty())
          categories.add(name);
      }
    }
    if (!categories.contains(category)) {
      category = "Tất cả";
      viewModel.setCategory(category);
    }
    java.util.List<String> sortedCategories = new java.util.ArrayList<>(categories);
    sortedCategories.remove("Tất cả");
    java.text.Collator collator = java.text.Collator.getInstance(new java.util.Locale("vi", "VN"));
    sortedCategories.sort(collator);
    sortedCategories.add(0, "Tất cả");
    String[] names = sortedCategories.toArray(new String[0]);
    Chip categoryChip = new Chip(this, null, com.google.android.material.R.attr.chipStyle);
    categoryChip.setText(category.equals("Tất cả") ? "Thể loại" : category);
    categoryChip.setMaxWidth(Math.round(180 * getResources().getDisplayMetrics().density));
    categoryChip.setEllipsize(android.text.TextUtils.TruncateAt.END);
    categoryChip.setCheckable(true);
    categoryChip.setChecked(!category.equals("Tất cả"));
    categoryChip.setEnsureMinTouchTargetSize(true);
    categoryChip.setOnClickListener(v -> {
      categoryChip.setChecked(!category.equals("Tất cả"));
      new MaterialAlertDialogBuilder(this)
          .setTitle("Chọn thể loại")
          .setSingleChoiceItems(names, java.util.Arrays.asList(names).indexOf(category), (dialog, which) -> {
            category = names[which];
            categoryChip.setText(category.equals("Tất cả") ? "Thể loại" : category);
            viewModel.setCategory(category);
            dialog.dismiss();
          }).setNegativeButton("Đóng", null).show();
    });
    filterChips.addView(categoryChip);

    if (onlyAvailable || !category.equals("Tất cả") || sortBy != SortBy.DEFAULT) {
      Chip resetChip = new Chip(this, null, com.google.android.material.R.attr.chipStyle);
      resetChip.setText(R.string.clear_filters);
      resetChip.setCheckable(false);
      resetChip.setEnsureMinTouchTargetSize(true);
      resetChip.setOnClickListener(v -> {
        onlyAvailable = false;
        category = "Tất cả";
        sortBy = SortBy.DEFAULT;
        viewModel.setOnlyAvailable(false);
        viewModel.setCategory(category);
        viewModel.setSortBy(sortBy);
      });
      filterChips.addView(resetChip);
    }
  }

  private void updateSortChipDisplay() {
    if (sortChip == null)
      return;
    sortChip.setText(sortBy == SortBy.DEFAULT ? getString(R.string.sort)
        : getString(R.string.sort_selected, sortBy.label));
    sortChip.setChecked(sortBy != SortBy.DEFAULT);
  }

  void addBook() {
    if (!busy)
      formDialogs.editBook(null);
  }

  LibraryViewModel libraryViewModel() {
    return viewModel;
  }

  void showExplore() {
    if (!busy)
      navigation.setSelectedItemId(R.id.nav_explore);
  }

  void confirm(String message, Runnable action) {
    if (busy)
      return;
    new MaterialAlertDialogBuilder(this)
        .setTitle("Xác nhận thao tác")
        .setMessage(message)
        .setNegativeButton("Quay lại", null)
        .setPositiveButton("Xác nhận", (d, w) -> action.run())
        .show();
  }

  private void notice(String message) {
    Snackbar snackbar = Snackbar.make(findViewById(R.id.main), message, Snackbar.LENGTH_LONG);
    if (navigation instanceof com.google.android.material.bottomnavigation.BottomNavigationView) {
      snackbar.setAnchorView(navigation);
    }
    snackbar.show();
  }

}
