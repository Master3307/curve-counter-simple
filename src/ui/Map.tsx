/**
 * Maps.
 * - MapPreview: tiny SVG outline of a ride (works offline, no tiles, cheap) for lists.
 * - MapPicture: that outline as a button that opens the big map.
 * - MapSheet: full-screen OpenStreetMap map (Leaflet). It is the only map that moves: a movable map
 *   inside a scrolling page catches the finger. Big buttons go from curve to curve; tapping near a
 *   curve or the track shows what happened there. Dark theme darkens the tiles. Without internet the
 *   track is drawn on a plain background.
 */
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import type { Curve } from '../logic/curves';
import { curveMetrics } from '../logic/curveMetrics';
import { distance, type Fix } from '../logic/geo';
import type { Shape } from '../logic/routes';
import { loadTrack } from '../tracking/tracks';
import { rideName, useStore, useT, type Ride } from '../store';
import { fmtDate, fmtDistance, fmtHeight, fmtSpeed, fmtTime, speedUnit } from './format';
import { Sheet } from './components';
import { IconCurveLeft, IconCurveRight } from './icons';
import { tapFeedback } from '../native';

/* ---------- preview ---------- */

export function MapPreview({
  shape,
  curves = [],
  lines,
  className = '',
}: {
  shape?: Shape;
  curves?: Curve[];
  /** several coloured lines on one common scale (route variants) */
  lines?: { shape: Shape; color: string }[];
  className?: string;
}) {
  const W = 320;
  const H = 120;
  const d = useMemo(() => {
    const all = lines?.length ? lines.map((l) => l.shape) : shape ? [shape] : [];
    const pts = all.flat();
    if (pts.length < 2) return null;
    const k = Math.cos((pts[0][0] * Math.PI) / 180);
    const xs = pts.map((p) => p[1] * k);
    const ys = pts.map((p) => -p[0]);
    const [x0, x1, y0, y1] = [Math.min(...xs), Math.max(...xs), Math.min(...ys), Math.max(...ys)];
    const s = Math.min((W - 24) / (x1 - x0 || 1e-9), (H - 24) / (y1 - y0 || 1e-9));
    const ox = (W - (x1 - x0) * s) / 2;
    const oy = (H - (y1 - y0) * s) / 2;
    const P = (lat: number, lon: number) => [ox + (lon * k - x0) * s, oy + (-lat - y0) * s];
    const path = (sh: Shape) => sh.map(([la, lo], i) => `${i ? 'L' : 'M'}${P(la, lo).map((v) => v.toFixed(1)).join(' ')}`).join('');
    const first = all[0];
    return {
      paths: all.map((sh, i) => ({ d: path(sh), color: lines?.[i]?.color })),
      start: P(first[0][0], first[0][1]),
      end: P(first[first.length - 1][0], first[first.length - 1][1]),
      dots: curves.slice(0, 200).map((c) => ({ p: P(c.lat, c.lon), dir: c.dir })),
    };
  }, [shape, curves, lines]);
  if (!d) return null;
  return (
    <svg className={`map-preview ${className}`} viewBox={`0 0 ${W} ${H}`} aria-hidden="true">
      {d.paths.map((p, i) => (
        <path key={`c${i}`} d={p.d} className="mp-casing" />
      ))}
      {d.paths.map((p, i) => (
        <path key={`l${i}`} d={p.d} className="mp-line" style={p.color ? { stroke: p.color } : undefined} />
      ))}
      {d.dots.map((x, i) => (
        <circle key={i} cx={x.p[0]} cy={x.p[1]} r="3.2" className={x.dir === 'L' ? 'mp-l' : 'mp-r'} />
      ))}
      <circle cx={d.end[0]} cy={d.end[1]} r="5" className="mp-end" />
      <circle cx={d.start[0]} cy={d.start[1]} r="5" className="mp-start" />
    </svg>
  );
}

/* ---------- interactive map ---------- */

