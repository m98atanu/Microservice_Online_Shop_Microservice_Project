import { CommonModule } from '@angular/common';
import { Component, EventEmitter, inject, Input, OnChanges, Output, SimpleChanges } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { FeedbackAware } from '../../core/feedback-aware';
import { describeRequestError, describeVerificationError } from '../../core/error-message';
import { CustomerAndAllOrderDetails, CustomerProfile, OrderDetails } from '../../models/api.models';

/** Signed-in customer profile, order/address history, and verified email changes. */
@Component({
  selector: 'retail-profile-panel',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './profile-panel.component.html'
})
export class ProfilePanelComponent extends FeedbackAware implements OnChanges {
  private readonly api = inject(ApiService);
  readonly auth = inject(AuthService);

  @Input() open = false;
  @Output() closed = new EventEmitter<void>();

  profileNewEmail = '';
  emailVerificationPending = false;
  currentEmailVerificationCode = '';
  newEmailVerificationCode = '';
  profileOrders: CustomerAndAllOrderDetails | null = null;
  expandedOrderId: number | null = null;
  profileCustomer: CustomerProfile | null = null;
  profileAddressHistory: Array<Record<string, unknown>> = [];

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['open']?.currentValue && this.isCustomer) this.loadProfile();
  }

  get isAuthenticated(): boolean { return this.auth.isAuthenticated; }
  get isCustomer(): boolean { return this.auth.role === 'customer'; }
  get areEmailChangeCodesValid(): boolean {
    return /^\d{6}$/.test(this.currentEmailVerificationCode) && /^\d{6}$/.test(this.newEmailVerificationCode);
  }

  toggleOrderDetails(orderId: number): void {
    this.expandedOrderId = this.expandedOrderId === orderId ? null : orderId;
  }

  profileOrderTotal(order: OrderDetails): number {
    return (order.lineItems ?? []).reduce((sum, item) => sum + item.price * item.quantity, 0);
  }

  closePanel(): void { this.closed.emit(); }

  requestEmailChange(): void {
    if (!this.profileNewEmail.trim()) { this.errorMessage = 'Enter the new email address first.'; return; }
    this.busyAction = 'email verification';
    this.clearNotice();
    this.api.requestEmailChange(this.profileNewEmail).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: result => {
        this.emailVerificationPending = true;
        this.currentEmailVerificationCode = '';
        this.newEmailVerificationCode = '';
        this.message = result;
      },
      error: error => this.errorMessage = describeVerificationError(error)
    });
  }

  confirmEmailChange(): void {
    if (!this.areEmailChangeCodesValid) {
      this.errorMessage = 'Enter both six-digit verification codes to continue.';
      return;
    }
    this.busyAction = 'email update';
    this.clearNotice();
    this.api.confirmEmailChange(this.currentEmailVerificationCode, this.newEmailVerificationCode)
      .pipe(finalize(() => this.busyAction = null)).subscribe({
        next: result => {
          this.auth.clearToken();
          this.emailVerificationPending = false;
          this.message = result;
          this.closed.emit();
        },
        error: error => this.errorMessage = describeVerificationError(error)
      });
  }

  private loadProfile(): void {
    this.api.getCurrentCustomer().subscribe({
      next: customer => {
        this.profileCustomer = customer;
        this.api.getMyOrders().subscribe({
          next: orders => this.profileOrders = orders,
          error: error => this.errorMessage = describeRequestError(error)
        });
        this.api.getMyAddressHistory().subscribe({
          next: history => this.profileAddressHistory = history.filter(address => address['addressType'] === 'SHIPPING'),
          error: error => this.errorMessage = describeRequestError(error)
        });
      },
      error: error => this.errorMessage = describeRequestError(error)
    });
  }

}
