import { useEffect, useState } from 'react';
import type { Session } from './api';
import { Applications } from './Applications';
import { Auth } from './Auth';
import { CreateMeeting } from './CreateMeeting';
import { Feed } from './Feed';
import { MeetingDetails } from './Meeting';
import { Notifications } from './Notifications';

function currentPath() {
  return window.location.hash.slice(1) || '/';
}

export function App() {
  const [path, setPath] = useState(currentPath);
  const [session, setSession] = useState<Session | null>(null);
  const [afterLogin, setAfterLogin] = useState('/feed');
  const [city, setCity] = useState('');

  useEffect(() => {
    function readHash() { setPath(currentPath()); }
    window.addEventListener('hashchange', readHash);
    return () => window.removeEventListener('hashchange', readHash);
  }, []);

  useEffect(() => {
    window.scrollTo(0, 0);
  }, [path]);

  function go(next: string, replace = false) {
    if (replace) window.history.replaceState(null, '', `#${next}`);
    else if (currentPath() !== next) window.location.hash = next;
    setPath(next);
  }

  function signIn(next = '/feed') {
    setAfterLogin(next);
    go('/auth');
  }

  function openMeeting(id: string) {
    go(`/events/${id}`);
  }

  const feed = () => go('/feed');
  const eventRoute = /^\/events\/([\da-f-]{36})(\/applications)?$/i.exec(path);
  const requiresAccount = path === '/new' || path === '/notifications' || Boolean(eventRoute?.[2]);
  let screen;
  if (!session && (path === '/auth' || path === '/' || requiresAccount)) {
    const destination = requiresAccount ? path : afterLogin;
    screen = <Auth key={path} onSignedIn={(account) => { setSession(account); go(destination, true); }} browse={() => go(/^\/events\/[\da-f-]{36}$/i.test(destination) ? destination : '/feed', true)} />;
  } else if (path === '/new' && session) {
    screen = <CreateMeeting session={session} city={city} back={feed} created={(id) => go(`/events/${id}`, true)} />;
  } else if (path === '/notifications' && session) {
    screen = <Notifications session={session} back={feed} openMeeting={openMeeting} />;
  } else if (eventRoute) {
    const [, id, applications] = eventRoute;
    screen = applications && session
      ? <Applications key={`${session.user.id}:${id}`} id={id} session={session} back={() => openMeeting(id)} />
      : <MeetingDetails key={`${session?.user.id ?? 'guest'}:${id}`} id={id} session={session} back={feed} signIn={() => signIn(path)} showApplications={() => go(`/events/${id}/applications`)} />;
  } else {
    screen = <Feed city={city} setCity={setCity} session={session} openMeeting={openMeeting} create={() => session ? go('/new') : signIn('/new')} signIn={() => signIn()} signOut={() => { setSession(null); setAfterLogin('/feed'); go('/auth', true); }} openNotifications={() => go('/notifications')} />;
  }

  return <div className="app-shell">{screen}</div>;
}
