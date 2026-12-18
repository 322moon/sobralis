import { useCallback, useState } from 'react';
import { ApiError, capacityLabel, dateLabel, errorMessage, isOpen, publicPlace, request, type Application, type Meeting, type Session } from './api';
import { useAction, useRemote } from './hooks';
import { Cover, Header, Icon, InlineError, Loading, meetingScene, Sheet, type IconName } from './ui';

export function MeetingDetails({ id, session, back, signIn, showApplications }: {
  id: string; session: Session | null; back: () => void; signIn: () => void; showApplications: () => void;
}) {
  const path = `/events/${id}`;
  const authorization = session?.authorization;
  const viewerId = session?.user.id;
  const load = useCallback(async (signal: AbortSignal) => {
    const meeting = await request<Meeting>(path, { authorization, signal });
    let application: Application | null = null;
    let applicationError = '';
    if (authorization && meeting.organizerId !== viewerId) {
      try {
        application = await request<Application>(`${path}/applications/me`, { authorization, signal });
      } catch (error) {
        if (!(error instanceof ApiError && error.status === 404)) applicationError = errorMessage(error);
      }
    }
    return { meeting, application, applicationError };
  }, [path, authorization, viewerId]);
  const query = useRemote(load);
  const action = useAction();
  const [confirmation, setConfirmation] = useState<'cancel' | 'withdraw' | null>(null);

  function send(command: 'apply' | 'cancel' | 'withdraw') {
    const endpoints = { apply: '/applications', cancel: '/cancel', withdraw: '/applications/me/withdraw' };
    setConfirmation(null);
    void action.run(async () => {
      await request(`${path}${endpoints[command]}`, { method: 'POST', authorization });
      query.refresh();
    }, query.refresh);
  }

  if (!query.data) return (
    <main className="screen">
      <Header title="Встреча" back={back} />
      <div className="screen-content">{query.loading ? <Loading /> : <InlineError error={query.error} retry={query.refresh} />}</div>
    </main>
  );

  const { meeting, application, applicationError } = query.data;
  const organizer = viewerId === meeting.organizerId;
  const cancelled = meeting.status === 'CANCELLED';
  const open = isOpen(meeting);
  const disabled = action.busy || query.loading;
  const status = application?.status;
  const canWithdraw = open && (status === 'PENDING' || status === 'APPROVED');
  let notice: { title: string; text: string; icon: IconName; tone: string };
  if (cancelled) notice = { title: 'Встреча отменена', text: 'Организатор отменил эту встречу.', icon: 'close', tone: 'red' };
  else if (organizer) notice = { title: 'Ты организатор', text: 'Решай, кого пригласить на встречу.', icon: 'user-rejected', tone: 'purple' };
  else if (status === 'APPROVED') notice = { title: 'Заявка одобрена', text: meeting.privateAddress ? 'Ты в списке гостей. Адрес уже открыт.' : 'Ты в списке гостей.', icon: 'check', tone: 'green' };
  else if (status === 'REJECTED') notice = { title: 'Заявка отклонена', text: 'Организатор не подтвердил твоё участие.', icon: 'close', tone: 'red' };
  else if (status === 'WITHDRAWN') notice = { title: 'Заявка отозвана', text: 'Ты больше не участвуешь в этой встрече.', icon: 'close', tone: 'gray' };
  else if (!open) notice = { title: 'Встреча уже началась', text: 'Приём заявок завершён.', icon: 'clock', tone: 'gray' };
  else if (status === 'PENDING') notice = { title: 'Заявка ожидает решения', text: 'Место пока не закреплено за тобой.', icon: 'clock', tone: 'yellow' };
  else if (!session) notice = { title: 'Хочешь присоединиться?', text: 'Для подачи заявки войди в аккаунт.', icon: 'user-rejected', tone: 'purple' };
  else notice = { title: 'Участие по заявке', text: 'Организатор подтвердит твоё участие.', icon: 'guests', tone: 'purple' };

  let label = 'Вернуться в ленту';
  let primary = back;
  if (organizer) {
    label = 'Посмотреть заявки';
    primary = showApplications;
  } else if (open && applicationError) {
    label = 'Обновить статус';
    primary = query.refresh;
  } else if (open && !application && !session) {
    label = 'Войти и подать заявку';
    primary = signIn;
  } else if (open && !application) {
    label = action.busy ? 'Отправляем заявку…' : 'Подать заявку';
    primary = () => send('apply');
  } else if (open && status === 'PENDING') {
    label = 'Обновить статус';
    primary = query.refresh;
  }

  return (
    <main className="screen meeting">
      <div className="meeting-art">
        <Cover scene={meetingScene(meeting)} variant="hero" />
        <button className="round" type="button" aria-label="Назад" onClick={back}><Icon name="back" /></button>
        <button className="button white small" type="button" disabled={disabled} onClick={query.refresh}>Обновить</button>
      </div>
      <div className="meeting-body" aria-busy={disabled}>
        <h1>{meeting.title}</h1>
        <div className="meeting-pills">
          <span className="pill"><Icon name="calendar-badge" />{dateLabel(meeting.startsAt, 'long')}</span>
          <span className="pill pill--yellow"><Icon name="guests" />{capacityLabel(meeting.capacity)}</span>
        </div>
        <section className="meeting-place">
          <h2>Место встречи</h2>
          <p className="icon-text"><Icon name="pin" />{meeting.city}{publicPlace(meeting) !== meeting.city && ` · ${publicPlace(meeting)}`}</p>
          {meeting.privateAddress && (organizer || (!cancelled && status === 'APPROVED' && !query.loading && !query.error))
            ? <p className="address address--unlocked"><Icon name="pin-private" />{meeting.privateAddress}</p>
            : !organizer && !cancelled && <p className="address"><Icon name="lock" />Точный адрес после одобрения</p>}
        </section>
        <section className="meeting-description"><h2>О встрече</h2><p>{meeting.description}</p></section>
        <footer className="meeting-footer">
          <InlineError error={query.error || applicationError} retry={query.refresh} />
          <InlineError error={action.error} />
          <div className={`notice notice--${notice.tone}`}><Icon name={notice.icon} /><div><strong>{notice.title}</strong><p>{notice.text}</p></div></div>
          <button type="button" className="button primary" onClick={primary} disabled={disabled}>{label}</button>
          {organizer && open && <button className="text-button danger-text" type="button" disabled={disabled} onClick={() => setConfirmation('cancel')}>Отменить встречу</button>}
          {canWithdraw && <button className="text-button danger-text" type="button" disabled={disabled} onClick={() => setConfirmation('withdraw')}>{status === 'PENDING' ? 'Отозвать заявку' : 'Покинуть встречу'}</button>}
        </footer>
      </div>
      {confirmation && (
        <Sheet title={confirmation === 'cancel' ? 'Отменить встречу?' : 'Отозвать заявку?'} close={() => setConfirmation(null)}>
          <p className="sheet-description">{confirmation === 'cancel' ? 'Встреча исчезнет из ленты. Отмену нельзя будет вернуть.' : 'Место освободится, если заявка одобрена. Подать новую заявку на эту встречу нельзя.'}</p>
          <button className="button destructive" type="button" onClick={() => send(confirmation)}>{confirmation === 'cancel' ? 'Да, отменить встречу' : 'Да, отозвать заявку'}</button>
          <button className="text-button" type="button" onClick={() => setConfirmation(null)}>Назад</button>
        </Sheet>
      )}
    </main>
  );
}
