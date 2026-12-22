import { describe, expect, it } from 'vitest';
import { DEFAULT_SETTINGS, type Ride } from './store';
import { widgetState } from './widgets';

const ride = (id: string, startedAt: number, left: number, right: number, more: Partial<Ride> = {}): Ride => ({
  id, startedAt, endedAt: startedAt + 1000, mode: 'manual', left, right, distanceM: 10_000, movingS: 1, avgSpeed: 1, topSpeed: 1, curves: [], ...more,
});
const base = { phase: 'off' as const, rides: [] as Ride[], activeId: null, settings: DEFAULT_SETTINGS, edition: 'dev' as const, license: { used: 0, unlocked: false } };

describe('widgetState', () => {
  it('works without any ride', () => {
    const w = widgetState(base, 0);
    expect(w.Last).toMatchObject({ title: 'Noch keine Fahrten', left: 0, shape: [] });
    expect(w.Start).toMatchObject({ action: 'start', look: 'go' });
    expect(w.Ride).not.toHaveProperty('at');
  });

  it('keeps the running ride and planned routes out of "last" and the totals', () => {
    const rides = [ride('now', 900, 3, 4, { endedAt: null }), ride('plan', 800, 50, 50, { source: 'route' }), ride('old', 100, 1, 1), ride('new', 500, 10, 5, { name: 'Pass' })];
    const w = widgetState({ ...base, phase: 'riding', activeId: 'now', rides }, 95_000);
    expect(w.Ride).toMatchObject({ left: 3, right: 4, title: 'Fahrt läuft · 0:01 h', at: 90_000 });
    expect(w.Last).toMatchObject({ title: 'Pass', left: 10, right: 5 });
    expect(w.All).toMatchObject({ left: 11, right: 6 });
    expect(w.Start).toMatchObject({ action: 'stop', look: 'stop' });
  });

  it('follows the settings', () => {
    const w = widgetState({ ...base, rides: [ride('a', 1, 1, 2)], settings: { ...DEFAULT_SETTINGS, lang: 'en', units: 'imperial', theme: 'dark', textScale: 1.3, scenery: false } }, 0);
    expect(w.look).toEqual({ theme: 'dark', textScale: 1.3, scenery: false });
    expect(w.words.left).toBe('Left');
    expect(w.All).toMatchObject({ title: 'My curves', sub: '1 ride · 6.2 mi' });
  });

  it('counts only this year for the year widget', () => {
    const at = (y: number) => new Date(y, 5, 1).getTime();
    const w = widgetState({ ...base, rides: [ride('a', at(2026), 5, 1), ride('b', at(2025), 9, 9)] }, at(2026) + 1);
    expect(w.Year).toMatchObject({ left: 5, right: 1 });
    expect(w.All).toMatchObject({ left: 14, right: 10 });
  });

  it('shows the lock when the free rides are used up', () => {
    expect(widgetState({ ...base, edition: 'store', license: { used: 2, unlocked: false } }, 0).Start.button).toContain('🔒');
  });
});
