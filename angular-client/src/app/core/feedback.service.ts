import { Injectable } from '@angular/core';

/** Shared banner and loading state used by the app shell and feature screens. */
@Injectable({ providedIn: 'root' })
export class FeedbackService {
  message = '';
  errorMessage = '';
  busyAction: string | null = null;

  clear(): void {
    this.message = '';
    this.errorMessage = '';
  }
}
