import { canRide, useStore } from '../store';
import { STRINGS } from '../i18n/strings';
import { startRide, stopRide } from '../tracking/engine';
import { confirm } from './components';
import { startGuard } from './SetupCheck';

/** What the big start / stop button does, on the ride screen and in the home screen widget. */
export async function pressRideButton() {
  const s = useStore.getState();
  const t = STRINGS[s.settings.lang];
  if (s.phase === 'riding') {
    if (await confirm(t.stopConfirm, t.stop, t.cancel, true)) await stopRide();
  } else if (s.phase === 'armed') {
    await stopRide();
  } else if (!canRide(s)) {
    s.openPaywall('ride');
  } else if (await startGuard(() => s.setTab('help'))) {
    await startRide();
  }
}
