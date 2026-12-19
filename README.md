How to run this application?
1. Run local mysql db 
2. Run kafka:
  a. C:\kafka_2.13-3.8.0 goto this directory and open terminal
  b. start zookeeper: .\bin\windows\zookeeper-server-start.bat .\config\zookeeper.properties
  c. In a PowerShell window, set the Kafka heap options and then start Kafka:
     $env:KAFKA_HEAP_OPTS = "-Xms1G -Xmx1G"
     .\bin\windows\kafka-server-start.bat .\config\server.properties
     Setting KAFKA_HEAP_OPTS skips Kafka 3.8.0's wmic-based memory detection, which is unavailable on some Windows versions.
3. Run eureka spring boot app: http://localhost:8761/
4. Run all other spring boot app



This is the api you should use:

To add product one has to register himself as admin. For that use below uri
POST: http://localhost:9000/register/admin
{
    "id":1,
    "email": "atanu1@gmail.com",
    "pwd":"1234",
    "role": "admin" //Only admin is allowed to add product
}

Then admin need to logged in with the credentials

GET: http://localhost:9000/login/admin
select Authorization, then select basic auth
then provide below, you will get Authorization in header response
username: atanu1@gmail.com
password: 1234

Then one JWT will be generated and will be stored in the response's header: "AuthorizationJwt"
Now admin need to access the uri with proper jwt to add the product,
POST: http://localhost:9000/api/shoppingservice/products
{
   "productName": "M2oto g6",
   "prductDescription": "5g mobile",
   "productPrice": 16000.00,
   "quantity": 9
}

POST: http://localhost:9000/api/shoppingservice/products
{
   "productName": "Nokia g62",
   "prductDescription": "Strong mobile",
   "productPrice": 2000.00,
   "quantity": 80
}

POST: http://localhost:9000/api/shoppingservice/customer
{
  "customerName": "Atanu Maity",
  "customerEmail":"atanu.maity@gmail.com",
  "customerShippingAddress": {
    "doorNo": 19,
    "streetName": "palashpai road",
    "layout": "ma kali sound",
    "city":"Midnapore",
    "pincode": 721146
  }
}

PUT: http://localhost:9000/api/shoppingservice/customer/1/cart
[
    {
        "itemId": 1,
        "productId":1,
        "productName": "Moto g62",
        "quantity": 3,
        "price": null
    },
     {
        "itemId": 2,
        "productId":2,
        "productName": "Strong mobile",
        "quantity": 3,
        "price": null
    }
]

POST: http://localhost:9000/api/shoppingservice/customer/1/order

GET: http://localhost:9000/api/shoppingservice/customer/1/orders

## Angular storefront

Start the client with `cd angular-client`, `npm install`, then `npm start`. The Angular app uses the API Gateway at `http://localhost:9000`.

Admin users register and log in under **Admin Access**. Product and stock creation is shown there after an admin login. Customers use **Store Operations** to register with a unique email address, then log in; their catalogue, cart, and checkout are tied to the authenticated customer profile. Catalogue requests support name/description search and are capped at 20 products per page.

Checkout uses the Kafka order, inventory, and payment workflow. Payment succeeds by default. To exercise the compensation path, set `payment.simulate-failure=true` in `payment-service/src/main/resources/application.properties` and restart the payment service. The shopping cart is cleared only after a successful payment event. Inventory is reserved under a database lock and restored when payment is declined.

Inventory reservations run transactionally with pessimistic row locks acquired in product-ID order. Invalid/zero order quantities and negative stock changes are rejected. A persisted reservation ledger makes reservation, payment commit, and payment-failure release idempotent under Kafka redelivery. A focused H2 test starts two concurrent 7-unit orders against 10 units of stock and verifies that one is accepted, one is rejected, and 3 remain. Run it from `inventory-service` with `mvnw.cmd -Dtest=InventoryReservationConcurrencyTest test`; the payment-routing unit checks are in `payment-service` as `PaymentControllerTest`. These tests do not replace a live MySQL/Kafka integration run.

Spring services write application logs under their local `logs/` directory. The API Gateway also writes one access entry per request to `api-gateway/logs/access.log`; entries include the authenticated email when available, method, path, HTTP status, and duration. Passwords and bearer tokens are not logged.

Admin registration creates a pending access request. The requester must provide a reason; the configured approver receives a one-time review link and the requester receives a decision email. The approver address and localhost review URL are configured in `api-gateway/src/main/resources/application.properties` (`app.admin-approval.recipient` and `app.admin-approval.base-url`), with `ADMIN_APPROVAL_EMAIL` and `ADMIN_APPROVAL_BASE_URL` environment overrides.

Admin approval email is sent from `atanumaitymsd1998@gmail.com` to `m98.atanu@gmail.com`; the sender and recipient are recorded in `api-gateway/src/main/resources/application.properties`. Gmail SMTP uses `smtp.gmail.com:587`. Set `MAIL_PASSWORD` to the sender account's Google App Password before starting the gateway; SMTP credentials are not stored in the repository. Each request email includes the requestor's email address and reason.

Signed-in users can open the left-side profile panel to view customer addresses and past orders or request an email change. A six-digit code is sent to the new address; after confirmation, the user signs in again with that email. Customer IDs and their order/cart references remain unchanged. Previous addresses are captured when the customer address update endpoint replaces them. Checkout requires selecting a saved shipping address; the current address (last used) is selected by default. Users with no saved address must add and select one before paying. The selected address is attached to the Kafka order event and saved with the order for delivery history.
