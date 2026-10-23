import type { AuthResult, Self, User } from './models';

export class ApiError extends Error {
  constructor(public readonly status: number, public readonly code: string, public readonly traceId?: string) {
    super(code); this.name = 'ApiError';
  }
}
export interface SessionState { user: User | null; booting: boolean; notice: string | null }
type Transport = typeof fetch;
export class Api {
  private csrfToken: string | null = null;
  private generation = 0;
  private authQueue: Promise<unknown> = Promise.resolve();
  private bootPromise: Promise<void> | null = null;
  private listeners = new Set<() => void>();
  private state: SessionState = { user: null, booting: true, notice: null };
  constructor(private readonly transport: Transport = (...args) => fetch(...args)) {}
  subscribe = (listener: () => void) => { this.listeners.add(listener); return () => this.listeners.delete(listener); };
  snapshot = () => this.state;
  private update(patch: Partial<SessionState>) { this.state = { ...this.state, ...patch }; this.listeners.forEach(listener => listener()); }
  private clear(notice: string | null = null) { this.generation++; this.csrfToken = null; this.update({ user: null, notice }); }
  private accept(result: AuthResult) { this.csrfToken = result.csrfToken; this.update({ user: result.user, notice: null }); }
  private checkGeneration(generation: number) {
    if (generation !== this.generation) throw new ApiError(409, 'SESSION_CHANGED');
  }
  private async decode<T>(response: Response): Promise<T> {
    if (!response.ok) {
      const problem: unknown = await response.json().catch(() => null);
      const record = problem && typeof problem === 'object' ? problem as Record<string, unknown> : {};
      throw new ApiError(response.status, typeof record.code === 'string' ? record.code : 'REQUEST_FAILED',
        typeof record.traceId === 'string' ? record.traceId : undefined);
    }
    if (response.status === 204) return undefined as T;
    if (response.headers.get('Content-Type')?.startsWith('image/webp')) return response.blob() as Promise<T>;
    return response.json() as Promise<T>;
  }
  private send(path: string, init: RequestInit = {}) {
    if (!path.startsWith('/') || path.startsWith('//') || path.includes('\\')) throw new Error('API path must be relative');
    const headers = new Headers(init.headers);
    headers.set('Accept', 'application/json');
    if (init.body) headers.set('Content-Type', 'application/json');
    if (!['GET', 'HEAD', 'OPTIONS'].includes((init.method ?? 'GET').toUpperCase()) && this.csrfToken) headers.set('X-CSRF-Token', this.csrfToken);
    return this.transport(`/api/web/v1${path}`, { ...init, headers, credentials: 'same-origin', cache: 'no-store' });
  }
  boot() {
    this.bootPromise ??= this.resume().finally(() => this.update({ booting: false }));
    return this.bootPromise;
  }
  private async resume() {
    const generation = this.generation;
    for (let attempt = 0; attempt < 3; attempt++) {
      try {
        const result = await this.decode<Self>(await this.send('/me'));
        this.checkGeneration(generation);
        this.accept({ user: result, csrfToken: result.csrfToken });
        return;
      } catch (error) {
        if (generation !== this.generation) return;
        if (error instanceof ApiError && error.status === 401) { this.clear(); return; }
        const retryable = !(error instanceof ApiError) || [502, 503, 504].includes(error.status);
        if (!retryable || attempt === 2) {
          this.update({ notice: error instanceof ApiError ? error.code : 'NETWORK_ERROR' }); return;
        }
        await new Promise(resolve => setTimeout(resolve, 500 * 2 ** attempt));
        if (generation !== this.generation) return;
      }
    }
  }
  async request<T>(path: string, init: RequestInit = {}): Promise<T> {
    const generation = this.generation;
    const response = await this.send(path, init);
    this.checkGeneration(generation);
    if (response.status === 401) { this.clear('AUTHENTICATION_REQUIRED'); throw new ApiError(401, 'AUTHENTICATION_REQUIRED'); }
    const result = await this.decode<T>(response);
    this.checkGeneration(generation);
    return result;
  }
  private enqueue<T>(run: () => Promise<T>): Promise<T> {
    const result = this.authQueue.then(run, run);
    this.authQueue = result.catch(() => undefined);
    return result;
  }
  authenticate(mode: 'login', body: { username: string; password: string }) {
    const generation = ++this.generation;
    this.update({ user: null, notice: null });
    return this.enqueue(async () => {
      this.checkGeneration(generation);
      this.csrfToken = null;
      const result = await this.decode<AuthResult>(await this.send(`/auth/${mode}`, { method: 'POST', body: JSON.stringify(body) }));
      // Preserve the binding so a queued logout can revoke an in-flight login.
      this.csrfToken = result.csrfToken;
      this.checkGeneration(generation); this.accept(result);
    });
  }
  changePassword(currentPassword: string, newPassword: string) {
    const generation = this.generation;
    return this.enqueue(async () => {
      this.checkGeneration(generation);
      const response = await this.send('/auth/change-password', { method: 'POST', body: JSON.stringify({ currentPassword, newPassword }) });
      if (response.status === 401 && generation === this.generation) this.clear('AUTHENTICATION_REQUIRED');
      const result = await this.decode<AuthResult>(response);
      this.csrfToken = result.csrfToken;
      this.checkGeneration(generation); this.accept(result);
    });
  }
  logout() {
    const generation = ++this.generation;
    this.update({ user: null, notice: null });
    return this.enqueue(async () => {
      try {
        await this.decode<void>(await this.send('/auth/logout', { method: 'POST', body: '{}' }));
        if (generation === this.generation) this.clear();
      } catch { if (generation === this.generation) this.clear('LOGOUT_UNCONFIRMED'); }
    });
  }
  deleteAccount() {
    return this.enqueue(async () => {
      await this.write('/me', 'DELETE', { confirmation: 'DELETE' }, this.state.user?.version);
      this.clear();
    });
  }
  updateUser(user: User) { if (user.id === this.state.user?.id) this.update({ user }); }
  write<T>(path: string, method: string, body?: unknown, version?: string) {
    const payload = body === undefined && method.toUpperCase() === 'POST' ? {} : body;
    return this.request<T>(path, { method, ...(payload === undefined ? {} : { body: JSON.stringify(payload) }),
      headers: version ? { 'If-Match': `"${version}"` } : {} });
  }
}
export const api = new Api();
