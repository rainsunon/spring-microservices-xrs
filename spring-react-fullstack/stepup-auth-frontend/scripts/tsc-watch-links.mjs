import { spawn } from 'node:child_process';
import path from 'node:path';
import process from 'node:process';
import { pathToFileURL } from 'node:url';

/**
 * Runs `tsc --watch` and prints real clickable hyperlinks (OSC 8) to source files.
 *
 * Why:
 * - IntelliJ Terminal often does NOT hyperlink `src/file.tsx(1,2)` locations
 * - URLs are sometimes still plain text
 * - OSC 8 hyperlinks are the most reliable when supported by the terminal
 */
const projectRoot = process.cwd();
const tscBin = path.resolve(projectRoot, 'node_modules', 'typescript', 'bin', 'tsc');

const child = spawn(
    process.execPath,
    [tscBin, '-p', 'tsconfig.json', '--noEmit', '--watch', '--pretty', 'false'],
    { cwd: projectRoot, stdio: ['ignore', 'pipe', 'pipe'] }
);

// Matches: src/main.tsx(25,35): error TSxxxx: message...
const RX = /^(?<file>[^(\r\n]+)\((?<line>\d+),(?<col>\d+)\):\s+(?<kind>error|warning)\s+(?<code>TS\d+):\s+(?<msg>.*)$/;

function osc8(label, url) {
  const ESC = '\u001B';
  // OSC 8: ESC ] 8 ; ; URL ESC \  LABEL  ESC ] 8 ; ; ESC \
  return `${ESC}]8;;${url}${ESC}\\${label}${ESC}]8;;${ESC}\\`;
}

function parseDiagnostic(textLine) {
  const m = textLine.match(RX);
  if (!m?.groups) return null;

  const rel = m.groups.file.trim();
  const line = Number(m.groups.line);
  const col = Number(m.groups.col);

  const abs = path.resolve(projectRoot, rel);
  const baseUrl = pathToFileURL(abs).toString();
  const href = `${baseUrl}#L${line}:${col}`;

  return { rel, line, col, href };
}

function pump(stream) {
  let buf = '';
  stream.setEncoding('utf8');

  stream.on('data', (chunk) => {
    buf += chunk;

    while (true) {
      const idx = buf.indexOf('\n');
      if (idx < 0) break;

      const raw = buf.slice(0, idx);
      buf = buf.slice(idx + 1);

      const lineText = raw.replace(/\r$/, '');

      const diag = parseDiagnostic(lineText);
      if (diag) {
        const label = '[open] ' + diag.rel + ':' + diag.line + ':' + diag.col;

        // 1) OSC8 hyperlink (best when supported)
        process.stdout.write(osc8(label, diag.href) + '\n');

        // 2) Optional fallback: raw URL (uncomment if you want both)
        // process.stdout.write(diag.href + '\n');
      }

      process.stdout.write(lineText + '\n');
    }
  });
}

pump(child.stdout);
pump(child.stderr);

child.on('exit', (code) => process.exit(code ?? 1));
