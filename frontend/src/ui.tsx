import { useEffect, useRef, type ReactNode } from 'react';
import type { ApplicationStatus, Meeting } from './api';
import { statusLabels } from './api';
import covers from './assets/covers.png';

const icons = import.meta.glob<string>('./assets/*.svg', { eager: true, import: 'default' });

export type IconName = 'back' | 'calendar' | 'calendar-badge' | 'check' | 'clock' | 'close'
  | 'compass' | 'guests' | 'lock' | 'minus' | 'pin' | 'pin-field' | 'pin-private' | 'plus'
  | 'user-approved' | 'user-pending' | 'user-rejected';

export function Icon({ name }: { name: IconName }) {
  return <img className="icon" src={icons[`./assets/${name}.svg`]} alt="" />;
}

export function Brand() {
  return <div className="brand"><span className="brand-icon"><Icon name="compass" /></span>sobralis</div>;
}

type Scene = 'skating' | 'games' | 'photo' | 'jazz';

export function meetingScene(meeting: Meeting): Scene {
  const text = `${meeting.title} ${meeting.description}`.toLowerCase();
  if (/каток|катке|коньк|лёд|ледов/.test(text)) return 'skating';
  if (/фото|прогул|экскурс/.test(text)) return 'photo';
  if (/джаз|концерт|музык/.test(text)) return 'jazz';
  return 'games';
}

export function Cover({ scene, variant = 'card' }: { scene: Scene; variant?: 'card' | 'hero' | 'thumb' | 'auth' }) {
  return <div className={`cover cover--${variant} cover--${scene}`} aria-hidden="true"><img src={covers} alt="" /></div>;
}

export function Header({ title, back, refresh, refreshing }: {
  title: string; back: () => void; refresh?: () => void; refreshing?: boolean;
}) {
  return (
    <header className="screen-header">
      <button className="round" type="button" aria-label="Назад" onClick={back}><Icon name="back" /></button>
      <h1>{title}</h1>
      {refresh && <button className="text-button header-refresh" type="button" onClick={refresh} disabled={refreshing}>Обновить</button>}
    </header>
  );
}

export function InlineError({ error, retry }: { error?: string; retry?: () => void }) {
  if (!error) return null;
  return (
    <div className="error-box" role="alert">
      <p>{error}</p>
      {retry && <button type="button" className="text-button" onClick={retry}>Повторить</button>}
    </div>
  );
}

export function Loading({ children = 'Загрузка…' }: { children?: ReactNode }) {
  return <div className="loading" role="status"><span className="spinner" />{children}</div>;
}

export function Status({ status }: { status: ApplicationStatus }) {
  return <span className={`status status--${status.toLowerCase()}`}>{statusLabels[status]}</span>;
}

export function Sheet({ title, close, children, busy = false }: {
  title: string; close: () => void; children: ReactNode; busy?: boolean;
}) {
  const dialog = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const element = dialog.current;
    element?.showModal();
    return () => element?.close();
  }, []);

  return (
    <dialog
      ref={dialog}
      className="sheet"
      aria-labelledby="sheet-title"
      onCancel={(event) => { event.preventDefault(); if (!busy) close(); }}
      onClick={(event) => { if (!busy && event.currentTarget === event.target) close(); }}
    >
      <div className="sheet-body">
        <div className="sheet-handle" />
        <header className="sheet-header">
          <h2 id="sheet-title">{title}</h2>
          <button type="button" className="round" aria-label="Закрыть" disabled={busy} onClick={close}><Icon name="close" /></button>
        </header>
        {children}
      </div>
    </dialog>
  );
}
