const { chromium } = require('playwright');
const fs = require('fs');
const D = process.argv[2], marker = process.argv[3] === "marker";
(async () => {
  const b = await chromium.launch({ args: ['--use-angle=swiftshader', '--enable-unsafe-swiftshader', '--ignore-gpu-blocklist'] });
  const pg = await b.newPage();
  pg.on('console', m => console.log('CONSOLE', m.text().slice(0, 200)));
  pg.on('pageerror', e => console.log('PAGEERR', e.message));
  await pg.goto('file://' + D + '/env.html');
  const W = 1024, H = 512;
  const px = await pg.evaluate(([W, H, m]) => window.makeEnv(W, H, m), [W, H, marker]);
  // Radiance RGBE, top row first (WebGL rows start at the bottom).
  const rows = [];
  let max = 0;
  for (let y = H - 1; y >= 0; y--) {
    const row = Buffer.alloc(W * 4);
    for (let x = 0; x < W; x++) {
      const i = (y * W + x) * 4; const r = px[i], g = px[i + 1], bl = px[i + 2];
      const v = Math.max(r, g, bl); max = Math.max(max, v);
      if (v < 1e-32) continue;
      const e = Math.ceil(Math.log2(v)); const f = 256 / Math.pow(2, e) * (255.999 / 256);
      row[x * 4] = Math.min(255, r * f); row[x * 4 + 1] = Math.min(255, g * f); row[x * 4 + 2] = Math.min(255, bl * f); row[x * 4 + 3] = e + 128;
    }
    rows.push(row);
  }
  const head = `#?RADIANCE\nFORMAT=32-bit_rle_rgbe\n\n-Y ${H} +X ${W}\n`;
  fs.writeFileSync(D + (marker ? '/room_marker.hdr' : '/room.hdr'), Buffer.concat([Buffer.from(head), ...rows]));
  console.log('max radiance', max);
  await b.close();
})();
