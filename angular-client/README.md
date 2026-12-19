# Angular client

This is a standalone Angular client for the online retail application. It uses one local configuration and calls the API Gateway at `http://localhost:9000`.

## Run it

Start MySQL, Kafka, Eureka, and all backend services first. The repository root [README](../README.md) lists the required settings and startup order.

From this folder, run:

```powershell
npm install
npm start
```

Open `http://localhost:4200`. To compile the client, run `npm run build`.

The API Gateway URL is set in `src/environments/environment.ts`. Update that one value if the gateway runs at a different address. There are no separate production or development environment files or Angular CLI configurations.

## Where to find code

- `src/main.ts` starts the Angular application.
- `src/app/app.component.*` contains the page shell, shared banners, and section navigation.
- `src/app/features/admin/` contains admin registration, approval, product, and inventory screens.
- `src/app/features/store/` contains customer registration, catalogue, cart, address selection, and checkout.
- `src/app/features/profile/` contains order/address history and email updates.
- `src/app/core/` contains the API client, authentication/session, HTTP interceptor, feedback, and error messages shared by screens.
- `src/app/models/` contains request and response types used by the UI and API client.
- `src/styles.css` contains shared styles.

The app uses standalone Angular components; the root component keeps the section screens mounted and hides the inactive section so its form state is retained while switching tabs.
