import { initializeApp } from "firebase/app";
import { getAnalytics, isSupported } from "firebase/analytics";
import { getAuth } from "firebase/auth";
import { getFirestore } from "firebase/firestore";
import { connectAuthEmulator } from "firebase/auth";
import { connectFirestoreEmulator } from "firebase/firestore";
import { connectFunctionsEmulator, getFunctions } from "firebase/functions";

const firebaseConfig = {
  apiKey: "AIzaSyBPxHWxOcfIhQsi6guknax8FDI3LSBx98Q",
  authDomain: "smartlib-bookhub.firebaseapp.com",
  projectId: "smartlib-bookhub",
  storageBucket: "smartlib-bookhub.firebasestorage.app",
  messagingSenderId: "17537235173",
  appId: "1:17537235173:web:67691715704090fe6afc0c",
  measurementId: "G-VT1XLY26CJ"
};

export const app = initializeApp(firebaseConfig);
export const auth = getAuth(app);
export const secondaryApp = initializeApp(firebaseConfig, "accountCreator");
export const secondaryAuth = getAuth(secondaryApp);
export const db = getFirestore(app);
export const functions = getFunctions(app, "asia-southeast1");
export const useEmulators = import.meta.env.VITE_USE_FIREBASE_EMULATORS === "true";

if (useEmulators) {
  connectAuthEmulator(auth, "http://127.0.0.1:9099", { disableWarnings: true });
  connectAuthEmulator(secondaryAuth, "http://127.0.0.1:9099", { disableWarnings: true });
  connectFirestoreEmulator(db, "127.0.0.1", 8080);
  connectFunctionsEmulator(functions, "127.0.0.1", 5001);
}

export const analyticsReady = useEmulators
  ? Promise.resolve(null)
  : isSupported().then((supported) => supported ? getAnalytics(app) : null);
