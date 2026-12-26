import { useRef, useState, type FormEvent } from 'react';
import { ApiError, request, type EventInput, type Meeting, type Session } from './api';
import { useAction } from './hooks';
import { Header, Icon, InlineError } from './ui';

export function CreateMeeting({ session, city, back, created }: {
  session: Session; city: string; back: () => void; created: (id: string) => void;
}) {
  const [values, setValues] = useState({ title: '', description: '', city, publicLocation: '', privateAddress: '', date: '', time: '', latitude: '', longitude: '' });
  const [capacity, setCapacity] = useState(6);
  const [coordinates, showCoordinates] = useState(false);
  const [errors, setErrors] = useState<Partial<Record<keyof typeof values, string>>>({});
  const [uncertain, setUncertain] = useState(false);
  const create = useAction();
  const keys = useRef(new Map<string, string>());

  function update(field: keyof typeof values, value: string) {
    setValues((previous) => ({ ...previous, [field]: value }));
    setErrors((previous) => ({ ...previous, [field]: undefined, ...(field === 'date' || field === 'time' ? { date: undefined, time: undefined } : {}) }));
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const title = values.title.trim();
    const description = values.description.trim();
    const city = values.city.trim();
    const publicLocation = values.publicLocation.trim();
    const hasCoordinates = coordinates && Boolean(values.latitude || values.longitude);
    const latitude = hasCoordinates && values.latitude !== '' ? Number(values.latitude) : null;
    const longitude = hasCoordinates && values.longitude !== '' ? Number(values.longitude) : null;
    const start = new Date(`${values.date}T${values.time}`);
    const invalid: typeof errors = {};
    if (title.length < 3) invalid.title = 'В названии должно быть не меньше 3 символов.';
    if (!description) invalid.description = 'Расскажи, что вы будете делать.';
    if (!city) invalid.city = 'Укажи город.';
    if (!publicLocation && !hasCoordinates) invalid.publicLocation = 'Укажи публичное место или его координаты.';
    if (hasCoordinates && (latitude == null || !Number.isFinite(latitude) || Math.abs(latitude) > 90)) invalid.latitude = 'Укажи широту от −90 до 90.';
    if (hasCoordinates && (longitude == null || !Number.isFinite(longitude) || Math.abs(longitude) > 180)) invalid.longitude = 'Укажи долготу от −180 до 180.';
    if (!(start.getTime() > Date.now())) invalid.date = 'Укажи дату и время в будущем.';
    setErrors(invalid);
    if (Object.keys(invalid).length) {
      const firstInvalid = Object.keys(invalid)[0];
      event.currentTarget.querySelector<HTMLElement>(`[name="${firstInvalid}"]`)?.focus();
      return;
    }

    const body: EventInput = {
      title, description, city, publicLocation: publicLocation || null,
      privateAddress: values.privateAddress.trim() || null, latitude, longitude,
      startsAt: start.toISOString(), capacity,
    };
    const fingerprint = JSON.stringify(body);
    let idempotencyKey = keys.current.get(fingerprint);
    if (!idempotencyKey) {
      idempotencyKey = Array.from(crypto.getRandomValues(new Uint8Array(16)), (byte) => byte.toString(16).padStart(2, '0')).join('');
      keys.current.set(fingerprint, idempotencyKey);
    }
    void create.run(async () => {
      const meeting = await request<Meeting>('/events', { method: 'POST', authorization: session.authorization, body, idempotencyKey });
      created(meeting.id);
    }, (error) => {
      setUncertain(!(error instanceof ApiError) || error.status === 0 || error.status >= 500);
    });
  }

  function feedback(field: keyof typeof values) {
    return errors[field] ? <span id={`${field}-error`} className="field-error">{errors[field]}</span> : null;
  }

  function field(name: keyof typeof values) {
    return {
      name,
      value: values[name],
      onChange: (event: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement>) => update(name, event.target.value),
      'aria-invalid': Boolean(errors[name]),
      'aria-describedby': errors[name] ? `${name}-error` : undefined,
    };
  }

  function changeCapacity(delta: number) {
    setCapacity((previous) => Math.max(1, Math.min(100, previous + delta)));
  }

  return (
    <main className="screen">
      <Header title="Новая встреча" back={() => { if (!create.busy) back(); }} />
      <form className="create-form" onSubmit={submit} noValidate aria-busy={create.busy}>
        <fieldset disabled={create.busy}>
          <label className="field"><span>Название</span><input {...field('title')} maxLength={120} required placeholder="Вечер настолок" />{feedback('title')}</label>
          <label className="field"><span>Описание</span><textarea {...field('description')} maxLength={5000} required placeholder="Расскажи, что вы будете делать" />{feedback('description')}</label>
          <label className="field"><span>Город</span><input {...field('city')} maxLength={100} required placeholder="Санкт-Петербург" />{feedback('city')}</label>
          <div className="field">
            <label htmlFor="publicLocation">Место для всех</label>
            <div className="field-control">
              <input id="publicLocation" {...field('publicLocation')} maxLength={300} placeholder="Например, м. Петроградская" />
              <button type="button" className="field-icon field-icon--button" aria-label="Указать координаты публичного места" aria-expanded={coordinates} title="Указать координаты публичного места" onClick={() => showCoordinates(!coordinates)}><Icon name="pin-field" /></button>
            </div>
            {feedback('publicLocation')}
          </div>
          {coordinates && <div className="two-fields">
            <label className="field"><span>Широта</span><input {...field('latitude')} type="number" step="any" min={-90} max={90} />{feedback('latitude')}</label>
            <label className="field"><span>Долгота</span><input {...field('longitude')} type="number" step="any" min={-180} max={180} />{feedback('longitude')}</label>
          </div>}
          <label className="field">
            <span>Точный адрес · необязательно</span>
            <div className="field-control"><input {...field('privateAddress')} maxLength={500} placeholder="Улица, дом, квартира" aria-describedby="private-address-hint" /><span className="field-icon"><Icon name="lock" /></span></div>
            <small id="private-address-hint">Виден только после одобрения заявки</small>
          </label>
          <div className="two-fields">
            <label className="field"><span>Дата</span><div className="field-control"><input {...field('date')} type="date" required /><span className="field-icon field-icon--picker"><Icon name="calendar" /></span></div></label>
            <label className="field"><span>Время · местное</span><div className="field-control"><input {...field('time')} type="time" required aria-invalid={Boolean(errors.date)} aria-describedby={errors.date ? 'date-error' : undefined} /><span className="field-icon field-icon--picker"><Icon name="clock" /></span></div></label>
            {feedback('date')}
          </div>
          <div className="capacity-row">
            <div><strong>Сколько гостей?</strong><small>От 1 до 100, без тебя</small></div>
            <div className="stepper" aria-label="Число гостей">
              <button type="button" aria-label="Уменьшить число гостей" disabled={capacity <= 1} onClick={() => changeCapacity(-1)}><Icon name="minus" /></button>
              <output aria-live="polite">{capacity}</output>
              <button type="button" aria-label="Увеличить число гостей" disabled={capacity >= 100} onClick={() => changeCapacity(1)}><Icon name="plus" /></button>
            </div>
          </div>
        </fieldset>
        <InlineError error={create.error} />
        {create.error && uncertain && <p className="muted create-retry">Результат запроса неизвестен. Чтобы повторить отправку той же встречи, оставь поля без изменений.</p>}
        <footer className="create-footer">
          <p className="muted">После создания встречу увидят все.</p>
          <button className="button primary" disabled={create.busy}>{create.busy ? 'Создаём встречу…' : create.error && uncertain ? 'Повторить отправку' : 'Создать встречу'}</button>
        </footer>
      </form>
    </main>
  );
}