const esc = (s: string) => s.replace(/[&<>"]/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' })[c]!);
const LEFT = '#2f6fe0';
const RIGHT = '#d6531a';
/** a tap counts for the nearest curve / track point this close (px), so nobody has to hit a small dot */
const TAP = 36;
/** from this zoom on every curve shows its arrow; further out only the coloured road */
const ARROWS_FROM = 15;

export interface MapLine {
  id: string;
  shape: [number, number][];
  color: string;
  label?: string;
}

function useTrack(ride: Ride | null) {
  const [fixes, setFixes] = useState<Fix[] | null>(null);
  useEffect(() => {
    let alive = true;
    setFixes(null);
    if (ride?.hasTrack) loadTrack(ride.id).then((f) => alive && setFixes(f));
    return () => {
      alive = false;
    };
  }, [ride?.id, ride?.hasTrack]);
  return fixes;
}

interface Point {
  fix: Fix;
  /** metres from the start */
  at: number;
}
/** What the map shows: one curve, a tapped point, or (neither) the whole ride. A new object moves the map again. */
interface Selection {
  curve?: Curve;
  point?: Point;
}

/** unsure curves are paler */
const opacityOf = (c: Curve) => (c.confidence != null && c.confidence < 0.4 ? 0.55 : 1);

const arrow = (c: Curve, big: boolean) => {
  const size = big ? 52 : 28;
  const d = c.dir === 'L' ? 'M17 21v-7a7 7 0 0 0-7-7H6M9 3L5 7l4 4' : 'M7 21v-7a7 7 0 0 1 7-7h4M15 3l4 4-4 4';
  return L.marker([c.lat, c.lon], {
    interactive: false,
    keyboard: false,
    opacity: big ? 1 : opacityOf(c),
    zIndexOffset: big ? 1000 : 0,
    icon: L.divIcon({
      className: `map-arrow ${c.dir === 'L' ? 'map-arrow-l' : 'map-arrow-r'} ${big ? 'big' : ''}`,
      iconSize: [size, size],
      html: `<svg viewBox="0 0 24 24" aria-hidden="true"><path d="${d}"/></svg>`,
    }),
  });
};

function RideMap({ ride, curves, lines, sel, onSelect }: { ride?: Ride | null; curves: Curve[]; lines?: MapLine[]; sel: Selection; onSelect: (s: Selection) => void }) {
  const t = useT();
  const el = useRef<HTMLDivElement>(null);
  const map = useRef<L.Map | null>(null);
  const bounds = useRef(L.latLngBounds([]));
  const mark = useRef<L.Layer | null>(null);
  const now = useRef(sel);
  now.current = sel;
  const fixes = useTrack(ride ?? null);

  /** marks the selection and moves the map there */
  const show = useCallback(() => {
    const m = map.current;
    if (!m) return;
    const { curve, point } = now.current;
    mark.current?.remove();
    mark.current = curve
      ? arrow(curve, true).addTo(m)
      : point
        ? L.circleMarker([point.fix.lat, point.fix.lon], { radius: 11, color: '#15171c', weight: 4, fillColor: '#fff', fillOpacity: 1, interactive: false }).addTo(m)
        : null;
    const animate = !matchMedia('(prefers-reduced-motion: reduce)').matches;
    // near enough to see the bend, far enough to see the road around it
    if (curve) m.setView([curve.lat, curve.lon], Math.min(17, Math.max(ARROWS_FROM, m.getZoom())), { animate });
    else if (!point && bounds.current.isValid()) m.fitBounds(bounds.current, { padding: [32, 32], maxZoom: 17, animate });
  }, []);

  // build the map once per ride / line set
  useEffect(() => {
    if (!el.current) return;
    const m = L.map(el.current, { zoomControl: false, boxZoom: false });
    map.current = m;
    m.setView([48, 11], 5);
    L.control.zoom({ position: 'topright', zoomInTitle: t.zoomIn, zoomOutTitle: t.zoomOut }).addTo(m);
    L.tileLayer('https://tile.openstreetmap.org/{z}/{x}/{y}.png', {
      maxZoom: 19,
      attribution: '© <a href="https://www.openstreetmap.org/copyright" target="_blank" rel="noopener">OpenStreetMap</a>',
      className: 'map-tiles',
    }).addTo(m);

    const box = (bounds.current = L.latLngBounds([]));
    for (const l of lines ?? []) {
      if (l.shape.length < 2) continue;
      const pl = L.polyline(l.shape, { color: '#15171c', weight: 9, opacity: 0.55 }).addTo(m);
      L.polyline(l.shape, { color: l.color, weight: 5 }).addTo(m);
      if (l.label) pl.bindTooltip(esc(l.label), { sticky: true });
      box.extend(pl.getBounds());
    }

    const pts: [number, number][] = fixes?.length ? fixes.map((f) => [f.lat, f.lon]) : (ride?.shape ?? []);
    if (ride && pts.length > 1) {
      const still = { interactive: false };
      box.extend(L.polyline(pts, { ...still, color: '#15171c', weight: 11, opacity: 0.65 }).addTo(m).getBounds());
      L.polyline(pts, { ...still, color: '#f2a922', weight: 6 }).addTo(m);
      // the bends themselves in the colour of their direction; without a track only a dot is known
      for (const c of curves) {
        const color = c.dir === 'L' ? LEFT : RIGHT;
        const road = fixes?.filter((f) => f.t >= c.t && f.t <= (c.endT ?? c.t)) ?? [];
        if (road.length > 1) L.polyline(road.map((f) => [f.lat, f.lon] as [number, number]), { ...still, color, weight: 7, opacity: opacityOf(c) }).addTo(m);
        else L.circleMarker([c.lat, c.lon], { ...still, radius: 5, color: '#fff', weight: 1.5, fillColor: color, fillOpacity: opacityOf(c) }).addTo(m);
      }
      for (const [p, fillColor] of [
        [pts[0], '#17803a'],
        [pts[pts.length - 1], '#c0262d'],
      ] as const)
        L.circleMarker(p, { ...still, radius: 8, color: '#fff', weight: 3, fillColor, fillOpacity: 1 }).addTo(m);

      const arrows = L.layerGroup(curves.map((c) => arrow(c, false)));
      const onZoom = () => (m.getZoom() >= ARROWS_FROM ? arrows.addTo(m) : arrows.remove());
      m.on('zoomend', onZoom);
      onZoom();

      m.on('click', (e: L.LeafletMouseEvent) => {
        const near = <T extends { lat: number; lon: number }>(list: T[]) => {
          let best: T | undefined;
          let bd = TAP;
          for (const x of list) {
            const d = m.latLngToContainerPoint([x.lat, x.lon]).distanceTo(e.containerPoint);
            if (d < bd) [bd, best] = [d, x];
          }
          return best;
        };
        const curve = near(curves);
        const fix = curve ? undefined : near(fixes ?? []);
        if (!curve && !fix) return;
        tapFeedback();
        if (curve) return onSelect({ curve });
        let at = 0;
        for (let i = 1; i < fixes!.length && fixes![i - 1] !== fix; i++) at += distance(fixes![i - 1], fixes![i]);
        onSelect({ point: { fix: fix!, at } });
      });
    }
    show();
    // turned phone → new width → show the same thing again; other size changes keep the place
    let width = el.current.clientWidth;
    const ro = new ResizeObserver(() => {
      m.invalidateSize();
      if (el.current && el.current.clientWidth !== width) {
        width = el.current.clientWidth;
        show();
      }
    });
    ro.observe(el.current);
    return () => {
      ro.disconnect();
      m.remove();
      map.current = null;
      mark.current = null;
    };
  }, [ride, curves, fixes, lines, onSelect, show, t]);

  useEffect(show, [sel, show]);

  return <div ref={el} className="ride-map" role="application" aria-label={t.map} />;
}

/** The big map: step through the curves with two large buttons, everything about one in a fixed panel. */
export function MapSheet({ ride, lines, title, start, onClose }: { ride?: Ride | null; lines?: MapLine[]; title?: string; start?: Curve; onClose: () => void }) {
  const t = useT();
  const lang = useStore((s) => s.settings.lang);
  const [sel, setSel] = useState<Selection>({ curve: start });
  const curves = useMemo(() => [...(ride?.curves ?? [])].sort((a, b) => a.t - b.t), [ride?.curves]);
  const i = sel.curve ? curves.findIndex((c) => c.t === sel.curve!.t) : -1;
  const go = (n: number) => {
    tapFeedback();
    setSel({ curve: curves[n] });
  };
  return (
    <Sheet title={title ?? (ride ? (rideName(ride) ?? fmtDate(ride.startedAt, lang)) : t.map)} onClose={onClose} full>
      <div className="map-area">
        <RideMap ride={ride} curves={curves} lines={lines} sel={sel} onSelect={setSel} />
        <button
          className="btn map-whole"
          onClick={() => {
            tapFeedback();
            setSel({});
          }}
        >
          {t.mapWhole}
        </button>
      </div>
      {ride && curves.length > 0 && (
        <div className="map-panel">
          <div className="map-info" role="status">
            {sel.curve ? <CurveInfo curve={sel.curve} title={t.curveOf(i + 1, curves.length)} ride={ride} /> : sel.point ? <PointInfo point={sel.point} ride={ride} /> : (
              <>
                <b>{`${curves.length} ${t.curves}`}</b>
                <span>{t.mapHint}</span>
              </>
            )}
          </div>
          {sel.curve && <CurveExtra curve={sel.curve} ride={ride} />}
          <div className="map-steps">
            <button className="btn btn-plain" disabled={i < 1} onClick={() => go(i - 1)}>
              ◀ {t.back}
            </button>
            <button className="btn btn-go" disabled={i === curves.length - 1} onClick={() => go(i + 1)}>
              {t.next} ▶
            </button>
          </div>
        </div>
      )}
    </Sheet>
  );
}

function CurveInfo({ curve: c, title, ride }: { curve: Curve; title: string; ride: Ride }) {
  const t = useT();
  const units = useStore((s) => s.settings.units);
  const m = curveMetrics(c);
  const ridden = ride.source !== 'route';
  return (
    <>
      <span>{title}</span>
      <b className={c.dir === 'L' ? 'lr-left' : 'lr-right'}>
        {c.dir === 'L' ? <IconCurveLeft /> : <IconCurveRight />} {c.dir === 'L' ? t.left : t.right}, {t.strength[m.strength].toLowerCase()}
      </b>
      {ridden && (
        <span>
          {fmtSpeed(c.avgSpeed, units)} {speedUnit(units)}
        </span>
      )}
    </>
  );
}

function CurveExtra({ curve: c, ride }: { curve: Curve; ride: Ride }) {
  const t = useT();
  const lang = useStore((s) => s.settings.lang);
  const lean = curveMetrics(c).leanDeg;
  const ridden = ride.source !== 'route';
  const conf = c.confidence == null ? null : c.confidence >= 0.66 ? t.confSure : c.confidence >= 0.4 ? t.confLikely : t.confUnsure;
  const parts = [
    `${c.angle}°${c.wide ? ` ${t.wideCurve}` : ''}`,
    ridden && fmtTime(c.t, lang),
    ridden && lean != null && `${t.leanApprox} ${Math.round(lean)}°`,
    conf && `${t.confidence}: ${conf}`,
  ];
  return <div className="map-extra">{parts.filter(Boolean).join(' · ')}</div>;
}

function PointInfo({ point: { fix: f, at }, ride }: { point: Point; ride: Ride }) {
  const t = useT();
  const { units, lang } = useStore((s) => s.settings);
  const ridden = ride.source !== 'route';
  return (
    <>
      {ridden && (
        <b>
          {fmtTime(f.t, lang)}
          {f.speed != null && ` · ${fmtSpeed(f.speed, units)} ${speedUnit(units)}`}
        </b>
      )}
      <span>
        {t.fromStart}: {fmtDistance(at, units, lang)}
        {f.alt != null && ` · ${t.height}: ${fmtHeight(f.alt, units, lang)}`}
      </span>
    </>
  );
}

/** Small picture of a ride or route; tapping it opens the big map. */
export function MapPicture({ ride, lines, title }: { ride?: Ride; lines?: MapLine[]; title?: string }) {
  const t = useT();
  const [open, setOpen] = useState(false);
  return (
    <>
      <button className="preview-btn" aria-label={t.mapBig} onClick={() => setOpen(true)}>
        <MapPreview shape={ride?.shape} curves={ride?.curves} lines={lines} />
        <span className="preview-tag">⤢ {t.map}</span>
      </button>
      {open && <MapSheet ride={ride} lines={lines} title={title} onClose={() => setOpen(false)} />}
    </>
  );
}
