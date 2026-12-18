import { useState } from 'react';
import { dateLabel, type Notification, type Session } from './api';
import { useQuery } from './hooks';
import { Header, Icon, InlineError, Loading } from './ui';

const size = 20;

export function Notifications({ session, back, openMeeting }: {
  session: Session; back: () => void; openMeeting: (id: string) => void;
}) {
  const [page, setPage] = useState(0);
  return <NotificationPage key={page} session={session} page={page} setPage={setPage} back={back} openMeeting={openMeeting} />;
}

function NotificationPage({ session, page, setPage, back, openMeeting }: {
  session: Session; page: number; setPage: (page: number) => void; back: () => void; openMeeting: (id: string) => void;
}) {
  const query = useQuery<Notification[]>(`/notifications?page=${page}&size=${size}`, session.authorization);
  return (
    <main className="screen">
      <Header title="Уведомления" back={back} refresh={query.refresh} refreshing={query.loading} />
      <div className="screen-content notifications">
        <InlineError error={query.error} retry={query.refresh} />
        {query.loading && !query.data && <Loading>Загружаем уведомления…</Loading>}
        {query.data?.length === 0 && <p className="application-empty muted">Пока нет уведомлений. Здесь будут решения по твоим заявкам.</p>}
        {query.data?.map((notification) => (
          <button key={notification.id} className="notification" type="button" onClick={() => openMeeting(notification.eventId)}>
            <Icon name={notification.decision === 'APPROVED' ? 'check' : 'close'} />
            <span><strong>{notification.decision === 'APPROVED' ? 'Заявка одобрена' : 'Заявка отклонена'}</strong><span className="muted">{dateLabel(notification.createdAt)}</span></span>
            <i className="chevron" aria-hidden="true" />
          </button>
        ))}
        <div className="notification-pages">
          {page > 0 && <button className="text-button" onClick={() => setPage(page - 1)}>Предыдущая</button>}
          {query.data?.length === size && page < 10_000 && <button className="text-button" onClick={() => setPage(page + 1)}>Следующая</button>}
        </div>
      </div>
    </main>
  );
}
