// close-up inspection renders of the props: node shot.js out.jpg "camx,camy,camz" "lookx,looky,lookz" t
const http = require('http'), fs = require('fs'), path = require('path');
const { chromium } = require('playwright');
const root = __dirname; const [out, cp, lp, tt] = process.argv.slice(2);
const server = http.createServer((req, res) => { const p = path.join(root, decodeURIComponent(req.url.split('?')[0])); if (!fs.existsSync(p)) { res.writeHead(404); return res.end(); } res.writeHead(200, { 'Content-Type': p.endsWith('.html') ? 'text/html' : 'text/javascript' }); fs.createReadStream(p).pipe(res); }).listen(0, async () => {
  const browser = await chromium.launch({ args: ['--use-gl=angle', '--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const page = await browser.newPage({ viewport: { width: 720, height: 1280 } });
  page.on('pageerror', e => console.log('[err]', e.message)); page.on('console', m => { if (m.type() === 'error') console.log('[console]', m.text()); });
  await page.goto(`http://127.0.0.1:${server.address().port}/scene.html?cam=${cp}&look=${lp}`);
  await page.waitForFunction(() => window.ready === true, null, { timeout: 120000 });
  const url = await page.evaluate(t => window.renderFrame(t * 24), +(tt || 6));
  fs.writeFileSync(out, Buffer.from(url.split(',')[1], 'base64'));
  await browser.close(); server.close();
});
