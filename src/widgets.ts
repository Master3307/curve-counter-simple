/**
 * Home screen widgets (Android). The app writes ready-made texts and numbers, the native side
 * (android/…/tracking/RideWidget.java, WidgetArt.java) only draws them, so language, units, colours,
 * text size and the mountain picture always follow the settings, also while the app is closed.
 */
import { Capacitor, registerPlugin } from '@capacitor/core';
import { STRINGS } from './i18n/strings';
import { canRide, rideName, useStore, type State, type TextScale } from './store';
import { pressRideButton } from './ui/rideButton';
import { fmtDate, fmtDistance, fmtDuration } from './ui/format';

export type WidgetKind = 'Start' | 'Ride' | 'Last' | 'All';
export const WIDGETS: WidgetKind[] = ['Start', 'Ride', 'Last', 'All'];

/** Own settings of one widget. Anything missing follows the app's settings. */
export interface WidgetOptions {
  theme?: 'light' | 'dark';
  textScale?: TextScale;
  /** mountains */
  scenery?: boolean;
  /** see-through background */
  clear?: boolean;
  /** the optional part: rides button (Start), start button (Ride), map (Last) */
  extra?: boolean;
  /** All: only this year */
  year?: boolean;
}
/** A widget on the home screen, w × h in dp */
export interface PlacedWidget {
  id: number;
  kind: WidgetKind;
  w: number;
  h: number;
  options: WidgetOptions;
}

interface WidgetsPlugin {
  /** state = JSON of widgetState() */
  set(options: { state: string }): Promise<void>;
  /** the widget button that opened the app, once */
  take(): Promise<{ action?: string }>;
  list(): Promise<{ widgets: PlacedWidget[] }>;
  options(options: { id: number; options: WidgetOptions }): Promise<void>;
  preview(options: { kind: WidgetKind; options: WidgetOptions; w: number; h: number }): Promise<{ url: string }>;
  /** asks the phone to put a widget on the home screen */
  pin(options: { kind: WidgetKind }): Promise<{ asked: boolean }>;
  addListener(event: 'action', cb: () => void): Promise<{ remove(): Promise<void> }>;
}
export const Widgets = registerPlugin<WidgetsPlugin>('Widgets');

export function widgetState(s: Pick<State, 'phase' | 'rides' | 'activeId' | 'settings' | 'edition' | 'license'>, now: number) {
  const { lang, units, theme, textScale, scenery } = s.settings;
  const t = STRINGS[lang];
  const riding = s.phase === 'riding';
  const active = s.rides.find((r) => r.id === s.activeId);
  // planned routes were never ridden
  const done = s.rides.filter((r) => r.id !== s.activeId && r.endedAt != null && r.source !== 'route');
  const last = done.reduce<(typeof done)[number] | null>((a, r) => (!a || r.startedAt > a.startedAt ? r : a), null);
  const together = (title: string, list: typeof done) => {
    const sum = (f: (r: (typeof done)[number]) => number) => list.reduce((n, r) => n + f(r), 0);
    return {
      title,
      left: sum((r) => r.left),
      right: sum((r) => r.right),
      sub: list.length ? `${t.rides(list.length)} · ${fmtDistance(sum((r) => r.distanceM), units, lang)}` : t.widgetNoRides,
    };
  };
  const year = new Date(now).getFullYear();
  const elapsed = riding && active ? fmtDuration(now - active.startedAt) : fmtDuration(0);
  const status = {
    title: riding ? t.statusRiding(elapsed) : s.phase === 'armed' ? t.widgetArmed : t.widgetIdle,
    dot: riding ? 'go' : s.phase === 'armed' ? 'ready' : 'off',
  };
  return {
    look: { theme, textScale, scenery },
    words: { left: t.left, right: t.right, curves: t.curves, total: t.total, time: t.rideTime, distance: t.distance },
    Start: {
      button: riding ? t.stop : s.phase === 'armed' ? t.cancelReady : canRide(s) ? t.start : `🔒 ${t.unlock}`,
      look: riding ? 'stop' : s.phase === 'armed' ? 'ready' : 'go',
      action: riding || s.phase === 'armed' ? 'stop' : 'start',
      rides: t.tabRides,
      status,
    },
    Ride: {
      ...status,
      left: active?.left ?? 0,
      right: active?.right ?? 0,
      time: elapsed,
      distance: fmtDistance(active?.distanceM ?? 0, units, lang),
      // tells the widget when its numbers got old
      ...(riding && active ? { at: Math.floor(now / 30_000) * 30_000, stale: t.widgetStale } : {}),
    },
    Last: {
      title: last ? (rideName(last) ?? fmtDate(last.startedAt, lang)) : t.widgetNoRides,
      sub: last ? `${rideName(last) ? `${fmtDate(last.startedAt, lang)} · ` : ''}${fmtDistance(last.distanceM, units, lang)}` : '',
      left: last?.left ?? 0,
      right: last?.right ?? 0,
      shape: last?.shape ?? [],
      // -1 = left, 1 = right, for the coloured dots; too many would only hide the road
      dots: last && last.curves.length <= 80 ? last.curves.map((c) => [c.lat, c.lon, c.dir === 'L' ? -1 : 1]) : [],
    },
    All: together(t.widgetNames.All, done),
    Year: together(t.widgetYear(year), done.filter((r) => new Date(r.startedAt).getFullYear() === year)),
  };
}

async function runAction() {
  const { action } = await Widgets.take();
  const s = useStore.getState();
  if (!action || !s.settings.onboarded) return;
  if (action.startsWith('edit ')) {
    s.setTab('settings');
    s.openWidgets(Number(action.slice(5)));
    return;
  }
  s.setTab(action === 'rides' ? 'rides' : 'ride');
  const active = s.phase === 'riding' || s.phase === 'armed';
  // a widget that shows an old state must never do the opposite of what its button says
  if ((action === 'start' && !active) || (action === 'stop' && active)) await pressRideButton();
}

let watching = false;
/** Keeps the widgets up to date and runs their buttons. Call after the engine has started. */
export function watchWidgets() {
  if (watching || Capacitor.getPlatform() !== 'android') return;
  watching = true;
  let sent = '';
  const push = () => {
    const state = JSON.stringify(widgetState(useStore.getState(), Date.now()));
    if (state === sent) return;
    sent = state;
    Widgets.set({ state }).catch(() => {});
  };
  push();
  useStore.subscribe(push);
  setInterval(push, 30_000); // standing still: nothing changes, but the numbers are still fresh
  void Widgets.addListener('action', () => void runAction());
  void runAction();
}
