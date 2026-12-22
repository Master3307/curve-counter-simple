/**
 * Share sheet. One ride: first the picture (for friends), then the file (for apps, or to keep).
 * Several rides: only the files. GPX is preset; other formats, expert options and the guides for
 * other apps are folded away.
 */
import { useCallback, useEffect, useState, type ReactNode } from 'react';
import { APP_GUIDES, type AppGuide } from '../guides/apps';
import { FORMATS, type Format } from '../logic/formats';
import { canSave, mapPicture, saveRides, sharePicture, shareRides, type ExportResult } from '../tracking/fileIo';
import { useStore, useT, type Ride } from '../store';
import { Card, ExtLink, Sheet, Toggle } from './components';
import { isNative, tapFeedback } from '../native';

export function FormatPicker({ value, onChange, only }: { value: Format; onChange: (f: Format) => void; only?: Format[] }) {
  const t = useT();
  const list = only ?? FORMATS;
  return (
    <div className="format-picker" role="radiogroup" aria-label={t.fileFormat}>
      {list.map((f, i) => (
        <button
          key={f}
          role="radio"
          aria-checked={value === f}
          className={`format ${value === f ? 'on' : ''}`}
          onClick={() => {
            tapFeedback();
            onChange(f);
          }}
        >
          <span className="format-name">
            {f.toUpperCase()}
            {(only ? i === 0 : f === 'gpx') && <span className="pill pill-go">{t.recommended}</span>}
          </span>
          <span className="hint">{t.formatWhy[f]}</span>
        </button>
      ))}
    </div>
  );
}

export function ShareSheet({ rides, onClose }: { rides: Ride[]; onClose: () => void }) {
  const t = useT();
  const one = rides.length === 1 ? rides[0] : null;
  const [format, setFormat] = useState<Format>('gpx');
  const [message, setMessage] = useState(true);
  const [curves, setCurves] = useState(true);
  const [times, setTimes] = useState(true);
  const [sensors, setSensors] = useState(true);
  const [height, setHeight] = useState(true);
  const [busy, setBusy] = useState(false);
  const [note, setNote] = useState<{ text: string; bad?: boolean } | null>(null);
  const [app, setApp] = useState<AppGuide | null>(null);
  /** undefined = still being drawn, null = can't be drawn */
  const [picture, setPicture] = useState<string | null>();

  // drawn once per opening, so the user sees exactly what is sent
  const [pictureOf] = useState(one);
  useEffect(() => {
    if (!pictureOf) return;
    let alive = true;
    mapPicture(pictureOf)
      .catch(() => null)
      .then((p) => alive && setPicture(p));
    return () => {
      alive = false;
    };
  }, [pictureOf]);

  const run = async (job: () => Promise<ExportResult>) => {
    tapFeedback(true);
    setBusy(true);
    setNote(null);
    try {
      const res = await job();
      if (res === 'done') onClose();
      else if (res === 'saved') setNote({ text: isNative ? t.savedPhone : t.savedDownload });
      else if (res === 'noTrack') setNote({ text: t.noTrack, bad: true });
    } catch (e) {
      console.error(e);
      setNote({ text: t.exportFailed, bad: true });
    } finally {
      setBusy(false);
    }
  };

  const fileButtons = (f: Format) => (
    <>
      <div className="share-buttons">
        <button className="btn btn-plain" disabled={busy} onClick={() => run(() => shareRides(rides, { format: f, curves, times, sensors, height }))}>
          {t.shareFile}
        </button>
        {canSave && (
          <button className="btn btn-plain" disabled={busy} onClick={() => run(() => saveRides(rides, { format: f, curves, times, sensors, height }))}>
            {t.saveNow}
          </button>
        )}
      </div>
      <p className={`share-note ${note?.bad ? 'warn-text' : ''}`} role="status" ref={(el) => void (note && el?.scrollIntoView({ block: 'nearest' }))}>
        {note?.text}
      </p>
    </>
  );

  if (app) return <AppGuideSheet app={app} onBack={() => setApp(null)} onClose={onClose} fileButtons={fileButtons} />;

  return (
    <Sheet title={one ? t.shareTitle : t.saveTitle(rides.length)} onClose={onClose}>
      <div className="share-main">
        {one && picture !== null && (
          <div className="share-picture">{picture ? <img src={picture} alt={t.pictureAlt} /> : <span className="hint">{t.working}</span>}</div>
        )}
        <div className="share-actions">
          {one && picture !== null && (
            <>
              <button className="btn btn-go btn-huge" disabled={busy || !picture} onClick={() => run(() => sharePicture(one, picture!, message))}>
                {t.sharePicture}
              </button>
              <p className="hint">{t.sharePictureHint}</p>
            </>
          )}
          <p className="share-file">
            <b>{t.asFile(format.toUpperCase())}</b> {canSave ? t.asFileHint : t.asFileHintIos}
          </p>
          {fileButtons(format)}
        </div>
      </div>
      <Card className="faq">
        <details>
          <summary>{t.sendToApp}</summary>
          <div className="app-grid">
            {APP_GUIDES.filter((a) => a.send).map((a) => (
              <button key={a.id} className="app-btn" onClick={() => setApp(a)}>
                {a.name}
              </button>
            ))}
          </div>
        </details>
        <details>
          <summary>{t.expertOptions}</summary>
          <FormatPicker value={format} onChange={setFormat} />
          <p className="hint">{t.expertHint}</p>
          {one && <Toggle label={t.withMessage} on={message} onChange={setMessage} />}
          <Toggle label={t.withCurves} on={curves} onChange={setCurves} />
          <Toggle label={t.withTimes} hint={t.withTimesHint} on={times} onChange={setTimes} />
          <Toggle label={t.withHeight} on={height} onChange={setHeight} />
          <Toggle label={t.withSensors} hint={t.withSensorsHint} on={sensors} onChange={setSensors} />
        </details>
      </Card>
    </Sheet>
  );
}

function AppGuideSheet({
  app,
  onBack,
  onClose,
  fileButtons,
}: {
  app: AppGuide;
  onBack: () => void;
  onClose: () => void;
  fileButtons: (f: Format) => ReactNode;
}) {
  const t = useT();
  const lang = useStore((s) => s.settings.lang);
  const [format, setFormat] = useState<Format>(app.formats[0]);
  const back = useCallback(() => onBack(), [onBack]);
  return (
    <Sheet title={t.sendTo(app.name)} onClose={onClose}>
      <button className="btn btn-link" onClick={back}>
        ← {t.back}
      </button>
      <ol className="steps">
        {app.send![lang].map((s, i) => (
          <li key={i}>
            <span className="step-num">{i + 1}</span>
            <p>{s}</p>
          </li>
        ))}
      </ol>
      {app.url && (
        <p>
          <ExtLink href={app.url}>{app.url.replace(/^https:\/\/(www\.)?/, '')} ↗</ExtLink>
        </p>
      )}
      {app.formats.length > 1 && (
        <>
          <h3>{t.fileFormat}</h3>
          <FormatPicker value={format} onChange={setFormat} only={app.formats} />
        </>
      )}
      {fileButtons(format)}
    </Sheet>
  );
}
