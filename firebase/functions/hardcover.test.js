"use strict";
const test = require("node:test");
const assert = require("node:assert/strict");
const { searchHardcover } = require("./hardcover");

test("Hardcover maps edition metadata and keeps token on server requests", async () => {
  const requests = [];
  const mockFetch = async (url, options) => {
    requests.push({ url, options });
    const payload =
      requests.length === 1
        ? { data: { search: { ids: [10], error: null } } }
        : {
            data: {
              books: [
                {
                  id: 10,
                  title: "Title",
                  description: "Summary",
                  cached_contributors: [{ author: { name: "Author" } }],
                  cached_tags: { Genre: [{ name: "Fiction" }] },
                },
              ],
              editions: [
                {
                  id: 1,
                  book_id: 10,
                  title: "Edition",
                  isbn_13: "9781234567897",
                  pages: 240,
                  release_date: "2020-01-01",
                  cached_image: { url: "https://example.com/cover.jpg" },
                  language: { code2: "vi" },
                  publisher: { name: "Publisher" },
                },
                { id: 2, book_id: 10, language: { code2: "fr" } },
              ],
            },
          };
    return { ok: true, json: async () => payload };
  };
  const result = await searchHardcover("Title", "secret-token", mockFetch);
  assert.equal(requests.length, 2);
  assert.equal(
    requests[0].options.headers.Authorization,
    "Bearer secret-token",
  );
  assert.equal(result.length, 1);
  assert.equal(result[0].info.pageCount, 240);
  assert.equal(result[0].info.publisher, "Publisher");
  assert.equal(
    result[0].info.industryIdentifiers[0].identifier,
    "9781234567897",
  );
  assert.deepEqual(result[0].info.authors, ["Author"]);
});

test("Hardcover rejects missing token before network access", async () => {
  await assert.rejects(
    searchHardcover("Book", "", () => {
      throw new Error("unexpected request");
    }),
    /HARDCOVER_API_TOKEN/,
  );
});
