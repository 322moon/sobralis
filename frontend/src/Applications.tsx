import { useState } from 'react';
import { capacityLabel, dateLabel, isOpen, request, type Application, type Decision, type Meeting, type Session } from './api';
import { useAction, useQuery } from './hooks';
import { Cover, Header, Icon, InlineError, Loading, meetingScene, Sheet, Status } from './ui';

export function Applications({ id, session, back }: { id: string; session: Session; back: () => void }) {
  const path = `/events/${id}`;
  const meeting = useQuery<Meeting>(path, session.authorization);
  const applications = useQuery<Application[]>(`${path}/applications`, session.authorization);
  const [selected, setSelected] = useState<{ application: Application; status: Decision } | null>(null);
  const decision = useAction();
  const loading = meeting.loading || applications.loading;
  const open = meeting.data && isOpen(meeting.data);
  const pending = applications.data?.filter((item) => item.status === 'PENDING') ?? [];
  const decided = applications.data?.filter((item) => item.status !== 'PENDING') ?? [];

  function refresh() {
    meeting.refresh();
    applications.refresh();
  }

  function confirm() {
    if (!selected) return;
    const { application, status } = selected;
    const reconcile = () => { setSelected(null); refresh(); };
    void decision.run(async () => {
      await request<Application>(`${path}/applications/${application.id}`, {
        authorization: session.authorization, method: 'PATCH', body: { status },
      });
      reconcile();
    }, reconcile);
  }

  return (
    <main className="screen">
      <Header title="Заявки" back={back} refresh={refresh} refreshing={loading || decision.busy} />
      <div className="screen-content applications" aria-busy={loading || decision.busy}>
        {meeting.data && (
          <button className="meeting-summary" type="button" onClick={back}>
            <Cover scene={meetingScene(meeting.data)} variant="thumb" />
            <span><strong>{meeting.data.title}</strong><span className="muted">{dateLabel(meeting.data.startsAt)}</span><span className="summary-capacity">{capacityLabel(meeting.data.capacity)}</span></span>
          </button>
        )}
        <InlineError error={meeting.error || applications.error} retry={refresh} />
        <InlineError error={decision.error} />
        {loading && !applications.data && <Loading>Загружаем заявки…</Loading>}
        {applications.data && (
          <>
            <section className="application-section">
              <h2>Ждёт решения <span>{pending.length}</span></h2>
              {pending.length === 0 && <p className="application-empty muted">Пока нет заявок, которые ждут решения.</p>}
              {pending.map((application) => (
                <article key={application.id} className="application-card">
                  <ApplicationIdentity application={application} />
                  {open && <div className="decision-actions">
                    <button className="button neutral small" disabled={loading || decision.busy || Boolean(meeting.error || applications.error)} onClick={() => { decision.clearError(); setSelected({ application, status: 'REJECTED' }); }}>Отклонить</button>
                    <button className="button primary small" disabled={loading || decision.busy || Boolean(meeting.error || applications.error)} onClick={() => { decision.clearError(); setSelected({ application, status: 'APPROVED' }); }}>Одобрить</button>
                  </div>}
                </article>
              ))}
            </section>
            <section className="application-section">
              <h2>Решения</h2>
              {decided.length === 0 && <p className="application-empty muted">Здесь появятся обработанные заявки.</p>}
              {decided.map((application) => <article key={application.id} className="application-card"><ApplicationIdentity application={application} /></article>)}
            </section>
            {open && pending.length > 0 && <p className="applications-hint muted">Перед отправкой мы попросим подтвердить решение. Изменить его потом нельзя.</p>}
          </>
        )}
      </div>
      {selected && (
        <Sheet title={selected.status === 'APPROVED' ? 'Одобрить заявку?' : 'Отклонить заявку?'} close={() => setSelected(null)} busy={decision.busy}>
          <p className="confirmation-id muted">{shortId(selected.application)} · {dateLabel(selected.application.createdAt)}</p>
          <p className="sheet-description">{selected.status === 'APPROVED' ? 'Гость займёт одно место и увидит точный адрес. Отменить решение нельзя.' : 'Гость получит уведомление и не сможет подать заявку снова. Отменить решение нельзя.'}</p>
          <button className={`button ${selected.status === 'APPROVED' ? 'primary' : 'destructive'}`} disabled={decision.busy} onClick={confirm}>{decision.busy ? 'Отправляем…' : selected.status === 'APPROVED' ? 'Да, одобрить' : 'Да, отклонить'}</button>
          <button className="text-button" type="button" onClick={() => setSelected(null)} disabled={decision.busy}>Назад</button>
        </Sheet>
      )}
    </main>
  );
}

function shortId(application: Application) {
  return `ID ${application.userId.slice(0, 6).toUpperCase()}`;
}

function ApplicationIdentity({ application }: { application: Application }) {
  const status = application.status.toLowerCase();
  return (
    <div className="application-identity">
      <span className={`avatar avatar--${status}`}><Icon name={application.status === 'PENDING' ? 'user-pending' : application.status === 'APPROVED' ? 'user-approved' : 'user-rejected'} /></span>
      <div><h3 title={application.userId}>{shortId(application)}</h3><span className="muted">{dateLabel(application.createdAt)}</span></div>
      <Status status={application.status} />
    </div>
  );
}
