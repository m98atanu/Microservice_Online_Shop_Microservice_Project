import { CommonModule } from '@angular/common';
import { Component, EventEmitter, inject, OnInit, Output } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { finalize } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { FeedbackAware } from '../../core/feedback-aware';
import { describeLoginError, describeRequestError, describeVerificationError } from '../../core/error-message';
import {
  AdminRegistration,
  CatalogProduct,
  ProductAndInventory,
  UpdateProductAndInventory
} from '../../models/api.models';

type EditableProductField = 'productName' | 'productDescription' | 'productPrice' | 'quantity';

/** Admin sign-up, sign-in, access approval, and product/inventory tools. */
@Component({
  selector: 'retail-admin-access',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './admin-access.component.html'
})
export class AdminAccessComponent extends FeedbackAware implements OnInit {
  private readonly api = inject(ApiService);
  readonly auth = inject(AuthService);

  @Output() loggedOut = new EventEmitter<void>();

  adminRegistration: AdminRegistration = { email: '', pwd: '', role: 'admin', reason: '' };
  adminLogin = { email: '', password: '' };
  product: ProductAndInventory = { productName: '', productDescription: '', productPrice: 0, quantity: 0 };
  productUpdate = { productId: 0, productName: '', productDescription: '', productPrice: null as number | null, quantity: null as number | null };
  adminProductSearch = '';
  adminProductResults: CatalogProduct[] = [];
  selectedAdminProduct: CatalogProduct | null = null;
  editingProductFields: Record<EditableProductField, boolean> = {
    productName: false, productDescription: false, productPrice: false, quantity: false
  };
  adminSignupVerificationPending = false;
  signupVerificationCode = '';
  adminApprovalToken = '';
  adminApprovalPending = false;
  showRegistrationPassword = false;
  showLoginPassword = false;

  ngOnInit(): void {
    const query = new URLSearchParams(window.location.search);
    const token = query.get('token');
    if (query.get('adminApproval') === 'true' && token) {
      this.adminApprovalToken = token;
      this.adminApprovalPending = true;
    }
  }

  get isAuthenticated(): boolean { return this.auth.isAuthenticated; }
  get isAdmin(): boolean { return this.auth.role === 'admin'; }
  get isSignupCodeValid(): boolean { return /^\d{6}$/.test(this.signupVerificationCode); }
  get hasProductEdits(): boolean { return Object.values(this.editingProductFields).some(Boolean); }

  registerAdmin(): void {
    this.clearNotice();
    this.busyAction = 'admin email verification';
    this.api.registerAdmin(this.adminRegistration).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: result => { this.adminSignupVerificationPending = true; this.signupVerificationCode = ''; this.message = result; },
      error: error => this.errorMessage = describeVerificationError(error)
    });
  }

  verifyAdminSignup(): void {
    if (!this.isSignupCodeValid) { this.errorMessage = 'Enter the six-digit code sent to your email.'; return; }
    this.busyAction = 'admin email verification';
    this.clearNotice();
    this.api.verifyAdminRegistration(this.adminRegistration.email.trim().toLowerCase(), this.signupVerificationCode)
      .pipe(finalize(() => this.busyAction = null)).subscribe({
        next: result => { this.adminSignupVerificationPending = false; this.signupVerificationCode = ''; this.message = result; },
        error: error => this.errorMessage = describeVerificationError(error)
      });
  }

  loginAdmin(): void { this.login(this.adminLogin.email, this.adminLogin.password); }

  logout(): void {
    this.auth.clearToken();
    this.loggedOut.emit();
    this.message = 'You have been logged out.';
    this.errorMessage = '';
  }

  decideAdminRequest(approved: boolean): void {
    this.busyAction = 'admin request decision';
    this.clearNotice();
    this.api.decideAdminRequest(this.adminApprovalToken, approved).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: result => {
        this.message = result;
        this.adminApprovalPending = false;
        window.history.replaceState({}, '', window.location.pathname);
      },
      error: error => this.errorMessage = describeRequestError(error)
    });
  }

  addProductAndInventory(): void {
    const payload = { ...this.product, productName: this.product.productName.trim() };
    this.clearNotice();
    this.busyAction = 'product creation';
    this.api.addProductAndInventory(payload).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: result => {
        const price = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR' }).format(result.productPrice);
        this.message = `Product "${result.productName}" created. Product ID: ${result.productId}; inventory ID: ${result.inventoryId}; quantity added: ${result.quantityAdded}; price: ${price}.`;
      },
      error: error => this.errorMessage = describeRequestError(error)
    });
  }

  searchAdminProducts(): void {
    this.clearNotice();
    this.selectedAdminProduct = null;
    this.adminProductResults = [];
    this.busyAction = 'product search';
    this.api.getProducts(this.adminProductSearch.trim(), 0, 20).pipe(finalize(() => this.busyAction = null)).subscribe({
      next: page => this.adminProductResults = page.content,
      error: error => this.errorMessage = describeRequestError(error)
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
    this.resetEditingFields();
    this.clearNotice();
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
          this.resetEditingFields();
        },
        error: error => this.errorMessage = describeRequestError(error)
      });
  }

  private login(email: string, password: string): void {
    this.clearNotice();
    this.busyAction = 'admin login';
    this.api.login(email.trim().toLowerCase(), password, 'admin').pipe(finalize(() => this.busyAction = null)).subscribe({
      next: result => {
        this.auth.setSession(result.token, email.trim().toLowerCase(), 'admin');
        this.message = 'Admin login successful.';
      },
      error: error => this.errorMessage = describeLoginError(error, 'admin')
    });
  }

  private resetEditingFields(): void {
    this.editingProductFields = { productName: false, productDescription: false, productPrice: false, quantity: false };
  }

}
