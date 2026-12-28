// The Android app behind the page (feature/world WorldApi.kt). In the app `window.chessmind` is a message port that only this page
// can reach; anywhere else `app.on` is false and the page looks after itself, with its own small search and the browser's storage.
const port = window.chessmind, waiting = new Map(), heard = {}; let n = 0;
export const app = {
  on: !!port, boot: null,
  /** Asks the app something. Rejects if the app can't do it. */
  call(op, d = {}) { return new Promise((res, rej) => { const id = ++n; waiting.set(id, { res, rej }); port.postMessage(JSON.stringify({ id, op, ...d })); }); },
  /** Tells the app something; no answer needed. */
  send(op, d = {}) { if (port) port.postMessage(JSON.stringify({ id: 0, op, ...d })); },
  hear(ev, f) { heard[ev] = f; },
};
if (port) {
  port.onmessage = e => { const m = JSON.parse(e.data); if (m.ev) return heard[m.ev]?.(m.d); const w = waiting.get(m.id); waiting.delete(m.id); if (w) m.e ? w.rej(new Error(m.e)) : w.res(m.r); };
  document.body.classList.add('app');
  // If the page breaks before it's up (no WebGL, say), the app offers the classic screens straight away.
  const broken = () => app.send('failed'); addEventListener('error', broken); addEventListener('unhandledrejection', broken); app.up = () => { removeEventListener('error', broken); removeEventListener('unhandledrejection', broken); app.send('ready'); };
  app.boot = await app.call('boot');
}
