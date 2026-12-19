import { HttpErrorResponse } from '@angular/common/http';

/** Convert API failures into user-facing text without exposing stack traces. */
export function describeRequestError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return 'The API Gateway could not be reached. Check that it is running.';
    const body = error.error as unknown;
    if (typeof body === 'string' && body.trim()) return `Request failed (${error.status}): ${body}`;
    if (body && typeof body === 'object' && 'message' in body) {
      const detail = (body as { message: unknown }).message;
      if (typeof detail === 'string') return `Request failed (${error.status}): ${detail}`;
    }
    return `Request failed with HTTP ${error.status} ${error.statusText}.`;
  }
  return error instanceof Error ? error.message : 'An unexpected error occurred.';
}

export function describeLoginError(error: unknown, role: 'admin' | 'customer'): string {
  if (!(error instanceof HttpErrorResponse)) return 'Unable to sign in. Please check your details and try again.';
  if (error.status === 0) return 'The API Gateway could not be reached. Check that it is running.';
  if (error.status === 401) return 'Email or password is incorrect. Check your credentials and try again.';
  if (error.status === 403) {
    return role === 'admin'
      ? 'This account does not have Admin Access. Use an approved admin account or switch to Store Operations.'
      : 'This account does not have Store Operations access. Use a customer account to sign in here.';
  }
  if (error.status >= 500) return 'The sign-in service is temporarily unavailable. Please try again shortly.';
  return 'Unable to sign in with these details. Check the email, password, and selected section.';
}

export function describeVerificationError(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) return 'Verification could not be completed. Check the details and try again.';
  if (error.status === 0) return 'The API Gateway could not be reached. Check that it is running.';
  if (error.status === 400) return 'The verification code or submitted details are invalid. Check them and try again.';
  if (error.status === 404) return 'No active verification request was found. Request new codes and try again.';
  if (error.status === 409) return 'That email address is already in use or a request is already pending.';
  if (error.status === 410) return 'The verification codes expired. Request new codes and try again.';
  if (error.status === 423) return 'Too many incorrect attempts. Request new codes and try again.';
  if (error.status >= 500) return 'The email verification service is temporarily unavailable. Please try again shortly.';
  return 'Email verification could not be completed. Review the details and try again.';
}
