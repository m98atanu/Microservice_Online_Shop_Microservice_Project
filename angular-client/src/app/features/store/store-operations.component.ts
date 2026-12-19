import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, EventEmitter, inject, OnDestroy, OnInit, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, catchError, filter, finalize, of, switchMap, take, throwError, timeout, timer } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { FeedbackAware } from '../../core/feedback-aware';
import { describeLoginError, describeRequestError, describeVerificationError } from '../../core/error-message';
import {
  CartLineItem,
  CatalogProduct,
  CheckoutStatus,
  CustomerAddress,
  CustomerCreateRequest,
  CustomerRegistration,
  ProductCatalogPage
} from '../../models/api.models';

/** Customer sign-up, catalogue, cart, address selection, and checkout. */
@Component({
  selector: 'retail-store-operations',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './store-operations.component.html'
})
export class StoreOperationsComponent extends FeedbackAware implements OnInit, OnDestroy {
  private readonly api = inject(ApiService);
  readonly auth = inject(AuthService);

  @Output() loggedOut = new EventEmitter<void>();

  customerRegistration: CustomerRegistration = { customerName: '', customerEmail: '', password: '' };
  customerLogin = { email: '', password: '' };
  customerProfileReady = false;
  profileSetupRequired = false;
  accountCreated = false;
  customerSignupVerificationPending = false;
  signupVerificationCode = '';
  showRegistrationPassword = false;
  showLoginPassword = false;

  searchTerm = '';
  products: CatalogProduct[] = [];
  catalogPage: ProductCatalogPage | null = null;
  pageIndex = 0;
  readonly pageSize = 20;
  cartItems: CartLineItem[] = [];
  checkoutOpen = false;
  checkoutStatus: CheckoutStatus | null = null;
  paymentCountdown = 0;
  private paymentCountdownTimer: ReturnType<typeof setInterval> | null = null;

  private customerProfile: import('../../models/api.models').CustomerProfile | null = null;
  private addressHistory: Array<Record<string, unknown>> = [];
  savedShippingAddresses: Array<{ key: string; label: string; address: CustomerAddress }> = [];
  selectedShippingAddressKey = '';
  addingShippingAddress = false;
  newShippingAddress: CustomerAddress = this.emptyAddress();

  ngOnInit(): void {
    if (this.isCustomer) this.loadCustomerSession();
  }

  ngOnDestroy(): void { this.stopPaymentCountdown(); }

  get isCustomer(): boolean { return this.auth.role === 'customer'; }
  get isAdmin(): boolean { return this.auth.role === 'admin'; }
  get isSignupCodeValid(): boolean { return /^\d{6}$/.test(this.signupVerificationCode); }
  get cartTotal(): number { return this.cartItems.reduce((sum, item) => sum + item.price * item.quantity, 0); }

