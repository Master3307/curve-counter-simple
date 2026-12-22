/**
 * Renders a ride as a square PNG for sharing, looking like a ride card in the app, in the light or
 * dark colours the app is showing right now: name, left / all / right in large numbers, mountains, and a map card
 * (OpenStreetMap tiles when online, a plain grid when not) with every bend in its colour.
 */
import type { Curve } from '../logic/curves';
import type { Fix } from '../logic/geo';

export interface MapImageInput {
  title: string;
  subtitle: string;
  left: number;
  right: number;
  /** with times the bends themselves are coloured, without only a dot per curve */
  fixes: { lat: number; lon: number; t?: number }[];
  curves: Curve[];
  labels: { left: string; curves: string; right: string; brand: string };
}

const SIZE = 1080;
/** the map card */
const MAP = { x: 36, y: 332, w: SIZE - 72, h: SIZE - 332 - 36 };
// curve colours of the big map, same in light and dark
const BEND = { L: '#2f6fe0', R: '#d6531a' };
const font = (weight: number, px: number) => `${weight} ${px}px "Atkinson Hyperlegible Next", system-ui, sans-serif`;
// same arrows and ridges as icons.tsx / Scenery.tsx (ridges reach down behind the map card)
const ARROW = { L: 'M17 21v-7a7 7 0 0 0-7-7H6M9 3L5 7l4 4', R: 'M7 21v-7a7 7 0 0 1 7-7h4M15 3l4 4-4 4' };
const RIDGE_FAR = 'M0 120 L30 92 L52 104 L88 60 L118 92 L150 70 L186 98 L222 52 L258 90 L290 74 L326 100 L360 66 L400 96 V500 H0Z';
const RIDGE_NEAR = 'M0 132 C40 110 70 118 104 104 C140 90 170 116 206 108 C246 98 270 86 306 102 C340 116 370 104 400 110 V500 H0Z';
const TILE = 256;

const worldXY = (lat: number, lon: number, z: number) => {
  const n = 2 ** z * TILE;
  const s = Math.sin((lat * Math.PI) / 180);
  return { x: ((lon + 180) / 360) * n, y: (0.5 - Math.log((1 + s) / (1 - s)) / (4 * Math.PI)) * n };
};

/** The app's current colours (styles.css), so light / dark follows the user's setting. */
function colours() {
  const css = getComputedStyle(document.documentElement);
  const v = (name: string) => css.getPropertyValue(name).trim();
  return {
    dark: css.colorScheme === 'dark',
    bg: v('--bg'),
    surface: v('--surface'),
    surface2: v('--surface-2'),
    ink: v('--ink'),
    muted: v('--muted'),
    line: v('--line'),
    left: v('--left'),
    right: v('--right'),
    sun: v('--sky-sun'),
    far: v('--mountain-far'),
    near: v('--mountain-mid'),
  };
}

/** Light map tile → dark: turns the lightness around, keeps the hue. (Canvas filters don't work on iPhones.) */
function darkTile(img: HTMLImageElement): HTMLCanvasElement {
  const c = document.createElement('canvas');
  c.width = c.height = TILE;
  const ctx = c.getContext('2d')!;
  ctx.drawImage(img, 0, 0, TILE, TILE);
  const data = ctx.getImageData(0, 0, TILE, TILE);
  const d = data.data;
  for (let i = 0; i < d.length; i += 4) {
    const shift = 255 - Math.max(d[i], d[i + 1], d[i + 2]) - Math.min(d[i], d[i + 1], d[i + 2]);
    for (let k = i; k < i + 3; k++) d[k] = (d[k] + shift) * 0.85 + 14;
  }
  ctx.putImageData(data, 0, 0);
  return c;
}

function loadTile(z: number, x: number, y: number): Promise<HTMLImageElement | null> {
  return new Promise((resolve) => {
    const img = new Image();
    img.crossOrigin = 'anonymous';
    const timer = setTimeout(() => resolve(null), 6000);
    img.onload = () => {
      clearTimeout(timer);
      resolve(img);
    };
    img.onerror = () => {
      clearTimeout(timer);
      resolve(null);
    };
    img.src = `https://tile.openstreetmap.org/${z}/${x}/${y}.png`;
  });
}

