// Render the scene frame by frame with headless Chromium.
//   node render.mjs --stills 1,8,20      write build/stills/t<sec>.png at those times
//   node render.mjs [--fps 30] [--from 0] [--to <end>]   write build/frames/00000.jpg ...
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
const { chromium } = createRequire(import.meta.url)('playwright'); // the preinstalled copy resolves via require only

const HERE = path.dirname(fileURLToPath(import.meta.url));
const args = Object.fromEntries(process.argv.slice(2).reduce((a, v, i, arr) => (v.startsWith('--') ? [...a, [v.slice(2), arr[i + 1] && !arr[i + 1].startsWith('--') ? arr[i + 1] : true]] : a), []));
const BUILD = path.join(HERE, 'build');
const timeline = JSON.parse(fs.readFileSync(path.join(BUILD, 'timeline.json'), 'utf8'));

const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.mjs': 'text/javascript', '.json': 'application/json' };
const server = http.createServer((req, res) => {
  const p = path.normalize(path.join(HERE, decodeURIComponent(req.url.split('?')[0])));
  if (!p.startsWith(HERE) || !fs.existsSync(p) || fs.statSync(p).isDirectory()) { res.writeHead(404); return res.end(); }
  res.writeHead(200, { 'Content-Type': TYPES[path.extname(p)] || 'application/octet-stream' });
  fs.createReadStream(p).pipe(res);
});
await new Promise((r) => server.listen(0, '127.0.0.1', r));
const port = server.address().port;

const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
const page = await browser.newPage({ viewport: { width: 1080, height: 1920 }, deviceScaleFactor: 1 });
const errors = [];
page.on('pageerror', (e) => errors.push(String(e)));
page.on('console', (m) => { if (m.type() === 'error') errors.push(m.text()); });
await page.goto(`http://127.0.0.1:${port}/scene.html`);
await page.waitForFunction(() => window.__ready === true, null, { timeout: 30000 });
await page.evaluate(() => document.fonts.ready);
const info = await page.evaluate((tl) => window.setup(tl), timeline);
console.log('setup', JSON.stringify(info));
const clip = { x: 0, y: 0, width: 1080, height: 1920 };

try {
  if (args.stills) {
    const dir = path.join(BUILD, 'stills'); fs.mkdirSync(dir, { recursive: true });
    for (const t of String(args.stills).split(',').map(Number)) {
      const name = await page.evaluate((x) => window.renderAt(x), t);
      const file = path.join(dir, `t${t.toFixed(2)}.png`);
      await page.screenshot({ path: file, clip });
      console.log(`${t.toFixed(2)}s ${name} -> ${file}`);
    }
  } else {
    const fps = Number(args.fps || 30), from = Number(args.from || 0), to = Number(args.to || timeline.duration);
    const dir = path.join(BUILD, 'frames'); fs.mkdirSync(dir, { recursive: true });
    const n0 = Math.round(from * fps), n1 = Math.round(to * fps);
    const t0 = Date.now();
    for (let n = n0; n < n1; n++) {
      await page.evaluate((x) => window.renderAt(x), n / fps);
      await page.screenshot({ path: path.join(dir, `${String(n).padStart(5, '0')}.jpg`), clip, type: 'jpeg', quality: 92 });
      if (n % 60 === 0) console.log(`frame ${n}/${n1}  ${((Date.now() - t0) / 1000).toFixed(0)} s`);
    }
  }
} finally {
  if (errors.length) console.log('PAGE ERRORS:\n' + errors.join('\n'));
  await browser.close();
  server.close();
}