  registerCustomer(): void {
    this.clearNotice();
    this.busyAction = 'customer registration';
    this.api.registerCustomer(this.customerRegistration).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: () => {
        this.customerLogin.email = this.customerRegistration.customerEmail.trim().toLowerCase();
        this.customerLogin.password = '';
        this.customerSignupVerificationPending = true;
        this.signupVerificationCode = '';
        this.message = 'A six-digit verification code was sent to your email. Verify it to create your account.';
      },
      error: error => this.errorMessage = describeVerificationError(error)
    });
  }

  verifyCustomerSignup(): void {
    if (!this.isSignupCodeValid) { this.errorMessage = 'Enter the six-digit code sent to your email.'; return; }
    this.busyAction = 'customer email verification';
    this.clearNotice();
    this.api.verifyCustomerRegistration(this.customerRegistration.customerEmail.trim().toLowerCase(), this.signupVerificationCode)
      .pipe(finalize(() => this.busyAction = null)).subscribe({
        next: result => {
          this.customerSignupVerificationPending = false;
          this.signupVerificationCode = '';
          this.customerRegistration.password = '';
          this.accountCreated = true;
          this.message = result;
        },
        error: error => this.errorMessage = describeVerificationError(error)
      });
  }

  loginCustomer(): void {
    this.clearNotice();
    this.busyAction = 'customer login';
    const email = this.customerLogin.email.trim().toLowerCase();
    this.api.login(email, this.customerLogin.password, 'customer').pipe(finalize(() => this.busyAction = null)).subscribe({
      next: result => {
        this.auth.setSession(result.token, email, 'customer');
        this.message = 'Welcome back.';
        this.loadCustomerSession();
      },
      error: error => this.errorMessage = describeLoginError(error, 'customer')
    });
  }

  completeCustomerProfile(): void {
    const profile: CustomerCreateRequest = {
      customerName: this.customerRegistration.customerName.trim(),
      customerEmail: this.auth.email ?? this.customerRegistration.customerEmail.trim().toLowerCase(),
      customerShippingAddress: this.emptyAddress()
    };
    this.busyAction = 'customer profile setup';
    this.clearNotice();
    this.api.createCustomer(profile).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: () => { this.profileSetupRequired = false; this.loadCustomerSession(); },
      error: error => this.errorMessage = describeRequestError(error)
    });
  }

  logout(): void {
    this.auth.clearToken();
    this.loggedOut.emit();
    this.customerProfileReady = false;
    this.profileSetupRequired = false;
    this.accountCreated = false;
    this.customerSignupVerificationPending = false;
    this.cartItems = [];
    this.products = [];
    this.catalogPage = null;
    this.checkoutOpen = false;
    this.checkoutStatus = null;
    this.stopPaymentCountdown();
    this.message = 'You have been logged out.';
    this.errorMessage = '';
  }

  loadProducts(resetPage = false): void {
    if (resetPage) this.pageIndex = 0;
    this.busyAction = 'catalogue';
    this.api.getProducts(this.searchTerm.trim(), this.pageIndex, this.pageSize)
      .pipe(finalize(() => this.busyAction = null)).subscribe({
        next: page => { this.catalogPage = page; this.products = page.content; },
        error: error => this.errorMessage = describeRequestError(error)
      });
  }

  setPage(page: number): void {
    if (this.catalogPage && page >= 0 && page < this.catalogPage.totalPages) {
      this.pageIndex = page;
      this.loadProducts();
    }
  }

  addToCart(product: CatalogProduct): void {
    const existing = this.cartItems.find(item => item.productId === product.productId);
    if (product.availableQuantity < 1) return;
    const next = existing
      ? this.cartItems.map(item => item.productId === product.productId
        ? { ...item, quantity: Math.min(item.quantity + 1, product.availableQuantity), availableQuantity: product.availableQuantity }
        : item)
      : [...this.cartItems, {
        itemId: 0, productId: product.productId, productName: product.productName,
        quantity: 1, price: product.productPrice, availableQuantity: product.availableQuantity
      }];
    this.persistCart(next, `${product.productName} added to your cart.`);
  }

  changeQuantity(item: CartLineItem, delta: number): void {
    const quantity = item.quantity + delta;
    if (quantity > item.availableQuantity) return;
    const next = quantity < 1
      ? this.cartItems.filter(cartItem => cartItem.productId !== item.productId)
      : this.cartItems.map(cartItem => cartItem.productId === item.productId ? { ...cartItem, quantity } : cartItem);
    this.persistCart(next, 'Cart updated.');
  }

  startCheckout(): void {
    if (this.cartItems.length === 0) return;
    this.checkoutOpen = true;
    this.addingShippingAddress = this.savedShippingAddresses.length === 0;
    if (!this.selectedShippingAddressKey && this.savedShippingAddresses.length) {
      this.selectedShippingAddressKey = this.savedShippingAddresses[0].key;
    }
    this.clearNotice();
    this.api.getMyCheckoutStatus().subscribe({
      next: status => {
        this.checkoutStatus = status;
        if (status.status === 'PROCESSING') this.waitForCheckoutResult();
      },
      error: error => this.errorMessage = describeRequestError(error)
    });
  }

  payForOrder(): void {
    if (this.checkoutStatus?.status === 'PROCESSING') {
      this.errorMessage = 'Your previous order is still processing. Wait for its result before submitting another order.';
      this.waitForCheckoutResult();
      return;
    }
    const selected = this.savedShippingAddresses.find(item => item.key === this.selectedShippingAddressKey);
    if (!selected) { this.errorMessage = 'Add and select a shipping address before paying.'; return; }

    this.busyAction = 'payment';
    this.clearNotice();
    this.api.saveMyShippingAddress(selected.address).pipe(
      switchMap(() => this.api.placeMyOrder(selected.address)),
      finalize(() => this.busyAction = null)
    ).subscribe({
      next: submission => {
        this.checkoutStatus = {
          customerId: this.auth.customerId ?? 0, orderId: 0, status: 'PROCESSING',
          message: 'Payment submitted. Waiting for inventory and order confirmation.'
        };
        this.message = 'Payment submitted securely. Your order is processing.';
        this.startPaymentCountdown(submission.cancellationExpiresAtEpochMillis);
        this.waitForCheckoutResult();
      },
      error: error => {
        if (error instanceof HttpErrorResponse && error.status === 409) {
          this.api.getMyCheckoutStatus().subscribe({
            next: status => {
              this.checkoutStatus = status;
              this.message = status.message || 'An order is already processing.';
              this.errorMessage = '';
              if (status.status === 'PROCESSING') this.waitForCheckoutResult();
            },
            error: statusError => this.errorMessage = describeRequestError(statusError)
          });
        } else this.errorMessage = describeRequestError(error);
      }
    });
  }

  cancelPayment(): void {
    if (this.paymentCountdown <= 0 || this.busyAction !== null) return;
    this.busyAction = 'cancellation request';
    this.api.cancelMyPayment().pipe(finalize(() => this.busyAction = null)).subscribe({
      next: result => {
        this.stopPaymentCountdown();
        this.message = result;
        if (this.checkoutStatus) this.checkoutStatus.message = result;
      },
      error: error => this.errorMessage = describeRequestError(error)
    });
  }

  saveNewShippingAddress(): void {
    const address = { ...this.newShippingAddress, addressId: 0 };
    this.busyAction = 'saving shipping address';
    this.clearNotice();
    this.api.saveMyShippingAddress(address).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: () => {
        if (this.customerProfile) this.customerProfile.customerShippingAddress = address;
        this.refreshShippingAddresses(this.customerProfile ?? {
          customerId: this.auth.customerId ?? 0, customerName: '', customerEmail: this.auth.email ?? '',
          customerShippingAddress: address
        }, this.addressHistory);
        this.selectedShippingAddressKey = this.addressKey(address);
        this.addingShippingAddress = false;
        this.newShippingAddress = this.emptyAddress();
        this.message = 'Shipping address saved and selected.';
      },
      error: error => this.errorMessage = describeRequestError(error)
    });
  }

  private loadCustomerSession(): void {
    this.api.getCurrentCustomer().pipe(
      catchError(error => {
        const emailMatchesSignup = (this.customerRegistration.customerEmail || '').trim().toLowerCase()
          === (this.auth.email || '').trim().toLowerCase();
        const signupName = this.customerRegistration.customerName.trim();
        if (error instanceof HttpErrorResponse && error.status === 404 && emailMatchesSignup && signupName) {
          const profile: CustomerCreateRequest = {
            customerName: signupName, customerEmail: this.auth.email ?? '',
            customerShippingAddress: this.emptyAddress()
          };
          return this.api.createCustomer(profile).pipe(switchMap(() => this.api.getCurrentCustomer()));
        }
        return throwError(() => error);
      }),
      switchMap(profile => {
        this.auth.setCustomerId(profile.customerId);
        this.customerProfileReady = true;
        this.profileSetupRequired = false;
        this.customerProfile = profile;
        return this.api.getMyAddressHistory().pipe(
          catchError(error => { this.errorMessage = describeRequestError(error); return of([]); }),
          switchMap(history => {
            this.addressHistory = history.filter(address => address['addressType'] === 'SHIPPING');
            this.refreshShippingAddresses(profile, this.addressHistory);
            return this.api.getMyCheckoutStatus().pipe(
              catchError(error => { this.errorMessage = describeRequestError(error); return of(null); }),
              switchMap(status => {
                if (status) this.checkoutStatus = status;
                return this.api.getMyCart();
              })
            );
          })
        );
      })
    ).subscribe({
      next: cart => { this.cartItems = cart.lineItems ?? []; this.loadProducts(); },
      error: error => {
        this.customerProfileReady = false;
        this.profileSetupRequired = error instanceof HttpErrorResponse && error.status === 404;
        if (this.profileSetupRequired) this.customerRegistration.customerEmail = this.auth.email ?? '';
        else this.errorMessage = describeRequestError(error);
      }
    });
  }

  private refreshShippingAddresses(customer: import('../../models/api.models').CustomerProfile,
      history: Array<Record<string, unknown>>): void {
    const addresses: CustomerAddress[] = [];
    if (this.isCompleteAddress(customer.customerShippingAddress)) addresses.push(customer.customerShippingAddress);
    for (const row of history) {
      if (row['addressType'] !== 'SHIPPING') continue;
      const address: CustomerAddress = {
        addressId: 0, doorNo: Number(row['doorNo'] ?? 0), streetName: String(row['streetName'] ?? ''),
        layout: String(row['layout'] ?? ''), city: String(row['city'] ?? ''), pincode: Number(row['pincode'] ?? 0)
      };
      if (this.isCompleteAddress(address)) addresses.push(address);
    }
    const distinct = new Map<string, CustomerAddress>();
    addresses.forEach(address => { if (!distinct.has(this.addressKey(address))) distinct.set(this.addressKey(address), address); });
    this.savedShippingAddresses = Array.from(distinct, ([key, address]) => ({
      key, address, label: `${address.doorNo} ${address.streetName}, ${address.layout}, ${address.city} ${address.pincode}`
    }));
    if (this.savedShippingAddresses.length && !this.savedShippingAddresses.some(item => item.key === this.selectedShippingAddressKey)) {
      this.selectedShippingAddressKey = this.savedShippingAddresses[0].key;
    }
  }

  private persistCart(next: CartLineItem[], successMessage: string): void {
    this.busyAction = 'cart';
    this.clearNotice();
    this.api.updateMyCart(next).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: () => { this.cartItems = next; this.message = successMessage; },
      error: error => this.errorMessage = describeRequestError(error)
    });
  }

  private waitForCheckoutResult(): void {
    const terminalStatus = (status: CheckoutStatus) => status.status === 'SUCCESS' || status.status === 'FAILED';
    timer(0, 1000).pipe(
      switchMap(() => this.api.getMyCheckoutStatus()),
      filter(terminalStatus), take(1), timeout({ first: 45000 })
    ).subscribe({
      next: status => {
        this.stopPaymentCountdown();
        this.checkoutStatus = status;
        this.message = status.message;
        if (status.status === 'SUCCESS') { this.cartItems = []; this.loadProducts(); }
      },
      error: () => this.api.getMyCheckoutStatus().subscribe({
        next: status => {
          this.checkoutStatus = status;
          this.errorMessage = status.status === 'PROCESSING'
            ? 'The order is still processing. Do not submit it again; check back shortly.'
            : status.message;
        },
        error: () => this.errorMessage = 'Could not refresh the order status. Check again before retrying.'
      })
    });
  }

  private startPaymentCountdown(expiresAt: number): void {
    this.stopPaymentCountdown();
    this.paymentCountdown = Math.max(0, Math.ceil((expiresAt - Date.now()) / 1000));
    this.paymentCountdownTimer = setInterval(() => {
      this.paymentCountdown = Math.max(0, Math.ceil((expiresAt - Date.now()) / 1000));
      if (this.paymentCountdown === 0) this.stopPaymentCountdown();
    }, 100);
  }

  private stopPaymentCountdown(): void {
    if (this.paymentCountdownTimer !== null) clearInterval(this.paymentCountdownTimer);
    this.paymentCountdownTimer = null;
    this.paymentCountdown = 0;
  }

  private addressKey(address: CustomerAddress): string {
    return [address.doorNo, address.streetName, address.layout, address.city, address.pincode].join('|').trim().toLowerCase();
  }

  private isCompleteAddress(address: CustomerAddress | null | undefined): address is CustomerAddress {
    return !!address && !!address.streetName?.trim() && !!address.city?.trim() && address.pincode > 0;
  }

  private emptyAddress(): CustomerAddress {
    return { addressId: 0, doorNo: 0, streetName: '', layout: '', city: '', pincode: 0 };
  }

}
