// Usage: node render.js <outDir> [onlyFrames comma list]
const http = require('http'), fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const root = __dirname;
const out = process.argv[2] || path.join(root, 'out');
const only = process.argv[3] ? process.argv[3].split(',').map(Number) : null;
fs.mkdirSync(out, { recursive: true });

const types = { '.html': 'text/html', '.js': 'text/javascript' };
const server = http.createServer((req, res) => {
  const p = path.join(root, decodeURIComponent(req.url.split('?')[0]));
  if (!p.startsWith(root) || !fs.existsSync(p)) { res.writeHead(404); return res.end(); }
  res.writeHead(200, { 'Content-Type': types[path.extname(p)] || 'application/octet-stream' });
  fs.createReadStream(p).pipe(res);
}).listen(0, async () => {
  const port = server.address().port;
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await browser.newPage({ viewport: { width: 720, height: 1280 } });
  page.on('console', m => console.log('[page]', m.text()));
  page.on('pageerror', e => console.log('[err]', e.message));
  await page.goto(`http://127.0.0.1:${port}/${process.env.SCENE || "scene.html"}`);
  await page.waitForFunction(() => window.ready === true, null, { timeout: 120000 });
  const SUB = +(process.env.SUB || 1);
  const total = await page.evaluate(s => Math.round(window.TOTAL * window.FPS * s), SUB);
  const t0 = Date.now();
  const START = +(process.env.START || 0), END = Math.min(total, +(process.env.END || total));
  const last = only ? Math.max(...only) : END - 1;
  for (let f = 0; f <= last; f++) {
    const keep = only ? only.includes(f) : (f >= START && !fs.existsSync(path.join(out, `f_${String(f).padStart(4, '0')}.jpg`)));
    // when previewing, still step the sim every frame (cheap) but only render what we keep
    const url = await page.evaluate(([f, k]) => window.renderFrame(f / k[1], k[0]), [f, [keep, SUB]]);
    if (keep) fs.writeFileSync(path.join(out, `f_${String(f).padStart(4, '0')}.jpg`), Buffer.from(url.split(',')[1], 'base64'));
    if (f % 24 === 0) console.log(`frame ${f}/${total} ${((Date.now() - t0) / 1000).toFixed(0)}s`);
  }
  console.log('done', total, 'frames');
  await browser.close(); server.close();
});
