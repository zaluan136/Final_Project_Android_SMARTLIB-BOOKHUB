"use strict";

const SEARCH = `query Search($query: String!) {
  search(query: $query, query_type: "book", page: 1, per_page: 10) {
    ids error
  }
}`;
const CATALOG = `query Catalog($ids: [Int!]!) {
  books(where: {id: {_in: $ids}}) {
    id title description cached_contributors cached_tags cached_image
  }
  editions(where: {book_id: {_in: $ids}}, order_by: {users_count: desc}, limit: 80) {
    id book_id title isbn_10 isbn_13 pages release_date release_year cached_image
    language { code2 language }
    publisher { name }
  }
}`;

async function graphql(query, variables, token, fetcher) {
  const response = await fetcher("https://api.hardcover.app/v1/graphql", {
    method: "POST",
    headers: {
      Authorization: "Bearer " + token.replace(/^Bearer\s+/i, ""),
      "Content-Type": "application/json",
    },
    body: JSON.stringify({ query, variables }),
    signal: AbortSignal.timeout(12000),
  });
  if (!response.ok)
    throw new Error("Hardcover không khả dụng (HTTP " + response.status + ").");
  const payload = await response.json();
  if (payload.errors?.length || !payload.data)
    throw new Error("Hardcover không trả được dữ liệu.");
  return payload.data;
}

function imageUrl(image) {
  const url = typeof image === "string" ? image : image?.url;
  return typeof url === "string" && url.startsWith("https://") ? url : "";
}

function contributorNames(raw) {
  if (!Array.isArray(raw)) return [];
  return raw
    .map((item) => item?.author?.name || item?.name)
    .filter((name) => typeof name === "string");
}

function genreNames(raw) {
  if (!raw || typeof raw !== "object") return [];
  const source = Array.isArray(raw) ? raw : raw.Genre || raw.genre || [];
  if (!Array.isArray(source)) return [];
  return source
    .map((item) => (typeof item === "string" ? item : item?.tag || item?.name))
    .filter((name) => typeof name === "string")
    .slice(0, 3);
}

async function searchHardcover(term, token, fetcher = fetch) {
  if (!token)
    throw new Error("Chưa cấu hình HARDCOVER_API_TOKEN trên backend.");
  if (typeof term !== "string" || !term.trim() || term.length > 200)
    throw new Error("Từ khóa không hợp lệ.");
  const found = await graphql(SEARCH, { query: term.trim() }, token, fetcher);
  if (found.search?.error) throw new Error("Hardcover không thể tìm sách.");
  const ids = [
    ...new Set(
      (found.search?.ids || []).map(Number).filter(Number.isSafeInteger),
    ),
  ].slice(0, 10);
  if (!ids.length) return [];
  const data = await graphql(CATALOG, { ids }, token, fetcher);
  const books = new Map((data.books || []).map((book) => [book.id, book]));
  return (data.editions || [])
    .filter((edition) => {
      const language = edition.language?.code2;
      return !language || /^(en|vi)$/i.test(language);
    })
    .map((edition) => {
      const book = books.get(edition.book_id) || {};
      const isbn = edition.isbn_13 || edition.isbn_10 || "";
      return {
        source: "Hardcover",
        info: {
          title: edition.title || book.title || "",
          authors: contributorNames(book.cached_contributors),
          categories: genreNames(book.cached_tags),
          publisher: edition.publisher?.name || "",
          publishedDate:
            edition.release_date ||
            (edition.release_year ? String(edition.release_year) : ""),
          language: edition.language?.code2 || "",
          pageCount: edition.pages || 0,
          description: book.description || "",
          imageLinks: { thumbnail: imageUrl(edition.cached_image) },
          industryIdentifiers: isbn
            ? [
                {
                  type: edition.isbn_13 ? "ISBN_13" : "ISBN_10",
                  identifier: isbn,
                },
              ]
            : [],
        },
      };
    });
}

module.exports = { searchHardcover };
