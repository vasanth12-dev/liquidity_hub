import { Injectable, signal, computed } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Observable, map, tap } from 'rxjs';
import { environment } from '../../environments/environment';
import { ApiResponse, LoginResponse, UserRole } from './models';

interface StoredSession {
  token: string;
  userId: number;
  name: string;
  role: UserRole;
}

const STORAGE_KEY = 'lh.session';

/**
 * Holds the JWT session, exposes the current user as a signal, and provides
 * login/logout plus role-based helpers used to drive the UI.
 */
@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly base = environment.apiBaseUrl;
  private readonly _session = signal<StoredSession | null>(this.readStorage());

  readonly session = this._session.asReadonly();
  readonly isLoggedIn = computed(() => this._session() !== null);
  readonly currentName = computed(() => this._session()?.name ?? '');
  readonly currentRole = computed<UserRole | null>(() => this._session()?.role ?? null);

  constructor(private http: HttpClient) {}

  login(email: string, password: string): Observable<LoginResponse> {
    return this.http
      .post<ApiResponse<LoginResponse>>(`${this.base}/auth/login`, { email, password })
      .pipe(
        map((r) => r.data),
        tap((data) => this.store({ token: data.token, userId: data.userId, name: data.name, role: data.role })),
      );
  }

  logout(): void {
    localStorage.removeItem(STORAGE_KEY);
    this._session.set(null);
  }

  get token(): string | null {
    return this._session()?.token ?? null;
  }

  get role(): UserRole | null {
    return this._session()?.role ?? null;
  }

  hasAnyRole(...roles: UserRole[]): boolean {
    const r = this.role;
    return r !== null && roles.includes(r);
  }

  private store(session: StoredSession): void {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(session));
    this._session.set(session);
  }

  private readStorage(): StoredSession | null {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      return null;
    }
    try {
      return JSON.parse(raw) as StoredSession;
    } catch {
      return null;
    }
  }
}
