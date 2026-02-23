import fs from "node:fs";
import path from "node:path";

const logPath = process.argv[2];
if (!logPath) {
    console.error("Usage: node scripts/make-error-links.mjs <path-to-log>");
    process.exit(2);
}

const absLog = path.resolve(logPath);
const text = fs.readFileSync(absLog, "utf8");

// Escape HTML safely
const esc = (s) =>
    s.replaceAll("&", "&amp;").replaceAll("<", "&lt;").replaceAll(">", "&gt;");

// Normalize Windows paths for file:// URLs
const toFileUrl = (p) => {
    const abs = path.resolve(p).replaceAll("\\", "/");
    // file:///C:/...
    return "file:///" + abs;
};

// Match common compiler formats:
//  - Java/javac/gradle: C:\path\Foo.java:123
//  - TS/ESLint: src/App.tsx:12:5
//  - Also handles (C:\path\Foo.java:123) variants
const patterns = [
    // Windows absolute path
    /([A-Za-z]:\\[^\s:()]+?\.(?:java|kt|groovy|xml|yml|yaml|properties|ts|tsx|js|jsx|json)):(\d+)(?::(\d+))?/g,
    // Relative path
    /((?:src|app|test|tests|packages|modules)[/\\][^\s:()]+?\.(?:java|kt|groovy|ts|tsx|js|jsx)):(\d+)(?::(\d+))?/g,
];

let html = esc(text);

for (const re of patterns) {
    html = html.replaceAll(re, (m, file, line, col) => {
        const url = toFileUrl(file);
        const label = col ? `${file}:${line}:${col}` : `${file}:${line}`;
        return `<a href="${url}" title="${esc(url)}">${esc(label)}</a>`;
    });
}

const outDir = path.resolve("logs");
fs.mkdirSync(outDir, { recursive: true });

const outFile = path.join(outDir, path.basename(logPath) + ".errors.html");
fs.writeFileSync(
    outFile,
    `<!doctype html>
<html><head>
<meta charset="utf-8"/>
<title>Compile errors</title>
<style>
  body{font-family:ui-monospace,Consolas,monospace; padding:16px; background:#0b0f14; color:#d6dde6;}
  a{color:#7cc0ff; text-decoration:none}
  a:hover{text-decoration:underline}
  pre{white-space:pre-wrap; word-break:break-word}
</style>
</head><body>
<h3>Errors from: ${esc(absLog)}</h3>
<pre>${html}</pre>
</body></html>`
);

console.log("HTML error console created:");
console.log(outFile);
console.log("Open as file link:");
console.log("file:///" + outFile.replaceAll("\\", "/"));
