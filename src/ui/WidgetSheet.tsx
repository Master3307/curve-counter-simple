/**
 * Home screen widgets (Android): see what is on the home screen and change it, or add a new one.
 * The pictures are drawn by the widget code itself, so they show exactly what the phone will show.
 */
import { useCallback, useEffect, useState } from 'react';
import { App as CapApp } from '@capacitor/app';
import { useStore, useT, type TextScale } from '../store';
import { tapFeedback } from '../native';
import { Widgets, WIDGETS, type PlacedWidget, type WidgetKind, type WidgetOptions } from '../widgets';
import { Card, Segmented, Sheet, Toggle } from './components';

/** size of the example pictures, dp */
const EXAMPLE: Record<WidgetKind, [number, number]> = { Start: [340, 84], Ride: [340, 210], Last: [340, 170], All: [340, 190] };

function Preview({ kind, options, w, h }: { kind: WidgetKind; options: WidgetOptions; w: number; h: number }) {
  const [url, setUrl] = useState('');
  const settings = useStore((s) => s.settings);
  const key = JSON.stringify(options);
  useEffect(() => {
    let alive = true;
    Widgets.preview({ kind, options: JSON.parse(key), w, h })
      .then((r) => alive && setUrl(r.url))
      .catch(console.error);
    return () => {
      alive = false;
    };
  }, [kind, key, w, h, settings]);
  return (
    <div className="widget-stage" aria-hidden="true">
      <div style={{ width: w, aspectRatio: `${w} / ${h}` }}>{url && <img src={url} alt="" />}</div>
    </div>
  );
}

function Editor({ widget, onChange }: { widget: PlacedWidget; onChange: (o: WidgetOptions) => void }) {
  const t = useT();
  const { kind, options: o } = widget;
  // undefined = follow the app: JSON leaves the key out
  const set = (patch: WidgetOptions) => onChange({ ...o, ...patch });
  const back = o.clear ? 'clear' : o.scenery == null ? 'app' : o.scenery ? 'hills' : 'plain';
  return (
    <>
      {kind === 'All' && (
        <Segmented
          label={t.widgetPeriod}
          value={o.year ? 'year' : 'all'}
          options={[
            { value: 'all', label: t.widgetPeriodAll },
            { value: 'year', label: t.widgetPeriodYear },
          ]}
          onChange={(v) => set({ year: v === 'year' || undefined })}
        />
      )}
      <Segmented
        label={t.theme}
        value={o.theme ?? 'app'}
        options={[
          { value: 'app', label: t.widgetLikeApp },
          { value: 'light', label: t.themeLight },
          { value: 'dark', label: t.themeDark },
        ]}
        onChange={(v) => set({ theme: v === 'app' ? undefined : v })}
      />
      <Segmented
        label={t.widgetBack}
        value={kind === 'Last' && back !== 'clear' ? 'plain' : back}
        options={[
          // the last ride looks like its card in the app: no mountains there
          ...(kind === 'Last' ? [] : [{ value: 'app' as const, label: t.widgetLikeApp }, { value: 'hills' as const, label: t.widgetHills }]),
          { value: 'plain' as const, label: t.widgetPlain },
          { value: 'clear' as const, label: t.widgetClear },
        ]}
        onChange={(v) => set({ clear: v === 'clear' || undefined, scenery: v === 'hills' ? true : v === 'plain' ? false : undefined })}
      />
      <Segmented
        label={t.textSize}
        value={o.textScale ?? 0}
        options={[
          { value: 0, label: t.widgetLikeApp },
          { value: 1, label: 'A' },
          { value: 1.15, label: 'A+' },
          { value: 1.3, label: 'A++' },
        ]}
        onChange={(v) => set({ textScale: v ? (v as TextScale) : undefined })}
      />
      {kind !== 'All' && <Toggle label={t.widgetExtra[kind]} hint={t.widgetExtraHint} on={o.extra !== false} onChange={(on) => set({ extra: on ? undefined : false })} />}
    </>
  );
}

export function WidgetSheet({ edit, onClose }: { edit: number; onClose: () => void }) {
  const t = useT();
  const [placed, setPlaced] = useState<PlacedWidget[] | null>(null);
  const [editing, setEditing] = useState(edit);
  const [cantAdd, setCantAdd] = useState(false);

  const load = useCallback(() => {
    Widgets.list()
      .then((r) => setPlaced(r.widgets))
      .catch(() => setPlaced([]));
  }, []);
  useEffect(() => {
    load();
    // back from the phone's "add to home screen" question; some launchers add it a moment later
    const sub = CapApp.addListener('resume', () => {
      load();
      setTimeout(load, 1500);
    });
    return () => void sub.then((s) => s.remove());
  }, [load]);
  const ready = placed != null;
  useEffect(() => {
    setEditing(edit);
    // opened with the pencil on the home screen: go to that widget
    if (edit && ready) document.getElementById(`widget-${edit}`)?.scrollIntoView();
  }, [edit, ready]);

  const change = (w: PlacedWidget, options: WidgetOptions) => {
    setPlaced((list) => list && list.map((x) => (x.id === w.id ? { ...x, options } : x)));
    void Widgets.options({ id: w.id, options });
  };
  const add = async (kind: WidgetKind) => {
    tapFeedback();
    const { asked } = await Widgets.pin({ kind }).catch(() => ({ asked: false }));
    setCantAdd(!asked);
  };

  return (
    <Sheet title={t.widgetsTitle} onClose={onClose}>
      <h3>{t.widgetsPlaced}</h3>
      {placed?.length === 0 && <p className="hint">{t.widgetsNone}</p>}
      {placed?.map((w) => (
        <Card key={w.id}>
          <b id={`widget-${w.id}`}>{t.widgetNames[w.kind]}</b>
          <Preview {...w} />
          {editing === w.id && <Editor widget={w} onChange={(o) => change(w, o)} />}
          <button
            className="btn btn-plain wide"
            aria-expanded={editing === w.id}
            onClick={() => {
              tapFeedback();
              setEditing(editing === w.id ? 0 : w.id);
            }}
          >
            {editing === w.id ? t.widgetEditDone : t.widgetEdit}
          </button>
        </Card>
      ))}
      {!!placed?.length && (
        <>
          <p className="hint">{t.widgetsHow}</p>
          <p className="hint">{t.widgetsRemove}</p>
        </>
      )}

      <h3>{t.widgetsAdd}</h3>
      {cantAdd && (
        <p className="warn-text" role="status">
          {t.widgetsManual}
        </p>
      )}
      {WIDGETS.map((kind) => (
        <Card key={kind}>
          <b>{t.widgetNames[kind]}</b>
          <Preview kind={kind} options={{}} w={EXAMPLE[kind][0]} h={EXAMPLE[kind][1]} />
          <p className="hint">{t.widgetAbout[kind]}</p>
          <button className="btn btn-go wide" onClick={() => void add(kind)}>
            {t.widgetAdd}
          </button>
        </Card>
      ))}
      {!cantAdd && <p className="hint">{t.widgetsManual}</p>}
    </Sheet>
  );
}
