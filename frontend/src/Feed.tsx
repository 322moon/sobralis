import { useState, type FormEvent } from 'react';
import { capacityLabel, dateLabel, publicPlace, request, type Meeting, type Session } from './api';
import { useAction, useQuery } from './hooks';
import { Brand, Cover, Icon, InlineError, Loading, meetingScene, Sheet } from './ui';

const pageSize = 2;

function eventsPath(city: string, page: number) {
  const query = new URLSearchParams({ page: String(page), size: String(pageSize) });
  if (city) query.set('city', city);
  return `/events?${query}`;
}

interface FeedProps {
  city: string;
  setCity: (city: string) => void;
  session: Session | null;
  openMeeting: (id: string) => void;
  create: () => void;
  signIn: () => void;
  signOut: () => void;
  openNotifications: () => void;
}

export function Feed(props: FeedProps) {
  return <CityFeed key={props.city} {...props} />;
}

function CityFeed({ city, setCity, session, openMeeting, create, signIn, signOut, openNotifications }: FeedProps) {
  const [dialog, setDialog] = useState<'city' | 'account' | null>(null);
  const query = useQuery<Meeting[]>(eventsPath(city, 0));
  const more = useAction();
  const [pages, setPages] = useState<Meeting[][]>([]);
  const last = pages.at(-1) ?? query.data;
  const canLoadMore = last?.length === pageSize && pages.length < 10_000;

  function refresh() {
    setPages([]);
    more.clearError();
    query.refresh();
  }

  function loadMore() {
    void more.run(async () => {
      const page = await request<Meeting[]>(eventsPath(city, pages.length + 1));
      setPages([...pages, page]);
    });
  }

  function changeCity(value: string) {
    setDialog(null);
    setCity(value.trim());
  }

  const meetings = [...new Map([...(query.data ?? []), ...pages.flat()].map((meeting) => [meeting.id, meeting])).values()];

  return (
    <main className="screen feed">
      <header className="feed-top">
        <Brand />
        {session
          ? <button className="round round--peach" type="button" aria-label="Мой аккаунт" onClick={() => setDialog('account')}><Icon name="user-pending" /></button>
          : <button className="button soft small" type="button" onClick={signIn}>Войти</button>}
      </header>
      <div className="feed-heading"><h1>Куда пойдём?</h1><button className="text-button" type="button" onClick={refresh} disabled={query.loading || more.busy}>Обновить</button></div>
      <button className="city-select" type="button" onClick={() => setDialog('city')}>
        <Icon name="pin-field" /><span>{city || 'Все города'}</span><i className="chevron chevron--down" aria-hidden="true" />
      </button>
      <section className="feed-content" aria-label="Ближайшие встречи" aria-busy={query.loading || more.busy}>
        {query.loading && !query.data && <div className="skeleton-list" role="status" aria-label="Загружаем встречи"><div /><div /></div>}
        <InlineError error={query.error} retry={refresh} />
        {!query.loading && !query.error && meetings.length === 0 && (
          <div className="empty-feed">
            <div className="empty-covers"><Cover scene="skating" /><Cover scene="photo" /></div>
            <h2>Пока нет встреч</h2>
            <p className="muted">{city ? 'В этом городе пока нет ближайших встреч. Попробуй выбрать другой город.' : 'Пока никто не запланировал встречу. Можешь собрать компанию первым.'}</p>
            {city && <button className="button soft" onClick={() => changeCity('')}>Сбросить фильтр</button>}
          </div>
        )}
        {meetings.map((meeting) => (
          <button key={meeting.id} type="button" className="event-card" onClick={() => openMeeting(meeting.id)}>
            <div className="event-card-art">
              <Cover scene={meetingScene(meeting)} />
              <span className={`pill ${meetingScene(meeting) === 'games' ? 'pill--yellow' : ''}`}><Icon name="calendar-badge" />{dateLabel(meeting.startsAt)}</span>
            </div>
            <div className="event-card-info">
              <div className="event-card-title"><h2>{meeting.title}</h2><i className="chevron" aria-hidden="true" /></div>
              <div className="event-card-meta">
                <span><Icon name="pin" />{publicPlace(meeting)}</span>
                <span><Icon name="guests" />{capacityLabel(meeting.capacity)}</span>
              </div>
            </div>
          </button>
        ))}
        <InlineError error={more.error} />
        {canLoadMore && !query.error && <button className="text-button more-button" onClick={loadMore} disabled={more.busy || query.loading}>{more.busy ? 'Загрузка…' : 'Показать ещё'}</button>}
        {query.loading && query.data && <Loading>Обновляем встречи…</Loading>}
      </section>
      <footer className="feed-footer">
        <button className="button primary" type="button" onClick={create}>{session ? <><span className="large-plus" aria-hidden="true">＋</span>Создать встречу</> : 'Войти и создать встречу'}</button>
      </footer>
      {dialog === 'city' && <CityPicker city={city} select={changeCity} close={() => setDialog(null)} />}
      {dialog === 'account' && session && (
        <Sheet title="Мой аккаунт" close={() => setDialog(null)}>
          <div className="account-info"><h3>{session.user.name}</h3><p className="muted">{session.user.email}</p></div>
          <button className="button soft" type="button" onClick={openNotifications}>Уведомления</button>
          <button className="button destructive" type="button" onClick={signOut}>Выйти из аккаунта</button>
        </Sheet>
      )}
    </main>
  );
}

function CityPicker({ city, select, close }: { city: string; select: (city: string) => void; close: () => void }) {
  const [draft, setDraft] = useState(city);
  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    select(draft);
  }
  return (
    <Sheet title="Город" close={close}>
      <form className="city-form" onSubmit={submit}>
        <label className="field"><span>Название города</span><input value={draft} onChange={(event) => setDraft(event.target.value)} maxLength={100} placeholder="Например, Санкт-Петербург" /></label>
        <div className="city-options">
          {['Санкт-Петербург', 'Москва'].map((option) => <button key={option} type="button" className="chip" onClick={() => setDraft(option)}>{option}</button>)}
        </div>
        <button className="button primary">Показать встречи</button>
        <button className="text-button" type="button" onClick={() => select('')}>Все города</button>
      </form>
    </Sheet>
  );
}
