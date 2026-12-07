"use strict";

const path = require("node:path");
const { spawnSync } = require("node:child_process");

const root = path.resolve(__dirname, "..");
const windows = process.platform === "win32";
const command = windows ? process.env.ComSpec || "cmd.exe" : "sh";
const wrapper = path.join(root, windows ? "gradlew.bat" : "gradlew");
const args = windows
  ? ["/d", "/s", "/c", '""' + wrapper + '" ' + process.argv.slice(2).join(" ") + '"']
  : [wrapper, ...process.argv.slice(2)];
const result = spawnSync(command, args, {
  cwd: root,
  stdio: "inherit",
  windowsVerbatimArguments: windows,
});

if (result.error) {
  console.error(result.error.message);
  process.exit(1);
}
process.exit(result.status === null ? 1 : result.status);
