import { after, before, test } from "node:test";
import {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} from "@firebase/rules-unit-testing";
import {
  collection,
  doc,
  getDoc,
  getDocs,
  query,
  setDoc,
  where,
} from "firebase/firestore";
import { deleteApp, initializeApp } from "firebase/app";
import {
  collection as liteCollection,
  connectFirestoreEmulator as connectLiteEmulator,
  doc as liteDoc,
  getDoc as liteGetDoc,
  getDocs as liteGetDocs,
  getFirestore as getLiteFirestore,
  limit as liteLimit,
  query as liteQuery,
} from "firebase/firestore/lite";

let environment;
const verified = { email_verified: true };
const staff = { email_verified: true, role: "librarian" };

before(async () => {
  environment = await initializeTestEnvironment({
    projectId: "demo-smartlib-security",
  });
  await environment.clearFirestore();
  await environment.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await Promise.all([
      setDoc(doc(db, "books", "book1"), {
        title: "Book",
        copies: 1,
        available: 1,
        archived: false,
      }),
      setDoc(doc(db, "settings", "library"), { maxLoans: 3 }),
      setDoc(doc(db, "loans", "loan1"), {
        readerId: "alice",
        bookId: "book1",
        status: "RESERVED",
      }),
      setDoc(doc(db, "readers", "alice"), { activeCount: 1 }),
    ]);
  });
});
after(async () => {
  if (environment) await environment.cleanup();
});

test("Firestore Lite reads books, loans, readers and settings for staff", async () => {
  const app = initializeApp({ projectId: "demo-smartlib-security" }, "lite-test");
  const db = getLiteFirestore(app);
  const [host, port] = process.env.FIRESTORE_EMULATOR_HOST.split(":");
  connectLiteEmulator(db, host, Number(port), {
    mockUserToken: { sub: "staff", ...staff },
  });
  try {
    const books = await liteGetDocs(liteQuery(liteCollection(db, "books"), liteLimit(500)));
    const loans = await liteGetDocs(liteQuery(liteCollection(db, "loans"), liteLimit(500)));
    const readers = await liteGetDocs(liteQuery(liteCollection(db, "readers"), liteLimit(500)));
    const settings = await liteGetDoc(liteDoc(db, "settings", "library"));
    if (books.size !== 1 || loans.size !== 1 || readers.size !== 1 || settings.data().maxLoans !== 3) {
      throw new Error("Firestore Lite returned unexpected staff data");
    }
  } finally {
    await deleteApp(app);
  }
});

test("chỉ tài khoản xác minh được đọc danh mục", async () => {
  const anonymous = environment.unauthenticatedContext().firestore();
  const unverified = environment
    .authenticatedContext("alice", { email_verified: false })
    .firestore();
  const reader = environment
    .authenticatedContext("alice", verified)
    .firestore();
  await assertFails(getDoc(doc(anonymous, "books", "book1")));
  await assertFails(getDoc(doc(unverified, "books", "book1")));
  await assertSucceeds(getDoc(doc(reader, "books", "book1")));
});

test("độc giả chỉ đọc phiếu của mình; thủ thư được đọc phiếu", async () => {
  const alice = environment.authenticatedContext("alice", verified).firestore();
  const bob = environment.authenticatedContext("bob", verified).firestore();
  const librarian = environment
    .authenticatedContext("staff", staff)
    .firestore();
  await assertSucceeds(getDoc(doc(alice, "loans", "loan1")));
  await assertFails(getDoc(doc(bob, "loans", "loan1")));
  await assertSucceeds(
    getDocs(
      query(collection(alice, "loans"), where("readerId", "==", "alice")),
    ),
  );
  await assertFails(getDocs(collection(alice, "loans")));
  await assertSucceeds(getDocs(collection(librarian, "loans")));
});

test("Rules hiện tại từ chối ghi trực tiếp, kể cả sửa tồn kho và phiếu", async () => {
  const reader = environment
    .authenticatedContext("alice", verified)
    .firestore();
  const librarian = environment
    .authenticatedContext("staff", staff)
    .firestore();
  await assertFails(
    setDoc(
      doc(reader, "books", "book1"),
      { copies: 999, available: 999 },
      { merge: true },
    ),
  );
  await assertFails(
    setDoc(doc(reader, "loans", "forged"), {
      readerId: "bob",
      status: "BORROWED",
    }),
  );
  await assertFails(
    setDoc(
      doc(librarian, "books", "book1"),
      { available: 999 },
      { merge: true },
    ),
  );
  await assertFails(
    setDoc(
      doc(reader, "readers", "alice"),
      { activeCount: 0 },
      { merge: true },
    ),
  );
});
