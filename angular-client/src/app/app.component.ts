import { CommonModule } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, catchError, filter, finalize, of, switchMap, take, throwError, timeout, timer } from 'rxjs';
import { ApiService } from './core/api.service';
import { AuthService } from './core/auth.service';
import {
    AdminRegistration,
    CartLineItem,
    CatalogProduct,
    CheckoutStatus,
    CustomerAddress,
    CustomerCreateRequest,
    CustomerRegistration,
    ProductAndInventory,
    UpdateProductAndInventory,
    ProductCatalogPage
} from './models/api.models';
import { environment } from '../environments/environment';

type StoreView = 'admin' | 'store';

@Component({
    selector: 'retail-root',
    standalone: true,
    imports: [CommonModule, FormsModule],
    templateUrl: './app.component.html',
    styleUrl: './app.component.css'
})
export class AppComponent implements OnInit {
    private readonly api = inject(ApiService);
    readonly auth = inject(AuthService);

    readonly gatewayBaseUrl = environment.gatewayBaseUrl;
    readonly views: Array<{ id: StoreView; label: string }> = [
        { id: 'admin', label: 'Admin Access' },
        { id: 'store', label: 'Store Operations' }
    ];

    activeView: StoreView = 'admin';
    adminRegistration: AdminRegistration = { email: '', pwd: '', role: 'admin', reason: '' };
    adminLogin = { email: '', password: '' };
    customerRegistration: CustomerRegistration = { customerName: '', customerEmail: '', password: '' };
    customerLogin = { email: '', password: '' };
    product: ProductAndInventory = {
        productName: '', productDescription: '', productPrice: 0, quantity: 0
    };
    productUpdate = { productId: 0, productName: '', productDescription: '', productPrice: null as number | null, quantity: null as number | null };
    adminProductSearch = '';
    adminProductResults: CatalogProduct[] = [];
    selectedAdminProduct: CatalogProduct | null = null;
    editingProductFields = { productName: false, productDescription: false, productPrice: false, quantity: false };

    message = '';
    errorMessage = '';
    busyAction: string | null = null;
    customerProfileReady = false;
    profileSetupRequired = false;
    accountCreated = false;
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
    profileOpen = false;
    profileNewEmail = '';
    emailVerificationPending = false;
    currentEmailVerificationCode = '';
    newEmailVerificationCode = '';
    adminSignupVerificationPending = false;
    customerSignupVerificationPending = false;
    signupVerificationCode = '';
    adminApprovalToken = '';
    adminApprovalPending = false;
    profileOrders: import('./models/api.models').CustomerAndAllOrderDetails | null = null;
    expandedProfileOrderId: number | null = null;
    profileCustomer: import('./models/api.models').CustomerProfile | null = null;
    profileAddressHistory: Array<Record<string, unknown>> = [];
    savedShippingAddresses: Array<{ key: string; label: string; address: CustomerAddress }> = [];
    selectedShippingAddressKey = '';
    addingShippingAddress = false;
    newShippingAddress: CustomerAddress = { addressId: 0, doorNo: 0, streetName: '', layout: '', city: '', pincode: 0 };
    showAdminRegistrationPassword = false;
    showAdminLoginPassword = false;
    showCustomerRegistrationPassword = false;
    showCustomerLoginPassword = false;

    ngOnInit(): void {
        try {
            const savedView = sessionStorage.getItem('retail.activeView');
            if (savedView === 'admin' || savedView === 'store') this.activeView = savedView;
        } catch {
            // Keep the default section when browser storage is unavailable.
        }
        const query = new URLSearchParams(window.location.search);
        if (query.get('adminApproval') === 'true' && query.get('token')) {
            this.adminApprovalToken = query.get('token')!;
            this.adminApprovalPending = true;
            this.activeView = 'admin';
            this.selectView('admin');
        } else if (this.isCustomer) {
            this.loadCustomerSession();
        }
    }

    selectView(view: StoreView): void {
        this.activeView = view;
        try {
            sessionStorage.setItem('retail.activeView', view);
        } catch {
            // The section can still be changed for this page session.
        }
    }

    get isAdmin(): boolean { return this.auth.role === 'admin'; }
    get isCustomer(): boolean { return this.auth.role === 'customer'; }
    get isAuthenticated(): boolean { return this.auth.role !== null; }
    get isSignupCodeValid(): boolean { return /^\d{6}$/.test(this.signupVerificationCode); }
    get areEmailChangeCodesValid(): boolean {
        return /^\d{6}$/.test(this.currentEmailVerificationCode) && /^\d{6}$/.test(this.newEmailVerificationCode);
    }
    get cartTotal(): number {
        return this.cartItems.reduce((sum, item) => sum + item.price * item.quantity, 0);
    }

