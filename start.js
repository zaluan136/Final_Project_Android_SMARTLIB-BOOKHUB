"use strict";

const fs = require("node:fs");
const net = require("node:net");
const os = require("node:os");
const path = require("node:path");
const readline = require("node:readline");
const { spawn, spawnSync } = require("node:child_process");

const root = __dirname;
const configDir =
  process.platform === "win32"
    ? path.join(process.env.LOCALAPPDATA || os.homedir(), "SmartLib")
    : path.join(os.homedir(), ".config", "smartlib");
const credentialsFile = path.join(configDir, "credentials-path.txt");
const backend = path.join(
  root,
  "firebase",
  "functions",
  "local-admin-server.js",
);
const vite = path.join(
  root,
  "web-admin",
  "SmartLib",
  "node_modules",
  "vite",
  "bin",
  "vite.js",
);
const children = [];
let stopping = false;

function validFile(file) {
  try {
    return !!file && fs.statSync(file).isFile();
  } catch (_) {
    return false;
  }
}

async function credentials() {
  let file = process.env.GOOGLE_APPLICATION_CREDENTIALS;
  if (!file && validFile(credentialsFile))
    file = fs.readFileSync(credentialsFile, "utf8").trim();
  const prompt = readline.createInterface({
    input: process.stdin,
    output: process.stdout,
  });
  while (!validFile(file)) {
    if (!process.stdin.isTTY) {
      prompt.close();
      throw new Error(
        "Can duong dan service account hop le trong GOOGLE_APPLICATION_CREDENTIALS.",
      );
    }
    file = await new Promise((resolve) =>
      prompt.question("Duong dan file service account JSON: ", resolve),
    );
    file = file.trim().replace(/^["']|["']$/g, "");
  }
  prompt.close();
  fs.mkdirSync(configDir, { recursive: true });
  fs.writeFileSync(credentialsFile, file + "\n", { mode: 0o600 });
  return file;
}

function checkPort(port) {
  return new Promise((resolve, reject) => {
    const server = net.createServer();
    server.once("error", (error) =>
      reject(new Error("Cong " + port + " khong san sang: " + error.message)),
    );
    server.listen(port, "127.0.0.1", () => server.close(resolve));
  });
}

async function openWeb() {
  for (let attempt = 0; attempt < 30 && !stopping; attempt++) {
    const ready = await new Promise((resolve) => {
      const socket = net.createConnection({ host: "127.0.0.1", port: 5173 });
      socket.setTimeout(500);
      socket.once("connect", () => {
        socket.destroy();
        resolve(true);
      });
      socket.once("error", () => {
        socket.destroy();
        resolve(false);
      });
      socket.once("timeout", () => {
        socket.destroy();
        resolve(false);
      });
    });
    if (ready) {
      const command = process.platform === "win32" ? "rundll32.exe" : "open";
      const args =
        process.platform === "win32"
          ? ["url.dll,FileProtocolHandler", "http://127.0.0.1:5173/"]
          : ["http://127.0.0.1:5173/"];
      const browser = spawn(command, args, { detached: true, stdio: "ignore" });
      browser.on("error", () =>
        console.warn("Mo trinh duyet thu cong: http://127.0.0.1:5173/"),
      );
      browser.unref();
      return;
    }
    await new Promise((resolve) => setTimeout(resolve, 500));
  }
  if (!stopping) console.warn("Web chua san sang. Kiem tra log.");
}

function configureAdb() {
  const result = spawnSync("adb", ["devices"], { encoding: "utf8" });
  if (result.error || result.status !== 0) {
    console.warn(
      "Khong tim thay adb. Them Android SDK platform-tools vao PATH.",
    );
    return;
  }
  const devices = result.stdout
    .split(/\r?\n/)
    .slice(1)
    .map((line) => line.trim().split(/\s+/))
    .filter((parts) => parts[1] === "device");
  if (!devices.length)
    console.warn("Chua co thiet bi ADB. Chay lai sau khi ket noi.");
  for (const [serial] of devices) {
    const reverse = spawnSync(
      "adb",
      ["-s", serial, "reverse", "tcp:4174", "tcp:4174"],
      { stdio: "inherit" },
    );
    if (reverse.status !== 0)
      console.warn("Khong cau hinh duoc ADB: " + serial);
  }
}

function stop(code) {
  if (stopping) return;
  stopping = true;
  for (const child of children) {
    if (child.exitCode === null && !child.killed) child.kill();
  }
  process.exitCode = code;
}

function run(file, args, env, cwd = root) {
  const child = spawn(process.execPath, [file, ...args], {
    cwd,
    env,
    stdio: "inherit",
  });
  children.push(child);
  child.once("error", (error) => {
    console.error("Khong the khoi dong: " + error.message);
    stop(1);
  });
  child.once("exit", (code, signal) => {
    if (!stopping) {
      console.error("Tien trinh dung: " + (signal || code));
      stop(1);
    }
  });
}

async function main() {
  const adminPackage = path.join(
    root,
    "firebase",
    "functions",
    "node_modules",
    "firebase-admin",
    "package.json",
  );
  if (!validFile(vite) || !validFile(adminPackage)) {
    const npmCli = process.env.npm_execpath;
    if (!validFile(npmCli)) {
      throw new Error("Hãy chạy npm start để tự cài phụ thuộc.");
    }
    console.log("Đang cài phụ thuộc từ các tệp khóa npm…");
    const setup = spawnSync(process.execPath, [npmCli, "run", "setup"], {
      cwd: root,
      stdio: "inherit",
    });
    if (setup.error) throw setup.error;
    if (setup.status !== 0) {
      throw new Error(
        "Không cài được phụ thuộc. Kiểm tra lỗi npm ở trên rồi chạy lại.",
      );
    }
  }
  const file = await credentials();
  await checkPort(4174);
  await checkPort(5173);
  configureAdb();
  const env = {
    ...process.env,
    GOOGLE_CLOUD_PROJECT: "smartlib-bookhub",
    GOOGLE_APPLICATION_CREDENTIALS: file,
  };
  run(backend, [], env);
  run(vite, ["--host", "127.0.0.1", "--port", "5173", "--strictPort"], env, path.join(root, "web-admin", "SmartLib"));
  console.log("Web: http://127.0.0.1:5173/  |  Nhan Ctrl+C de dung.");
  await openWeb();
}

process.on("SIGINT", () => stop(0));
process.on("SIGTERM", () => stop(0));
main().catch((error) => {
  console.error(error.message);
  stop(1);
});