/** Returns a PNG data URL. */
export async function renderMapImage(input: MapImageInput, withTiles = true): Promise<string> {
  const canvas = document.createElement('canvas');
  canvas.width = SIZE;
  canvas.height = SIZE;
  const ctx = canvas.getContext('2d')!;
  const C = colours();
  // canvas text does not wait for web fonts
  await Promise.all([600, 800].map((w) => document.fonts.load(font(w, 48)))).catch(() => {});

  const text = (str: string, x: number, y: number, weight: number, px: number, color: string, align: CanvasTextAlign = 'left') => {
    ctx.font = font(weight, px);
    ctx.fillStyle = color;
    ctx.textAlign = align;
    ctx.fillText(str, x, y);
  };
  const fill = (d: string, color: string, x: number, y: number, scaleX: number, scaleY: number) => {
    ctx.save();
    ctx.translate(x, y);
    ctx.scale(scaleX, scaleY);
    ctx.fillStyle = color;
    ctx.fill(new Path2D(d));
    ctx.restore();
  };

  // page: calm background like in the app
  ctx.fillStyle = C.bg;
  ctx.fillRect(0, 0, SIZE, SIZE);
  ctx.globalAlpha = C.dark ? 0.12 : 0.45;
  ctx.fillStyle = C.sun;
  ctx.beginPath();
  ctx.arc(930, 100, 62, 0, Math.PI * 2);
  ctx.fill();
  ctx.globalAlpha = C.dark ? 1 : 0.5;
  fill(RIDGE_FAR, C.far, 0, 60, SIZE / 400, 2.4);
  fill(RIDGE_NEAR, C.near, 0, 60, SIZE / 400, 2.4);
  ctx.globalAlpha = 1;

  // name: smaller when long, cut with "…" when very long
  let title = input.title;
  let px = 60;
  const width = () => ((ctx.font = font(800, px)), ctx.measureText(title).width);
  while (px > 42 && width() > SIZE - 96) px -= 2;
  while (width() > SIZE - 96) title = `${title.replace(/…$/, '').slice(0, -1).trimEnd()}…`;
  text(title, 48, 88, 800, px, C.ink);
  text(input.subtitle, 48, 138, 600, 32, C.muted);

  // left · all · right
  const arrow = (dir: 'L' | 'R', x: number) => {
    ctx.save();
    ctx.translate(x, 182);
    ctx.scale(3, 3);
    ctx.strokeStyle = dir === 'L' ? C.left : C.right;
    ctx.lineWidth = 2.6;
    ctx.lineCap = ctx.lineJoin = 'round';
    ctx.stroke(new Path2D(ARROW[dir]));
    ctx.restore();
  };
  arrow('L', 36);
  text(String(input.left), 120, 252, 800, 92, C.left);
  text(String(input.left + input.right), SIZE / 2, 252, 800, 92, C.ink, 'center');
  text(String(input.right), SIZE - 120, 252, 800, 92, C.right, 'right');
  arrow('R', SIZE - 108);
  text(input.labels.left, 48, 300, 700, 32, C.left);
  text(input.labels.curves, SIZE / 2, 300, 700, 32, C.muted, 'center');
  text(input.labels.right, SIZE - 48, 300, 700, 32, C.right, 'right');

  // map card
  const card = new Path2D();
  card.roundRect(MAP.x, MAP.y, MAP.w, MAP.h, 44);
  ctx.save();
  ctx.shadowColor = 'rgba(20, 20, 10, 0.18)';
  ctx.shadowBlur = 36;
  ctx.shadowOffsetY = 10;
  ctx.fillStyle = C.surface2;
  ctx.fill(card);
  ctx.restore();
  ctx.save();
  ctx.clip(card);

  const pts = input.fixes.length ? input.fixes : [{ lat: 0, lon: 0 }];
  let [n, so, e, w] = [-90, 90, -180, 180];
  for (const p of pts) {
    n = Math.max(n, p.lat);
    so = Math.min(so, p.lat);
    e = Math.max(e, p.lon);
    w = Math.min(w, p.lon);
  }
  const pad = 70;
  let z = 17;
  for (; z > 2; z--) {
    const a = worldXY(n, w, z);
    const b = worldXY(so, e, z);
    if (b.x - a.x <= MAP.w - 2 * pad && b.y - a.y <= MAP.h - 2 * pad) break;
  }
  const a = worldXY(n, w, z);
  const b = worldXY(so, e, z);
  // whole pixels: no seams between tiles
  const ox = Math.round((a.x + b.x) / 2 - (MAP.x + MAP.w / 2));
  const oy = Math.round((a.y + b.y) / 2 - (MAP.y + MAP.h / 2));
  const P = (lat: number, lon: number) => {
    const q = worldXY(lat, lon, z);
    return [q.x - ox, q.y - oy] as const;
  };

  let tiles = false;
  if (withTiles && navigator.onLine !== false) {
    const jobs: Promise<void>[] = [];
    for (let tx = Math.floor((ox + MAP.x) / TILE); tx <= Math.floor((ox + MAP.x + MAP.w) / TILE); tx++)
      for (let ty = Math.floor((oy + MAP.y) / TILE); ty <= Math.floor((oy + MAP.y + MAP.h) / TILE); ty++)
        jobs.push(
          loadTile(z, tx, ty).then((img) => {
            if (img) {
              ctx.drawImage(C.dark ? darkTile(img) : img, tx * TILE - ox, ty * TILE - oy);
              tiles = true;
            }
          }),
        );
    try {
      await Promise.all(jobs);
    } catch {
      // pixels of a tile without CORS can't be read → draw again without the map
      return renderMapImage(input, false);
    }
  }
  if (tiles) {
    // a little paler, so the ride stands out
    ctx.fillStyle = C.dark ? 'rgba(0,0,0,0.15)' : 'rgba(255,255,255,0.22)';
    ctx.fillRect(MAP.x, MAP.y, MAP.w, MAP.h);
  } else {
    ctx.strokeStyle = C.line;
    ctx.lineWidth = 2;
    ctx.beginPath();
    for (let x = MAP.x + 72; x < MAP.x + MAP.w; x += 72) {
      ctx.moveTo(x, MAP.y);
      ctx.lineTo(x, MAP.y + MAP.h);
    }
    for (let y = MAP.y + 72; y < MAP.y + MAP.h; y += 72) {
      ctx.moveTo(MAP.x, y);
      ctx.lineTo(MAP.x + MAP.w, y);
    }
    ctx.stroke();
  }

  const line = (list: { lat: number; lon: number }[], color: string, lineWidth: number) => {
    ctx.beginPath();
    for (const p of list) ctx.lineTo(...P(p.lat, p.lon));
    ctx.strokeStyle = color;
    ctx.lineWidth = lineWidth;
    ctx.stroke();
  };
  const dot = (p: { lat: number; lon: number }, color: string, radius: number, ring: number) => {
    ctx.beginPath();
    ctx.arc(...P(p.lat, p.lon), radius, 0, Math.PI * 2);
    ctx.fillStyle = color;
    ctx.fill();
    ctx.lineWidth = ring;
    ctx.strokeStyle = '#fff';
    ctx.stroke();
  };
  ctx.lineJoin = 'round';
  ctx.lineCap = 'round';
  line(pts, '#15171a', 20);
  line(pts, '#f2a922', 12);
  for (const c of input.curves) {
    const bend = pts.filter((p) => p.t != null && p.t >= c.t && p.t <= (c.endT ?? c.t));
    if (bend.length > 1) line(bend, BEND[c.dir], 13);
    else dot(c, BEND[c.dir], 10, 3);
  }
  dot(pts[pts.length - 1], '#c0262d', 17, 6);
  dot(pts[0], '#17803a', 17, 6);

  // credit pill, like on the map in the app
  const brand = input.labels.brand + (tiles ? ' · © OpenStreetMap' : '');
  ctx.font = font(700, 26);
  const bw = ctx.measureText(brand).width + 44;
  const [bx, by] = [MAP.x + MAP.w - bw - 20, MAP.y + MAP.h - 68];
  const pill = new Path2D();
  pill.roundRect(bx, by, bw, 48, 24);
  ctx.fillStyle = C.surface;
  ctx.fill(pill);
  text(brand, bx + 22, by + 33, 700, 26, C.ink);
  ctx.restore();

  try {
    return canvas.toDataURL('image/png');
  } catch {
    // tiles without CORS made the canvas unreadable → draw again without them
    return withTiles ? renderMapImage(input, false) : '';
  }
}

export type { Fix };
