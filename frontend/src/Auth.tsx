import { useState, type FormEvent } from 'react';
import { ApiError, basicAuthorization, request, type Session, type User } from './api';
import { useAction } from './hooks';
import { Brand, Cover, Icon, InlineError } from './ui';

export function Auth({ onSignedIn, browse }: { onSignedIn: (session: Session) => void; browse: () => void }) {
  const [registering, setRegistering] = useState(false);
  const [email, setEmail] = useState('');
  const [name, setName] = useState('');
  const [password, setPassword] = useState('');
  const [passwordError, setPasswordError] = useState('');
  const [registrationUncertain, setRegistrationUncertain] = useState(false);
  const action = useAction();

  function chooseMode(register: boolean) {
    if (register === registering) return;
    setRegistering(register);
    setPasswordError('');
    setPassword('');
    setRegistrationUncertain(false);
    action.clearError();
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (new TextEncoder().encode(password).length > 72) {
      setPasswordError('Пароль должен занимать не больше 72 байт.');
      return;
    }
    void action.run(async () => {
      const authorization = basicAuthorization(email, password);
      const user = registering
        ? await request<User>('/users', { method: 'POST', body: { email: email.trim(), name: name.trim(), password } })
        : await request<User>('/users/me', { authorization });
      onSignedIn({ user, authorization });
    }, (error) => {
      setRegistrationUncertain(registering && (!(error instanceof ApiError) || error.status === 0 || error.status >= 500));
    });
  }

  return (
    <main className={`screen auth ${registering ? 'auth--register' : ''}`}>
      <Cover scene="skating" variant="auth" />
      <section className="auth-body">
        <Brand />
        <h1>{registering ? 'Давай знакомиться' : 'С кем пойдём?'}</h1>
        <p className="muted auth-subtitle">{registering ? 'Создай аккаунт, чтобы собирать встречи.' : 'Находи встречи или собирай своих.'}</p>
        <div className="segment" aria-label="Режим авторизации">
          <button type="button" aria-pressed={!registering} disabled={action.busy} onClick={() => chooseMode(false)}>Вход</button>
          <button type="button" aria-pressed={registering} disabled={action.busy} onClick={() => chooseMode(true)}>Регистрация</button>
        </div>
        <form className="auth-form" onSubmit={submit}>
          <fieldset disabled={action.busy}>
            {registering && <label className="field"><span>Имя</span><input autoComplete="name" value={name} onChange={(event) => setName(event.target.value)} minLength={2} maxLength={80} required placeholder="Как тебя зовут?" /></label>}
            <label className="field"><span>Электронная почта</span><input type="email" autoComplete="email" value={email} onChange={(event) => setEmail(event.target.value)} maxLength={254} required placeholder="alex@example.com" /></label>
            <label className="field">
              <span>Пароль</span>
              <div className="field-control">
                <input type="password" autoComplete={registering ? 'new-password' : 'current-password'} value={password} onChange={(event) => { setPassword(event.target.value); setPasswordError(''); }} minLength={registering ? 8 : undefined} required placeholder={registering ? 'От 8 символов' : 'Введи пароль'} aria-invalid={Boolean(passwordError)} aria-describedby={passwordError ? 'password-error' : undefined} />
                <span className="field-icon"><Icon name="lock" /></span>
              </div>
              {passwordError && <span id="password-error" className="field-error">{passwordError}</span>}
            </label>
          </fieldset>
          <InlineError error={action.error} />
          {action.error && registrationUncertain && <p className="muted auth-retry">Аккаунт мог уже сохраниться. Попробуй войти с той же почтой и паролем.</p>}
          <button className="button primary" disabled={action.busy}>{action.busy ? 'Подождите…' : registering ? 'Создать аккаунт' : 'Войти'}</button>
        </form>
        <button className="text-button auth-guest" type="button" onClick={browse} disabled={action.busy}>Посмотреть встречи без входа</button>
      </section>
    </main>
  );
}
