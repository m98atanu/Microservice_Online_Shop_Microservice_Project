import { inject } from '@angular/core';
import { FeedbackService } from './feedback.service';

/** Gives a screen simple message/error/loading properties backed by shared state. */
export abstract class FeedbackAware {
  protected readonly feedback = inject(FeedbackService);

  protected get message(): string { return this.feedback.message; }
  protected set message(value: string) { this.feedback.message = value; }
  protected get errorMessage(): string { return this.feedback.errorMessage; }
  protected set errorMessage(value: string) { this.feedback.errorMessage = value; }
  protected get busyAction(): string | null { return this.feedback.busyAction; }
  protected set busyAction(value: string | null) { this.feedback.busyAction = value; }

  protected clearNotice(): void { this.feedback.clear(); }
}
