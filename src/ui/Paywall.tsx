/**
 * The unlock screen (store edition): what the one-time purchase gives, the store's own price,
 * Buy and Restore. Opens when a locked action is tapped; the payment sheet itself is the
 * system's (Google Play / App Store).
 */
import { useEffect, useState } from 'react';
import { buy, refresh, restore } from '../purchase';
import { FREE_RIDES, freeLeft, isLocked, useStore, useT } from '../store';
import { Sheet } from './components';
import { tapFeedback } from '../native';

export function Paywall() {
  const t = useT();
  const reason = useStore((s) => s.paywall);
  const price = useStore((s) => s.price);
  const left = useStore((s) => freeLeft(s));
  const locked = useStore((s) => isLocked(s));
  const [busy, setBusy] = useState<'buy' | 'restore' | null>(null);
  const [note, setNote] = useState<string | null>(null);

  useEffect(() => {
    if (!reason) return;
    setNote(null);
    void refresh();
  }, [reason]);

  // bought (here, on another device, or after a pending payment): close by itself
  useEffect(() => {
    if (reason && !locked) useStore.getState().openPaywall(null);
  }, [reason, locked]);

  if (!reason) return null;
  const close = () => useStore.getState().openPaywall(null);

  const onBuy = async () => {
    tapFeedback(true);
    setBusy('buy');
    setNote(null);
    const r = await buy();
    setBusy(null);
    if (r === 'pending') setNote(t.payPending);
    else if (r === 'failed') setNote(t.payFailed);
  };
  const onRestore = async () => {
    tapFeedback();
    setBusy('restore');
    setNote(null);
    const ok = await restore();
    setBusy(null);
    if (!ok) setNote(t.restoreNone);
  };

  const lead = reason === 'export' ? t.payWhyExport : reason === 'info' ? t.payWhyInfo(left, FREE_RIDES) : t.payWhyRides(FREE_RIDES);

  return (
    <Sheet title={t.payTitle} onClose={close}>
      <div className="paywall">
        <p className="paywall-lead">{lead}</p>
        <ul className="paywall-list">
          <li>{t.payUnlimited}</li>
          <li>{t.payExport}</li>
          <li>{t.payOnce}</li>
          <li>{t.payKeep}</li>
        </ul>
        <button className="btn btn-go btn-huge" disabled={busy != null || !price} onClick={onBuy}>
          {busy === 'buy' ? t.payBusy : price ? t.payButton(price) : t.payLoading}
        </button>
        {note && (
          <p className="paywall-note" role="status">
            {note}
          </p>
        )}
        <button className="btn btn-link" disabled={busy != null} onClick={onRestore}>
          {busy === 'restore' ? t.payBusy : t.restore}
        </button>
        <p className="hint center">{t.payFine}</p>
      </div>
    </Sheet>
  );
}

/** Small line on the ride screen: how many free rides are left, tap to unlock. */
export function FreeRidesBanner() {
  const t = useT();
  const locked = useStore((s) => isLocked(s));
  const left = useStore((s) => freeLeft(s));
  if (!locked || left === 0) return null;
  return (
    <button className="free-banner" onClick={() => useStore.getState().openPaywall('info')}>
      <span>{t.freeLeft(left, FREE_RIDES)}</span>
      <b>{t.unlock} →</b>
    </button>
  );
}
