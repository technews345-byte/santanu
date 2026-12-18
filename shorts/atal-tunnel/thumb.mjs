// Renders clean background stills from the 3D scenes (no captions or labels), then composes the
// thumbnails from thumbnail.html.   node thumb.mjs   ->  build/thumbnail-1280x720.png, build/shorts-cover-1080x1920.png
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { createRequire } from 'node:module';
const { chromium } = createRequire(import.meta.url)('playwright');

const HERE = path.dirname(fileURLToPath(import.meta.url));
const BUILD = path.join(HERE, 'build');
const timeline = JSON.parse(fs.readFileSync(path.join(BUILD, 'timeline.json'), 'utf8'));
const TYPES = { '.html': 'text/html', '.js': 'text/javascript', '.png': 'image/png', '.json': 'application/json' };
const server = http.createServer((req, res) => {
  const p = path.normalize(path.join(HERE, decodeURIComponent(req.url.split('?')[0])));
  if (!p.startsWith(HERE) || !fs.existsSync(p) || fs.statSync(p).isDirectory()) { res.writeHead(404); return res.end(); }
  res.writeHead(200, { 'Content-Type': TYPES[path.extname(p)] || 'application/octet-stream' });
  fs.createReadStream(p).pipe(res);
});
await new Promise((r) => server.listen(0, '127.0.0.1', r));
const base = `http://127.0.0.1:${server.address().port}`;
const browser = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
try {
  const page = await browser.newPage({ viewport: { width: 1080, height: 1920 } });
  await page.goto(`${base}/scene.html`);
  await page.waitForFunction(() => window.__ready === true);
  await page.evaluate((tl) => window.setup(tl), timeline);
  const shots = { 'bg-cutaway': 15.6, 'bg-snow': 3.2, 'bg-tunnel': 20.5 };
  for (const [name, t] of Object.entries(shots)) {
    await page.evaluate((x) => {
      window.renderAt(x);
      for (const id of ['big', 'sub', 'badge', 'caption', 'labels', 'follow', 'tricolor', 'flash']) document.getElementById(id).style.visibility = 'hidden';
    }, t);
    await page.screenshot({ path: path.join(BUILD, `${name}.png`), clip: { x: 0, y: 0, width: 1080, height: 1920 } });
    console.log('rendered', name);
  }
  for (const [file, w, h, layout] of [['thumbnail-1280x720.png', 1280, 720, 'wide'], ['shorts-cover-1080x1920.png', 1080, 1920, 'tall']]) {
    const p = await browser.newPage({ viewport: { width: w, height: h } });
    await p.goto(`${base}/thumbnail.html?layout=${layout}`);
    await p.evaluate(() => document.fonts.ready);
    await p.waitForFunction(() => [...document.images].every((i) => i.complete && i.naturalWidth > 0));
    await p.screenshot({ path: path.join(BUILD, file) });
    console.log('composed', file);
  }
} finally { await browser.close(); server.close(); }
