import { Injectable } from '@angular/core';

@Injectable({
  providedIn: 'root'
})

export class AuthService {
  private currentToken: string | null = null;
  private currentEmail: string | null = null;
  private currentRole: 'admin' | 'customer' | null = null;
  private currentCustomerId: number | null = null;

  constructor() {
    // Keep the login through a page refresh in this tab, but discard it when
    // the browser tab's session ends.
    try {
      this.currentToken = sessionStorage.getItem('retail.auth.token');
      this.currentEmail = sessionStorage.getItem('retail.auth.email');
      const role = sessionStorage.getItem('retail.auth.role');
      this.currentRole = role === 'admin' || role === 'customer' ? role : null;
      if (!this.currentToken || !this.currentEmail || !this.currentRole) this.clearToken();
    } catch {
      // Storage can be unavailable in restricted browser contexts.
    }
  }

  get token(): string | null {
    return this.currentToken;
  }

  get email(): string | null {
    return this.currentEmail;
  }

  get role(): 'admin' | 'customer' | null {
    return this.currentRole;
  }

  get customerId(): number | null {
    return this.currentCustomerId;
  }

  getToken(): string | null {
    return this.currentToken;
  }

  get isAuthenticated(): boolean {
    return this.currentToken !== null;
  }

  setToken(token: string): void {
    this.currentToken = token;
    this.persistSession();
  }

  setSession(token: string, email: string, role: 'admin' | 'customer'): void {
    this.currentToken = token;
    this.currentEmail = email;
    this.currentRole = role;
    this.persistSession();
  }

  setCustomerId(customerId: number): void {
    this.currentCustomerId = customerId;
  }

  clearToken(): void {
    this.currentToken = null;
    this.currentEmail = null;
    this.currentRole = null;
    this.currentCustomerId = null;
    try {
      sessionStorage.removeItem('retail.auth.token');
      sessionStorage.removeItem('retail.auth.email');
      sessionStorage.removeItem('retail.auth.role');
    } catch {
      // Ignore unavailable browser storage.
    }
  }

  private persistSession(): void {
    try {
      if (this.currentToken) sessionStorage.setItem('retail.auth.token', this.currentToken);
      if (this.currentEmail) sessionStorage.setItem('retail.auth.email', this.currentEmail);
      if (this.currentRole) sessionStorage.setItem('retail.auth.role', this.currentRole);
    } catch {
      // The in-memory session still works if storage is unavailable.
    }
  }
  
}
