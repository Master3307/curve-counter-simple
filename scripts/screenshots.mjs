// Takes the README screenshots: builds the app, serves it, and photographs every screen with
// headless Chromium (phone size). Usage: pnpm screenshots
import { execSync, spawn } from 'node:child_process';
import { mkdirSync, mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';

const out = 'docs/screenshots';
mkdirSync(out, { recursive: true });
execSync('pnpm build', { stdio: 'inherit' });
const server = spawn('pnpm', ['exec', 'vite', 'preview', '--port', '4319', '--strictPort'], { stdio: 'ignore' });
await new Promise((r) => setTimeout(r, 2500));
const shots = [
  ['welcome', 'light', 'de'],
  ['riding', 'dark', 'de'],
  ['ride', 'light', 'en'],
  ['rides', 'light', 'de'],
  ['details', 'light', 'de'],
  ['map', 'dark', 'de'],
  ['routes', 'light', 'de'],
  ['share', 'light', 'de'],
  ['settings', 'light', 'de'],
  ['help', 'dark', 'en'],
];
const port = 9447;
const profile = mkdtempSync(join(tmpdir(), 'shots-'));
const browser = spawn(
  process.env.CHROMIUM ?? 'chromium',
  ['--headless=new', '--disable-gpu', '--hide-scrollbars', `--remote-debugging-port=${port}`, `--user-data-dir=${profile}`, 'about:blank'],
  { stdio: 'ignore' },
);
const wait = (ms) => new Promise((r) => setTimeout(r, ms));
try {
  let page;
  for (let i = 0; !page && i < 40; i++) {
    await wait(250);
    const list = await fetch(`http://localhost:${port}/json`).then((r) => r.json(), () => []);
    page = list.find((x) => x.type === 'page');
  }
  const ws = new WebSocket(page.webSocketDebuggerUrl);
  await new Promise((r) => (ws.onopen = r));
  const open = new Map();
  ws.onmessage = (e) => {
    const m = JSON.parse(e.data);
    open.get(m.id)?.(m.result);
  };
  let id = 0;
  const send = (method, params) =>
    new Promise((r) => {
      open.set(++id, r);
      ws.send(JSON.stringify({ id, method, params }));
    });
  await send('Emulation.setDeviceMetricsOverride', { width: 400, height: 860, deviceScaleFactor: 2, mobile: true });
  for (const [name, theme, lang] of shots) {
    // each picture starts with an empty app
    await send('Page.navigate', { url: 'about:blank' });
    await wait(200);
    await send('Storage.clearDataForOrigin', { origin: 'http://localhost:4319', storageTypes: 'all' });
    await send('Page.navigate', { url: `http://localhost:4319/?shot=${name}&theme=${theme}&lang=${lang}` });
    await wait(6000); // real time: map tiles have to load and animations to end
    const { data } = await send('Page.captureScreenshot', { format: 'png' });
    writeFileSync(`${out}/${name}.png`, Buffer.from(data, 'base64'));
    console.log('✔', `${out}/${name}.png`);
  }
  ws.close();
} finally {
  browser.kill();
  await new Promise((r) => browser.once('exit', r));
  rmSync(profile, { recursive: true, force: true, maxRetries: 5 });
  server.kill();
}
