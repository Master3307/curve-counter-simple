/**
 * The one-time unlock (store edition): 2 free rides, then a single in-app purchase through
 * Google Play Billing / StoreKit 2. Native code: tracking/StorePlugin.java, ios/App/App/SceneDelegate.swift.
 * The dev edition (GitHub Releases, browser) never asks the store and has no limits.
 */
import { Capacitor, registerPlugin } from '@capacitor/core';
import { useStore, type Edition } from './store';

interface BuyResult {
  owned: boolean;
  cancelled?: boolean;
  pending?: boolean;
}

interface StorePlugin {
  info(): Promise<{ edition: Edition }>;
  /** localized price, null when the store doesn't know the product (yet) */
  product(): Promise<{ price: string | null }>;
  buy(): Promise<BuyResult>;
  owned(): Promise<{ owned: boolean }>;
  restore(): Promise<{ owned: boolean }>;
  addListener(event: 'owned', cb: (r: { owned: boolean }) => void): Promise<{ remove(): Promise<void> }>;
}

const Store = registerPlugin<StorePlugin>('Store');
const st = () => useStore.getState();

/** Asks the native app which edition it is, then the store whether the unlock is owned. */
export async function initPurchase() {
  if (!Capacitor.isNativePlatform()) {
    useStore.setState({ edition: 'dev' });
    return;
  }
  const edition = await Store.info()
    .then((r) => r.edition)
    .catch(() => 'store' as const);
  useStore.setState({ edition });
  if (edition !== 'store') return;
  void Store.addListener('owned', (r) => r.owned && st().setLicense({ unlocked: true }));
  await refresh();
}

/** Fresh price and ownership from the store; keeps the cached state when offline. */
export async function refresh() {
  if (st().edition !== 'store') return;
  const [owned, product] = await Promise.allSettled([Store.owned(), Store.product()]);
  // only ever unlock from here: a store that can't be reached must not lock a paid app
  if (owned.status === 'fulfilled' && owned.value.owned) st().setLicense({ unlocked: true });
  if (product.status === 'fulfilled') useStore.setState({ price: product.value.price });
}

export type BuyOutcome = 'owned' | 'cancelled' | 'pending' | 'failed';

export async function buy(): Promise<BuyOutcome> {
  try {
    const r = await Store.buy();
    if (r.owned) {
      st().setLicense({ unlocked: true });
      return 'owned';
    }
    return r.pending ? 'pending' : r.cancelled ? 'cancelled' : 'failed';
  } catch {
    return 'failed';
  }
}

/** "Restore purchase" (new phone, reinstalled app). */
export async function restore(): Promise<boolean> {
  try {
    const r = await Store.restore();
    if (r.owned) st().setLicense({ unlocked: true });
    return r.owned;
  } catch {
    return false;
  }
}
