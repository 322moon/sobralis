export interface User {
  id: string;
  email: string;
  name: string;
  createdAt: string;
}

export interface Session {
  user: User;
  authorization: string;
}

export interface EventInput {
  title: string;
  description: string;
  city: string;
  publicLocation: string | null;
  privateAddress: string | null;
  latitude: number | null;
  longitude: number | null;
  startsAt: string;
  capacity: number;
}

export interface Meeting extends EventInput {
  id: string;
  organizerId: string;
  status: 'ACTIVE' | 'CANCELLED';
  createdAt: string;
}

export type ApplicationStatus = 'PENDING' | 'APPROVED' | 'REJECTED' | 'WITHDRAWN';
export type Decision = 'APPROVED' | 'REJECTED';

export interface Application {
  id: string;
  eventId: string;
  userId: string;
  status: ApplicationStatus;
  createdAt: string;
}

export interface Notification {
  id: string;
  eventId: string;
  applicationId: string;
  decision: Decision;
  createdAt: string;
}

export class ApiError extends Error {
  constructor(message: string, readonly status: number, readonly code?: string) {
    super(message);
    this.name = 'ApiError';
  }
}

export function basicAuthorization(email: string, password: string) {
  const bytes = new TextEncoder().encode(`${email.trim().toLowerCase()}:${password}`);
  return `Basic ${btoa(String.fromCharCode(...bytes))}`;
}

interface RequestOptions {
  method?: 'POST' | 'PATCH';
  authorization?: string;
  body?: unknown;
  idempotencyKey?: string;
  signal?: AbortSignal;
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const timeout = AbortSignal.timeout(10_000);
  const signal = options.signal ? AbortSignal.any([options.signal, timeout]) : timeout;
  const headers = new Headers({ Accept: 'application/json, application/problem+json' });
  if (options.authorization) headers.set('Authorization', options.authorization);
  if (options.body !== undefined) headers.set('Content-Type', 'application/json');
  if (options.idempotencyKey) headers.set('Idempotency-Key', options.idempotencyKey);

  let response: Response;
  try {
    response = await fetch(`/api/v1${path}`, {
      method: options.method ?? 'GET',
      headers,
      body: options.body === undefined ? undefined : JSON.stringify(options.body),
      credentials: 'omit',
      cache: 'no-store',
      signal,
    });
  } catch (error) {
    if (options.signal?.aborted) throw error;
    if (timeout.aborted) throw new ApiError('Сервер отвечает слишком долго. Попробуй ещё раз.', 504);
    throw new ApiError('Не удалось связаться с сервером. Проверь подключение и попробуй ещё раз.', 0);
  }

  if (!response.ok) {
    const problem = await response.json().catch(() => null) as { detail?: string; code?: string } | null;
    const fallback = response.status === 503
      ? 'Сервис временно недоступен. Попробуй ещё раз.'
      : 'Не удалось выполнить запрос. Попробуй ещё раз.';
    throw new ApiError(problem?.detail || fallback, response.status, problem?.code);
  }

  if (response.status === 204) return undefined as T;
  return response.json();
}

export function errorMessage(error: unknown) {
  return error instanceof ApiError ? error.message : 'Не удалось получить ответ сервера. Попробуй ещё раз.';
}

export const statusLabels: Record<ApplicationStatus, string> = {
  PENDING: 'Ожидает',
  APPROVED: 'Одобрена',
  REJECTED: 'Отклонена',
  WITHDRAWN: 'Отозвана',
};

export function dateLabel(iso: string, month: 'short' | 'long' = 'short') {
  const date = new Date(iso);
  const day = new Intl.DateTimeFormat('ru-RU', { day: 'numeric', month }).format(date).replace(/\.$/, '');
  const time = new Intl.DateTimeFormat('ru-RU', { hour: '2-digit', minute: '2-digit' }).format(date);
  return `${day} · ${time}`;
}

export function capacityLabel(capacity: number) {
  return `До ${capacity} ${capacity === 1 ? 'гостя' : 'гостей'}`;
}

export function publicPlace(meeting: Meeting) {
  if (meeting.publicLocation) return meeting.publicLocation;
  if (meeting.latitude != null && meeting.longitude != null) return `${meeting.latitude}, ${meeting.longitude}`;
  return meeting.city;
}

export function isOpen(meeting: Meeting) {
  return meeting.status === 'ACTIVE' && Date.parse(meeting.startsAt) > Date.now();
}
