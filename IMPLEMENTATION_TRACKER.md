# Online shop implementation tracker

## Existing storefront and service work

- [x] Separate admin and customer registration/login and role-specific permissions.
- [x] Admin product and inventory creation, with product/inventory IDs, quantity and price in the success result.
- [x] Product catalogue search by name/description and pagination capped at 20 products.
- [x] Authenticated customer cart, stock validation, checkout and Kafka-backed success/failure status/compensation paths.
- [x] Gateway request access logging with method, path, status, duration and authenticated email; service logs for account/order/inventory/payment flows.
- [x] Angular and affected Spring service compilation completed in the prior work. Tests and live integration flows have not been run.

## This extension

- [x] Add the admin-access reason field and persist admin requests pending review.
- [x] Send a single-use approval link to `m98.atanu@gmail.com` from `atanumaitymsd1998@gmail.com`; include the requestor email/reason and notify the requester after decision.
- [x] Keep approver address and review URL in `api-gateway/src/main/resources/application.properties`, with environment variable overrides.
- [x] Add email-change code persistence, six-digit code delivery, expiry and failed-attempt limit; update gateway credentials and customer profile while retaining the stable customer ID used by cart/orders.
- [x] Add a left-side account panel showing signed-in email, customer current addresses and past order history, and the email change flow.
- [x] Record customer address snapshots when the existing customer address update endpoint replaces an address and expose history to the profile panel.
- [x] Require a selected shipping address before checkout payment; default to current/last-used address, allow adding one when none are saved, and include the address snapshot in Kafka order data and persisted orders.
- [x] Add show/hide eye controls to admin and customer registration/login password inputs.
- [x] Compile the updated Angular app and affected API Gateway, customer, shopping, order, inventory, and payment services.
- [x] Use transactional row locks for inventory reservations and stock adjustments; lock inventory rows in stable product-ID order to reduce deadlocks.
- [x] Reject non-positive order quantities and negative inventory values; enforce one inventory row per product.
- [x] Add durable per-order reservation states and persisted reservation lines so duplicate Kafka delivery cannot reserve or restore the same stock twice.
- [x] Route payment approval through inventory commit and payment failure through inventory release; make downstream order compensation and successful order mapping idempotent.
- [x] Lock per-customer checkout status so concurrent checkout submissions from one customer cannot create multiple in-flight checkouts.
- [x] Stamp checkout status transitions; expire abandoned `PROCESSING` checkouts after a configurable five-minute timeout and let the client refresh/poll instead of resubmitting an in-flight order.
- [x] Show the current checkout status on session load and handle HTTP 409 by refreshing the existing status, preserving the duplicate-order guard.
- [x] Add admin-only product updates for optional name, description, price and inventory quantity changes, with server-side validation.
- [x] Add a three-second payment confirmation window with checkout-scoped cancellation; cancellation is sent through Kafka and follows the existing inventory/order compensation saga.
- [x] Compile shopping-service, order-service, inventory-service and payment-service; build the Angular client after adding payment cancellation.
- [x] Fix the checkout-status pessimistic-lock query by placing the current-customer status lookup inside a transaction; report a missing first-login shopping profile as HTTP 404 so the profile setup flow can handle it.
- [x] Hide the customer-profile loading indicator while setup is required and replace all mojibake strings found in project source/UI files with readable ASCII copy.
- [x] Replace the admin manual product-ID update inputs with product search by name/ID, visible product/stock details, per-field edit controls and a save action; keep product ID lookup exact.
- [x] Fix checkout shipping-address updates to mutate the managed address entity instead of attaching a detached request object; archive the previous address snapshot before changing it.
- [x] Reset terminal checkout state to `IDLE` when a non-empty cart is changed so later orders can be submitted; confirmed the earlier order's inventory commit in service logs.
- [x] Auto-create the shopping profile/cart on first login when the matching signup name is available; retain an explicit one-time setup form for accounts without signup details and avoid showing the expected profile-missing 404 as a user-facing error.
- [x] Make each past order expandable in the profile to show customer/order IDs, shipping address, line item identifiers, quantities, prices and total.
- [x] Fix cancellation saga message-type mismatch (`OrderEntity` vs `OrderEvent`) that prevented Order Service from consuming `reverse-order`; report cancellation as failed after inventory release and recover a stuck cancellation status after 30 seconds.
- [x] Include customer and persisted shipping-address snapshots in Shopping Service's Order Service response DTO so past order details display delivery addresses.
- [x] Remove unused billing-address data from the app's customer/profile contract and UI; retain shipping address as the required delivery address and show only shipping history.
- [x] Compile shopping-service, product-service and API Gateway; build the Angular client. No new tests were run for this extension.
- [x] Add and run H2 concurrency/payment-transition tests: simultaneous 7-unit orders against 10 units yield one reservation, one rejection, and 3 remaining; payment failure restores once; approval keeps stock deducted; invalid zero quantity is rejected.
- [ ] Verify the full service-to-service saga using the actual MySQL database and running Kafka broker. The automated concurrency check uses H2 and payment-routing tests use mocks.

## Configuration and operational notes

- API Gateway SMTP defaults to Gmail at `smtp.gmail.com:587`, with sender `atanumaitymsd1998@gmail.com` and approval recipient `m98.atanu@gmail.com`. Set `MAIL_PASSWORD` to the sender account's Google App Password; secrets must be supplied through environment variables.
- Admin approval defaults are `ADMIN_APPROVAL_EMAIL=m98.atanu@gmail.com` and `ADMIN_APPROVAL_BASE_URL=http://localhost:4200/`.
- Verification codes expire after 10 minutes; admin review links expire after 48 hours. These values can be tuned with `app.email-verification.valid-minutes` and `app.admin-approval.token-valid-hours`.
- The email change preserves existing customer data by changing the email on the existing customer row, whose ID remains the key for carts and orders. Admin approval/email and email-change flows need running SMTP and service integration to verify end to end.
- The inventory concurrency test verifies database pessimistic-lock behavior with H2; production MySQL/Kafka integration still needs a live run. Available stock is decremented when a reservation is committed, before payment, and restored exactly once on a failed payment.
