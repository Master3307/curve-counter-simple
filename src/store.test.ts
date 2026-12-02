import { vi } from 'vitest';

vi.mock('@capacitor/preferences', () => ({
  Preferences: { get: async () => ({ value: null }), set: async () => {}, remove: async () => {} },
}));

const { useStore } = await import('./store');
const migrate = useStore.persist.getOptions().migrate!;

describe('store migration', () => {
  it('v2 → v3 keeps the rides and turns the watch copy off', async () => {
    const ride = { id: 'r1', startedAt: 1, left: 3, right: 4 };
    const out = (await migrate({ rides: [ride], settings: { watch: true, lang: 'de' } }, 2)) as any;
    expect(out.rides).toEqual([ride]);
    expect(out.settings).toEqual({ watch: false, lang: 'de' });
  });

  it('survives empty or settings-less saved state', async () => {
    expect(await migrate(null, 2)).toBeNull();
    expect(await migrate({ rides: [] }, 2)).toEqual({ rides: [] });
  });
});
