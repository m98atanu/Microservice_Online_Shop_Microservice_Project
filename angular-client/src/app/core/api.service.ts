import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import {map, Observable} from 'rxjs';
import { environment } from '../../environments/environment';
import {
    AdminRegistration,
    CartLineItem,
    CustomerAndAllOrderDetails,
    CustomerCreateRequest,
    CustomerRegistration,
    CustomerProfile,
    CustomerCart,
    LoginResult,
    ProductAndInventory,
    ProductCreationResult,
    ProductCatalogPage,
    UpdateProductAndInventory,
    CheckoutStatus,
    CheckoutSubmission
} from '../models/api.models';

@Injectable({
  providedIn: 'root'
})

export class ApiService {
  private readonly http = inject(HttpClient);
  private readonly gatewayBaseUrl = environment.gatewayBaseUrl;

  registerAdmin(payload: AdminRegistration): Observable<string> {
    return this.http.post(`${this.gatewayBaseUrl}/register/admin`, {
        email: payload.email, password: payload.pwd, reason: payload.reason
    }, {
        responseType: 'text' 
    });
  }

  requestEmailChange(newEmail: string): Observable<string> {
    return this.http.post(`${this.gatewayBaseUrl}/profile/email-change/request`, { newEmail }, { responseType: 'text' });
  }
  confirmEmailChange(currentEmailCode: string, newEmailCode: string): Observable<string> {
    return this.http.post(`${this.gatewayBaseUrl}/profile/email-change/confirm`, { currentEmailCode, newEmailCode }, { responseType: 'text' });
  }
  verifyAdminRegistration(email: string, code: string): Observable<string> {
    return this.http.post(`${this.gatewayBaseUrl}/register/admin/verify`, { email, code }, { responseType: 'text' });
  }
  verifyCustomerRegistration(email: string, code: string): Observable<string> {
    return this.http.post(`${this.gatewayBaseUrl}/register/customer/verify`, { email, code }, { responseType: 'text' });
  }
  decideAdminRequest(token: string, approved: boolean): Observable<string> {
    return this.http.post(`${this.gatewayBaseUrl}/admin/approval/decision`, { token, approved }, { responseType: 'text' });
  }

  registerCustomer(payload: CustomerRegistration): Observable<string> {
    return this.http.post(`${this.gatewayBaseUrl}/register/customer`, {
      email: payload.customerEmail,
      password: payload.password,
      customerName: payload.customerName
    }, { responseType: 'text' });
  }

  login(email: string, password: string, role: 'admin' | 'customer'): Observable<LoginResult> {
    const headers = new HttpHeaders({
        Authorization: this.createBasicAuthorization(email, password)
    });

    return this.http.get(`${this.gatewayBaseUrl}/login/${role}`, {
        headers,
        observe: 'response',
        responseType: 'text' as const
    }).pipe(
        map((response) => {
            const token = response.headers.get('AuthorizationJwt');

            if (!token) {
                throw new Error(
                    'The gateway did not expose its AuthorizationJwt response header. Restart the updated API Gateway adn check its CORS configuration.'
                );
            }

            return {
                message: response.body ?? 'Login succeeded.',
                token,
                role
            };
        })
    );
}

    getSecuredDemo(): Observable<string> {
        return this.http.get(`${this.gatewayBaseUrl}/demo/secured`, {
        responseType: 'text' as const
        });
    }
    
    addProductAndInventory(payload: ProductAndInventory): Observable<ProductCreationResult> {
        return this.http.post<ProductCreationResult>(`${this.gatewayBaseUrl}/api/shoppingservice/products`, payload);
    }

    updateProductAndInventory(productId: number, payload: UpdateProductAndInventory): Observable<string> {
        return this.http.put(`${this.gatewayBaseUrl}/api/shoppingservice/products/${productId}`, payload, { responseType: 'text' });
    }

    createCustomer(payload: CustomerCreateRequest): Observable<number> {
        return this.http.post<number>(`${this.gatewayBaseUrl}/api/shoppingservice/customer`,
            payload);
    }

    getCurrentCustomer(): Observable<CustomerProfile> {
        return this.http.get<CustomerProfile>(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me`);
    }

    getMyOrders(): Observable<CustomerAndAllOrderDetails> {
        return this.http.get<CustomerAndAllOrderDetails>(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me/orders`);
    }
    getMyAddressHistory(): Observable<Array<Record<string, unknown>>> {
        return this.http.get<Array<Record<string, unknown>>>(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me/addresses/history`);
    }

    saveMyShippingAddress(address: import('../models/api.models').CustomerAddress): Observable<void> {
        return this.http.put<void>(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me/shipping-address`, address);
    }

    getProducts(query: string, page: number, size = 20): Observable<ProductCatalogPage> {
        const params = new URLSearchParams({ q: query, page: String(page), size: String(size) });
        return this.http.get<ProductCatalogPage>(`${this.gatewayBaseUrl}/api/shoppingservice/products?${params}`);
    }

    getMyCart(): Observable<CustomerCart> {
        return this.http.get<CustomerCart>(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me/cart`);
    }

    updateMyCart(items: CartLineItem[]): Observable<string> {
        const payload = items.map(({ availableQuantity: _availableQuantity, ...item }) => item);
        return this.http.put(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me/cart`, payload, { responseType: 'text' });
    }

    placeMyOrder(address: import('../models/api.models').CustomerAddress): Observable<CheckoutSubmission> {
        return this.http.post<CheckoutSubmission>(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me/order`, address);
    }

    cancelMyPayment(): Observable<string> {
        return this.http.post(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me/order/cancel`, null, { responseType: 'text' });
    }

    getMyCheckoutStatus(): Observable<CheckoutStatus> {
        return this.http.get<CheckoutStatus>(`${this.gatewayBaseUrl}/api/shoppingservice/customer/me/checkout-status`);
    }

    updateCart(customerId: number, items: CartLineItem[]): Observable<string> {
        return this.http.put(`${this.gatewayBaseUrl}/api/shoppingservice/customer/${customerId}/cart`,
            items, {
                responseType: 'text'
            });
    }

    placeOrder(customerId: number): Observable<string> {
        return this.http.post(`${this.gatewayBaseUrl}/api/shoppingservice/customer/${customerId}/order`,
            null, {
                responseType: 'text'
            });
    }

    getCustomerOrders(customerId: number): Observable<CustomerAndAllOrderDetails> {
        return this.getMyOrders();
    }

    private createBasicAuthorization(email: string, password: string): string {
        const bytes = new TextEncoder().encode(`${email}:${password}`);
        let binary = '';

        for (const byte of bytes) {
            binary += String.fromCharCode(byte);
        }

        return `Basic ${btoa(binary)}`;
    }
}
