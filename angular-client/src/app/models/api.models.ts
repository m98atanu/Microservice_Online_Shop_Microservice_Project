export interface AdminRegistration {
    email: string;
    pwd: string;
    role: string;
    reason: string;
}

export interface EmailChangeRequest { newEmail: string; }
export interface EmailChangeConfirmation { code: string; }
export interface AdminDecision { token: string; approved: boolean; }

export interface CustomerAddress {
    addressId: number;
    doorNo: number;
    streetName: string;
    layout: string;
    city: string;
    pincode: number;
}

export interface CustomerCreateRequest {
    customerName: string;
    customerEmail: string;
    customerShippingAddress: CustomerAddress;
}

export interface ProductAndInventory {
    productName: string;
    productDescription: string;
    productPrice: number;
    quantity: number;
}

export interface ProductCreationResult {
    productId: number;
    inventoryId: number;
    quantityAdded: number;
    productName: string;
    productPrice: number;
}

export interface UpdateProductAndInventory {
    productName?: string;
    productDescription?: string;
    productPrice?: number;
    quantity?: number;
}

export interface CartLineItem {
    itemId: number;
    productId: number;
    productName: string;
    quantity: number;
    price: number;
    availableQuantity: number;
}

export interface OrderLineItem {
    itemId: number;
    productId: number;
    productName: string;
    quantity: number;
    price: number;
}

export interface OrderDetails {
    orderId: number;
    customerId: number;
    lineItems: OrderLineItem[];
    shippingAddress?: {
        shippingDoorNo: number;
        shippingStreetName: string;
        shippingLayout: string;
        shippingCity: string;
        shippingPincode: number;
    };
}

export interface CustomerAndAllOrderDetails {
    customerId: number;
    customerName: string;
    customerEmail: string;
    orders: OrderDetails[];
}

export interface LoginResult {
    message: string;
    token: string;
    role: 'admin' | 'customer';
}

export interface CustomerRegistration {
    customerName: string;
    customerEmail: string;
    password: string;
}

export interface CustomerProfile extends CustomerCreateRequest {
    customerId: number;
}

export interface CustomerCart {
    cartId: number;
    lineItems: CartLineItem[];
}

export interface CatalogProduct {
    productId: number;
    productName: string;
    productDescription: string;
    productPrice: number;
    availableQuantity: number;
}

export interface ProductCatalogPage {
    content: CatalogProduct[];
    page: number;
    size: number;
    totalElements: number;
    totalPages: number;
}

export interface CheckoutStatus {
    customerId: number;
    orderId: number;
    status: 'IDLE' | 'PROCESSING' | 'SUCCESS' | 'FAILED' | string;
    message: string;
}

export interface CheckoutSubmission {
    message: string;
    cancellationExpiresAtEpochMillis: number;
}
