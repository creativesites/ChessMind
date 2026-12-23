// ChessMind prototype v5: an original flat piece set, drawn as SVG on a 100 x 100 grid. Every piece shares one plinth,
// one collar and one light direction (from the left), so the set reads as a family at any size.
(function (root) {
  'use strict';
  const TONES = {
    w: { fill: '#fbfaf8', shade: '#dedbd5', line: '#3a3a3f', detail: '#3a3a3f' },
    b: { fill: '#48484e', shade: '#2e2e33', line: '#17171a', detail: '#e8e8ec' }
  };

  const plinth = 'M25 80 H75 C78.3 80 80 82 80 85 V87 C80 89.8 78.6 91 76 91 H24 C21.4 91 20 89.8 20 87 V85 C20 82 21.7 80 25 80 Z';
  const collar = (x, y, w, h = 7) => `M${x + h / 2} ${y} H${x + w - h / 2} a${h / 2} ${h / 2} 0 0 1 0 ${h} H${x + h / 2} a${h / 2} ${h / 2} 0 0 1 0 ${-h} Z`;
  const circle = (cx, cy, r) => `M${cx - r} ${cy} a${r} ${r} 0 1 0 ${2 * r} 0 a${r} ${r} 0 1 0 ${-2 * r} 0 Z`;

  // Each piece: solid shapes back to front, then optional line details.
  const SHAPES = {
    p: {
      solids: [
        'M42 49 C42 62 37 71 29 80 H71 C63 71 58 62 58 49 Z',
        plinth,
        collar(34, 44, 32),
        circle(50, 32, 14)
      ]
    },
    r: {
      solids: [
        'M36 40 C36 56 34 68 29 80 H71 C66 68 64 56 64 40 Z',
        plinth,
        'M27 19 H37 V27 H45 V19 H55 V27 H63 V19 H73 V34 C73 36 72 37.4 70.4 38.4 L66 42 H34 L29.6 38.4 C28 37.4 27 36 27 34 Z'
      ],
      lines: ['M34 42 H66']
    },
    n: {
      solids: [
        'M31 80 C31 67 41 61 47 53 C49.5 50 50.5 47 49.5 45 C45 49 40 50.5 36 50.5 C33 51 31.5 55 28 55.5 C22.5 56 18.5 50 20.5 45 C25 39 31 31 36.5 24.5 C39 21.5 40.5 17.5 40 11.5 C45 13 49 16.5 51 20 C53.5 16 57 13.5 61 12.5 C61.5 16 61.5 19 62 21.5 C73 27.5 77.5 40 76.5 54 C75.6 66 70 71 71 80 Z',
        plinth
      ],
      lines: ['M62 25 C69 36 70 50 64 61'],
      dots: [circle(40.5, 31.5, 3), circle(25.5, 48.5, 1.7)]
    },
    b: {
      solids: [
        'M41 58 C41 67 36 73 29 80 H71 C64 73 59 67 59 58 Z',
        plinth,
        'M50 18 C61 25 68 34.5 67 43.5 C66.2 50.5 62 54 59 57 H41 C38 54 33.8 50.5 33 43.5 C32 34.5 39 25 50 18 Z',
        collar(33, 56, 34),
        circle(50, 14, 5.5)
      ],
      lines: ['M57.5 28 L47 42.5']
    },
    q: {
      solids: [
        'M37 62 C37 69 33 75 28 80 H72 C67 75 63 69 63 62 Z',
        plinth,
        'M31 61 L21.5 31.5 L35 45 L35.5 23 L45 42 L50 19 L55 42 L64.5 23 L65 45 L78.5 31.5 L69 61 Z',
        collar(29, 58, 42),
        circle(21, 29, 4.8), circle(35, 20.5, 4.8), circle(50, 15.5, 4.8), circle(65, 20.5, 4.8), circle(79, 29, 4.8)
      ]
    },
    k: {
      solids: [
        'M37 67 C37 72 33 76 28 80 H72 C67 76 63 72 63 67 Z',
        plinth,
        'M47 8 H53 V15 H60 V21 H53 V31 H47 V21 H40 V15 H47 Z',
        'M35 65 C31 58 20.5 54.5 20.5 43.5 C20.5 34.5 28 30 35 31.5 C40 32.6 43 35 44.5 37 C43 30.5 46 27 50 27 C54 27 57 30.5 55.5 37 C57 35 60 32.6 65 31.5 C72 30 79.5 34.5 79.5 43.5 C79.5 54.5 69 58 65 65 Z',
        collar(30, 62, 40)
      ],
      lines: ['M50 40 V60']
    }
  };

  function svg(type, color) {
    const t = TONES[color], s = SHAPES[type];
    let out = '';
    s.solids.forEach((d, i) => {
      const clip = `c${i}`;
      // Fill, then the right-hand shade clipped to the shape, then the outline on top.
      out += `<clipPath id="${clip}"><path d="${d}"/></clipPath><path d="${d}" fill="${t.fill}"/>` +
        `<rect x="54" y="0" width="46" height="100" fill="${t.shade}" clip-path="url(#${clip})"/>` +
        `<path d="${d}" fill="none" stroke="${t.line}" stroke-width="2.6" stroke-linejoin="round"/>`;
    });
    for (const d of s.lines || []) out += `<path d="${d}" fill="none" stroke="${t.detail}" stroke-width="2.6" stroke-linecap="round"/>`;
    for (const d of s.dots || []) out += `<path d="${d}" fill="${t.detail}"/>`;
    return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 100 100" width="200" height="200">${out}</svg>`;
  }

  const cache = {};
  const TYPES = 'pnbrqk';
  // Piece value (+1..+6 white, -1..-6 black) to an image URL.
  function src(v) {
    if (!cache[v]) cache[v] = 'data:image/svg+xml,' + encodeURIComponent(svg(TYPES[Math.abs(v) - 1], v > 0 ? 'w' : 'b'));
    return cache[v];
  }

  root.Pieces = { src, svg };
})(typeof window !== 'undefined' ? window : globalThis);
