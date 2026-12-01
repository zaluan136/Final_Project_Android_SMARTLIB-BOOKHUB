package com.example.smartlibandbookhub.data;

import com.example.smartlibandbookhub.domain.Library;

public interface LibraryDataSource {
  Library read(long today) throws Exception;

  default void command(java.util.Map<String, Object> data) throws Exception {
    throw new UnsupportedOperationException("Nguồn dữ liệu không hỗ trợ thao tác này.");
  }
}