    toggleOrderDetails(orderId: number): void {
        this.expandedProfileOrderId = this.expandedProfileOrderId === orderId ? null : orderId;
    }

    profileOrderTotal(order: import('./models/api.models').OrderDetails): number {
        return (order.lineItems ?? []).reduce((sum, item) => sum + item.price * item.quantity, 0);
    }

    toggleProfile(): void {
        this.profileOpen = !this.profileOpen;
        if (this.profileOpen && this.isCustomer && this.customerProfileReady) {
            this.api.getCurrentCustomer().subscribe({ next: customer => {
                this.profileCustomer = customer;
                this.api.getMyOrders().subscribe({ next: orders => this.profileOrders = orders });
                this.api.getMyAddressHistory().subscribe({ next: history => {
                    const shippingHistory = history.filter(address => address['addressType'] === 'SHIPPING');
                    this.profileAddressHistory = shippingHistory;
                    this.refreshShippingAddresses(customer, shippingHistory);
                } });
            }, error: error => this.errorMessage = this.describeError(error) });
        }
    }

    registerAdmin(): void {
        this.clearNotice(); this.busyAction = 'admin email verification';
        this.api.registerAdmin(this.adminRegistration).pipe(finalize(() => this.busyAction = null)).subscribe({
            next: result => { this.adminSignupVerificationPending = true; this.signupVerificationCode = ''; this.message = result; },
            error: error => this.errorMessage = this.describeVerificationError(error)
        });
    }

    verifyAdminSignup(): void {
        if (!/^\d{6}$/.test(this.signupVerificationCode)) { this.errorMessage = 'Enter the six-digit code sent to your email.'; return; }
        this.busyAction = 'admin email verification'; this.clearNotice();
        this.api.verifyAdminRegistration(this.adminRegistration.email.trim().toLowerCase(), this.signupVerificationCode)
            .pipe(finalize(() => this.busyAction = null)).subscribe({
                next: result => { this.adminSignupVerificationPending = false; this.signupVerificationCode = ''; this.message = result; },
                error: error => this.errorMessage = this.describeVerificationError(error)
            });
    }

