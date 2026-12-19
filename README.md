# Online retail microservices

This repository contains the Java microservices, Kafka order workflow, and Angular client for a local online shop. It currently has **one local environment**; there are no separate production or development environment configurations.

## Requirements

- Java 17
- MySQL running locally, with an `online_retail_store` database
- Apache Kafka 3.8.x for Windows, including its ZooKeeper configuration
- Node.js 20.19 or newer and npm 10.8.2 or newer
- PowerShell on Windows

The services use Spring Boot's `update` schema mode so restarting them does not drop their database tables.

## Configure local settings

The backend reads these environment variables. The defaults shown are for local addresses; provide the database password and Gmail app password yourself.

| Variable | Default | Purpose |
| --- | --- | --- |
| `DB_URL` | `jdbc:mysql://localhost:3306/online_retail_store` | Shared MySQL database URL |
| `DB_USERNAME` | `atanu` | MySQL user |
| `DB_PASSWORD` | empty | MySQL password |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:9092` | Kafka broker address |
| `EUREKA_URL` | `http://localhost:8761/eureka/` | Eureka registry address |
| `MAIL_PASSWORD` | empty | Gmail App Password for `atanumaitymsd1998@gmail.com` |
| `MAIL_USERNAME` | `atanumaitymsd1998@gmail.com` | SMTP sender account |
| `MAIL_HOST` | `smtp.gmail.com` | SMTP server |
| `MAIL_PORT` | `587` | SMTP port |
| `ADMIN_APPROVAL_EMAIL` | `m98.atanu@gmail.com` | Admin request reviewer |
| `ADMIN_APPROVAL_BASE_URL` | `http://localhost:4200/` | Link used in admin approval email |
| `PAYMENT_CONFIRMATION_WINDOW_MS` | `3000` | Time allowed to cancel a simulated payment |
| `SHOPPING_CHECKOUT_TIMEOUT_SECONDS` | `300` | Checkout processing timeout |

The administrator approval address and URL can also be changed in `api-gateway/src/main/resources/application.properties`. Email verification and admin approval require a valid `MAIL_PASSWORD`; the application properties do not contain an SMTP password.

## Start the application

### 1. Start MySQL

Start MySQL and make sure the `online_retail_store` schema exists and the configured MySQL user can access it.

### 2. Start Kafka first

In a terminal opened in `C:\kafka_2.13-3.8.0`, start ZooKeeper:

```powershell
.\bin\windows\zookeeper-server-start.bat .\config\zookeeper.properties
```

Open a **second** PowerShell window in the same Kafka directory, then start the broker:

```powershell
$env:KAFKA_HEAP_OPTS = "-Xms1G -Xmx1G"
.\bin\windows\kafka-server-start.bat .\config\server.properties
```

Setting `KAFKA_HEAP_OPTS` avoids Kafka 3.8's `wmic` memory check on Windows installations where `wmic` is unavailable. Leave both Kafka windows running.

### 3. Start the backend services

From the repository root, run:

```powershell
.\scripts\run-backend.ps1
```

The script sets the local MySQL credentials and Gmail App Password near the top of `scripts/run-backend.ps1`, then starts Eureka before the other services. It waits for each service to open its port and writes console output to that service's `logs/launcher-console.log` file. When all backend services are listening, continue to Angular.

The backend ports are:

| Service | Port |
| --- | ---: |
| Eureka | 8761 |
| Product | 3000 |
| Inventory | 4000 |
| Customer | 1000 |
| Cart | 2000 |
| Order | 5000 |
| Payment | 8080 |
| Shopping | 8000 |
| API Gateway | 9000 |

### 4. Start Angular

Open another PowerShell terminal at the repository root:

```powershell
cd angular-client
npm install
npm start
```

Open `http://localhost:4200`. The API Gateway URL is configured in `angular-client/src/environments/environment.ts`.

To compile the Angular app, run `npm run build` from `angular-client`.

## Angular source layout

```text
angular-client/src/
├── app/
│   ├── core/                 # API calls, login/session, HTTP interceptor, shared errors/notices
│   ├── features/
│   │   ├── admin/            # Admin registration, approval, product and inventory screens
│   │   ├── profile/          # Addresses, order history, email changes
│   │   └── store/            # Customer registration, catalogue, cart, and checkout
│   ├── models/               # Types shared with the API
│   ├── app.component.*       # Top-level page shell and section navigation
│   └── app.config.ts         # Angular providers
├── environments/             # The single local API URL
├── main.ts                   # Angular bootstrap
└── styles.css                # Shared application styling
```

There is no router because the app has two main sections rendered by the top-level shell. Each section is a standalone Angular component. Shared HTTP and authentication behavior lives in `core`, and API data shapes live in `models`.

## Main user flows

- **Admin Access:** enter an email, password, and reason; verify the email code; wait for the reviewer to approve the request; then log in to create or update products and inventory.
- **Store Operations:** register and verify the email, then log in. The customer catalogue supports name/description search and shows up to 20 products per page. Add available quantities to the cart, choose or save a shipping address, then pay.
- **Payment:** payment is simulated. The customer can cancel within the configured three-second window. Kafka carries the order through inventory reservation, payment, and either inventory commit or compensation.
- **Profile:** the signed-in email is shown in the header. The profile panel shows customer address and order history. Changing an email requires one code sent to the current address and another sent to the new address.

## Kafka order flow

Shopping publishes an order, Order persists it and asks Inventory to reserve stock, then Payment waits for the cancellation window. Successful payment commits the reservation and confirms the order. Cancellation or payment failure releases reserved stock and removes the order. Reservations are deduplicated by payment attempt ID.

## Logs and checks

Each Spring service writes logs to its `logs/` folder. The API Gateway also records request access lines in `api-gateway/logs/access.log`.

The inventory concurrency test is in `inventory-service`. Run it from that folder with:

```powershell
.\mvnw.cmd -Dtest=InventoryReservationConcurrencyTest test
```

This test checks concurrent reservations against limited stock; a live MySQL and Kafka run is still needed to validate the full workflow.