    loginAdmin(): void {
        this.login(this.adminLogin.email, this.adminLogin.password, 'admin');
    }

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
            error: error => this.errorMessage = this.describeVerificationError(error)
        });
    }

    verifyCustomerSignup(): void {
        if (!/^\d{6}$/.test(this.signupVerificationCode)) { this.errorMessage = 'Enter the six-digit code sent to your email.'; return; }
        this.busyAction = 'customer email verification'; this.clearNotice();
        this.api.verifyCustomerRegistration(this.customerRegistration.customerEmail.trim().toLowerCase(), this.signupVerificationCode)
            .pipe(finalize(() => this.busyAction = null)).subscribe({
                next: result => {
                    this.customerSignupVerificationPending = false; this.signupVerificationCode = '';
                    this.customerRegistration.password = ''; this.accountCreated = true; this.message = result;
                }, error: error => this.errorMessage = this.describeVerificationError(error)
            });
    }

    private describeLoginError(error: unknown, role: 'admin' | 'customer'): string {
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

    loginCustomer(): void {
        this.login(this.customerLogin.email, this.customerLogin.password, 'customer');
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
            next: () => {
                this.profileSetupRequired = false;
                this.loadCustomerSession();
            },
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    logout(): void {
        this.auth.clearToken();
        this.customerProfileReady = false;
        this.profileSetupRequired = false;
        this.accountCreated = false;
        this.profileSetupRequired = false;
        this.cartItems = [];
        this.products = [];
        this.catalogPage = null;
        this.checkoutOpen = false;
        this.checkoutStatus = null;
        this.stopPaymentCountdown();
        this.profileOpen = false;
        this.emailVerificationPending = false;
        this.message = 'You have been logged out.';
        this.errorMessage = '';
    }

    requestEmailChange(): void {
        if (!this.profileNewEmail.trim()) { this.errorMessage = 'Enter the new email address first.'; return; }
        this.busyAction = 'email verification'; this.clearNotice();
        this.api.requestEmailChange(this.profileNewEmail).pipe(finalize(() => this.busyAction = null)).subscribe({
            next: result => { this.emailVerificationPending = true; this.currentEmailVerificationCode = ''; this.newEmailVerificationCode = ''; this.message = result; },
            error: error => this.errorMessage = this.describeVerificationError(error)
        });
    }

    confirmEmailChange(): void {
        if (!/^\d{6}$/.test(this.currentEmailVerificationCode) || !/^\d{6}$/.test(this.newEmailVerificationCode)) {
            this.errorMessage = 'Enter both six-digit verification codes to continue.'; return;
        }
        this.busyAction = 'email update'; this.clearNotice();
        this.api.confirmEmailChange(this.currentEmailVerificationCode, this.newEmailVerificationCode).pipe(finalize(() => this.busyAction = null)).subscribe({
            next: result => { this.logout(); this.message = result; },
            error: error => this.errorMessage = this.describeVerificationError(error)
        });
    }

    decideAdminRequest(approved: boolean): void {
        this.busyAction = 'admin request decision'; this.clearNotice();
        this.api.decideAdminRequest(this.adminApprovalToken, approved).pipe(finalize(() => this.busyAction = null)).subscribe({
            next: result => { this.message = result; this.adminApprovalPending = false; window.history.replaceState({}, '', window.location.pathname); },
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    addProductAndInventory(): void {
        const payload = { ...this.product, productName: this.product.productName.trim() };
        this.clearNotice();
        this.busyAction = 'product creation';
        this.api.addProductAndInventory(payload).pipe(finalize(() => this.busyAction = null)).subscribe({
            next: result => {
                const price = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' })
                    .format(result.productPrice);
                this.message = `Product "${result.productName}" created. Product ID: ${result.productId}; inventory ID: ${result.inventoryId}; quantity added: ${result.quantityAdded}; price: ${price}.`;
            },
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    updateProductAndInventory(): void {
        const payload: UpdateProductAndInventory = {};
        if (this.editingProductFields.productName) payload.productName = this.productUpdate.productName.trim();
        if (this.editingProductFields.productDescription) payload.productDescription = this.productUpdate.productDescription.trim();
        if (this.editingProductFields.productPrice && this.productUpdate.productPrice !== null) payload.productPrice = this.productUpdate.productPrice;
        if (this.editingProductFields.quantity && this.productUpdate.quantity !== null) payload.quantity = this.productUpdate.quantity;
        if (!this.selectedAdminProduct || Object.keys(payload).length === 0) {
            this.errorMessage = 'Select a product and edit at least one field before saving.';
            return;
        }
        this.clearNotice();
        this.busyAction = 'product update';
        this.api.updateProductAndInventory(this.selectedAdminProduct.productId, payload)
            .pipe(finalize(() => this.busyAction = null)).subscribe({
                next: result => {
                    this.message = result;
                    this.selectedAdminProduct = {
                        ...this.selectedAdminProduct!,
                        productName: payload.productName ?? this.selectedAdminProduct!.productName,
                        productDescription: payload.productDescription ?? this.selectedAdminProduct!.productDescription,
                        productPrice: payload.productPrice ?? this.selectedAdminProduct!.productPrice,
                        availableQuantity: payload.quantity ?? this.selectedAdminProduct!.availableQuantity
                    };
                    this.adminProductResults = this.adminProductResults.map(product =>
                        product.productId === this.selectedAdminProduct!.productId ? this.selectedAdminProduct! : product);
                    this.productUpdate = {
                        productId: this.selectedAdminProduct.productId,
                        productName: this.selectedAdminProduct.productName,
                        productDescription: this.selectedAdminProduct.productDescription,
                        productPrice: this.selectedAdminProduct.productPrice,
                        quantity: this.selectedAdminProduct.availableQuantity
                    };
                    this.editingProductFields = { productName: false, productDescription: false, productPrice: false, quantity: false };
                },
                error: error => this.errorMessage = this.describeError(error)
            });
    }

    searchAdminProducts(): void {
        this.clearNotice();
        this.selectedAdminProduct = null;
        this.adminProductResults = [];
        this.busyAction = 'product search';
        this.api.getProducts(this.adminProductSearch.trim(), 0, 20).pipe(finalize(() => this.busyAction = null)).subscribe({
            next: page => this.adminProductResults = page.content,
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    selectAdminProduct(product: CatalogProduct): void {
        this.selectedAdminProduct = product;
        this.productUpdate = {
            productId: product.productId,
            productName: product.productName,
            productDescription: product.productDescription,
            productPrice: product.productPrice,
            quantity: product.availableQuantity
        };
        this.editingProductFields = { productName: false, productDescription: false, productPrice: false, quantity: false };
        this.clearNotice();
    }

    get hasProductEdits(): boolean {
        return Object.values(this.editingProductFields).some(Boolean);
    }

    loadProducts(resetPage = false): void {
        if (resetPage) this.pageIndex = 0;
        this.busyAction = 'catalogue';
        this.api.getProducts(this.searchTerm.trim(), this.pageIndex, this.pageSize).pipe(
            finalize(() => this.busyAction = null)
        ).subscribe({
            next: page => {
                this.catalogPage = page;
                this.products = page.content;
            },
            error: error => this.errorMessage = this.describeError(error)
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
            : this.cartItems.map(cartItem => cartItem.productId === item.productId
                ? { ...cartItem, quantity }
                : cartItem);
        this.persistCart(next, 'Cart updated.');
    }

    startCheckout(): void {
        if (this.cartItems.length === 0) return;
        this.checkoutOpen = true;
        this.addingShippingAddress = this.savedShippingAddresses.length === 0;
        if (!this.selectedShippingAddressKey && this.savedShippingAddresses.length) {
            this.selectedShippingAddressKey = this.savedShippingAddresses[0].key;
        }
        this.message = '';
        this.errorMessage = '';
        this.api.getMyCheckoutStatus().subscribe({
            next: status => {
                this.checkoutStatus = status;
                if (status.status === 'PROCESSING') this.waitForCheckoutResult();
            },
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    payForOrder(): void {
        if (this.checkoutStatus?.status === 'PROCESSING') {
            this.errorMessage = 'Your previous order is still processing. Wait for its result before submitting another order.';
            this.waitForCheckoutResult();
            return;
        }
        const selected = this.savedShippingAddresses.find(item => item.key === this.selectedShippingAddressKey);
        if (!selected) {
            this.errorMessage = 'Add and select a shipping address before paying.';
            return;
        }
        this.busyAction = 'payment';
        this.clearNotice();
        this.api.saveMyShippingAddress(selected.address).pipe(
            switchMap(() => this.api.placeMyOrder(selected.address)),
            finalize(() => this.busyAction = null)
        ).subscribe({
            next: submission => {
                this.checkoutStatus = {
                    customerId: this.auth.customerId ?? 0,
                    orderId: 0,
                    status: 'PROCESSING',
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
                        error: statusError => this.errorMessage = this.describeError(statusError)
                    });
                } else {
                    this.errorMessage = this.describeError(error);
                }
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
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    saveNewShippingAddress(): void {
        const address = { ...this.newShippingAddress, addressId: 0 };
        this.busyAction = 'saving shipping address'; this.clearNotice();
        this.api.saveMyShippingAddress(address).pipe(finalize(() => this.busyAction = null)).subscribe({
            next: () => {
                if (this.profileCustomer) this.profileCustomer.customerShippingAddress = address;
                const history = this.profileAddressHistory;
                this.refreshShippingAddresses(this.profileCustomer ?? {
                    customerId: this.auth.customerId ?? 0, customerName: '', customerEmail: this.auth.email ?? '',
                    customerShippingAddress: address
                }, history);
                this.selectedShippingAddressKey = this.addressKey(address);
                this.addingShippingAddress = false;
                this.newShippingAddress = this.emptyAddress();
                this.message = 'Shipping address saved and selected.';
            },
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    private refreshShippingAddresses(customer: import('./models/api.models').CustomerProfile,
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

    private addressKey(address: CustomerAddress): string {
        return [address.doorNo, address.streetName, address.layout, address.city, address.pincode]
            .join('|').trim().toLowerCase();
    }

    private isCompleteAddress(address: CustomerAddress | null | undefined): address is CustomerAddress {
        return !!address && !!address.streetName?.trim() && !!address.city?.trim() && address.pincode > 0;
    }

    private login(email: string, password: string, role: 'admin' | 'customer'): void {
        this.clearNotice();
        this.busyAction = `${role} login`;
        this.api.login(email.trim().toLowerCase(), password, role).pipe(
            finalize(() => this.busyAction = null)
        ).subscribe({
            next: result => {
                this.auth.setSession(result.token, email.trim().toLowerCase(), role);
                this.message = role === 'admin' ? 'Admin login successful.' : 'Welcome back.';
                if (role === 'customer') this.loadCustomerSession();
            },
            error: error => this.errorMessage = this.describeLoginError(error, role)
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
                        customerName: signupName,
                        customerEmail: this.auth.email ?? '',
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
                this.profileCustomer = profile;
                this.api.getMyAddressHistory().subscribe({ next: history => {
                    const shippingHistory = history.filter(address => address['addressType'] === 'SHIPPING');
                    this.profileAddressHistory = shippingHistory;
                    this.refreshShippingAddresses(profile, shippingHistory);
                } });
                return this.api.getMyCheckoutStatus().pipe(
                    catchError(error => {
                        this.errorMessage = this.describeError(error);
                        return of(null);
                    }),
                    switchMap(status => {
                        if (status) this.checkoutStatus = status;
                        return this.api.getMyCart();
                    })
                );
            })
        ).subscribe({
            next: cart => {
                this.cartItems = cart.lineItems ?? [];
                this.loadProducts();
            },
            error: error => {
                this.customerProfileReady = false;
                this.profileSetupRequired = error instanceof HttpErrorResponse && error.status === 404;
                if (this.profileSetupRequired) {
                    this.customerRegistration.customerEmail = this.auth.email ?? '';
                } else {
                    this.errorMessage = this.describeError(error);
                }
            }
        });
    }

    private persistCart(next: CartLineItem[], successMessage: string): void {
        this.busyAction = 'cart';
        this.clearNotice();
        this.api.updateMyCart(next).pipe(finalize(() => this.busyAction = null)).subscribe({
            next: () => {
                this.cartItems = next;
                this.message = successMessage;
            },
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    private waitForCheckoutResult(): void {
        const terminalStatus = (status: CheckoutStatus) => status.status === 'SUCCESS' || status.status === 'FAILED';
        timer(0, 1000).pipe(
            switchMap(() => this.api.getMyCheckoutStatus()),
            filter(terminalStatus),
            take(1),
            timeout({ first: 45000 })
        ).subscribe({
            next: status => {
                this.stopPaymentCountdown();
                this.checkoutStatus = status;
                this.message = status.message;
                if (status.status === 'SUCCESS') {
                    this.cartItems = [];
                    this.loadProducts();
                }
            },
            error: () => {
                this.api.getMyCheckoutStatus().subscribe({
                    next: status => {
                        this.checkoutStatus = status;
                        this.errorMessage = status.status === 'PROCESSING'
                            ? 'The order is still processing. Do not submit it again; check back shortly.'
                            : status.message;
                    },
                    error: () => this.errorMessage = 'Could not refresh the order status. Check again before retrying.'
                });
            }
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

    private run<T>(action: string, request: Observable<T>, successMessage: string): void {
        this.clearNotice();
        this.busyAction = action;
        request.pipe(finalize(() => this.busyAction = null)).subscribe({
            next: () => this.message = successMessage,
            error: error => this.errorMessage = this.describeError(error)
        });
    }

    private clearNotice(): void {
        this.message = '';
        this.errorMessage = '';
    }

    private emptyAddress() {
        return { addressId: 0, doorNo: 0, streetName: '', layout: '', city: '', pincode: 0 };
    }

    private describeError(error: unknown): string {
        if (error instanceof HttpErrorResponse) {
            const body = error.error as unknown;
            if (typeof body === 'string' && body.trim()) return `Request failed (${error.status}): ${body}`;
            if (body && typeof body === 'object' && 'message' in body) {
                const detail = (body as { message: unknown }).message;
                if (typeof detail === 'string') return `Request failed (${error.status}): ${detail}`;
            }
            if (error.status === 0) return 'The API Gateway could not be reached. Check that it is running.';
            return `Request failed with HTTP ${error.status} ${error.statusText}.`;
        }
        return error instanceof Error ? error.message : 'An unexpected error occurred.';
    }

    private describeVerificationError(error: unknown): string {
        if (!(error instanceof HttpErrorResponse)) return 'Verification could not be completed. Check the details and try again.';
        if (error.status === 0) return 'The API Gateway could not be reached. Check that it is running.';
        if (error.status === 400) return 'The verification code or submitted details are invalid. Check them and try again.';
        if (error.status === 404) return 'No active verification request was found. Request new verification codes and try again.';
        if (error.status === 409) return 'That email address is already in use or a request is already pending.';
        if (error.status === 410) return 'The verification code expired. Request new verification codes and try again.';
        if (error.status === 423) return 'Too many incorrect attempts. Request new verification codes and try again.';
        if (error.status >= 500) return 'The email verification service is temporarily unavailable. Please try again shortly.';
        return 'Email verification could not be completed. Review the details and try again.';
    }
}
