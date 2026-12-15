## Start the Angular client

From this directory, run:

```powershell
npm install
npm start
```

The UI runs at `http://localhost:4200` and calls the API Gateway at `http://localhost:9000`.

### Admin workflow

Open **Admin Access**, enter an email, password, and reason for access, then submit the request. The configured approver receives a one-time review link. Once approved, the new admin receives an email and can log in; the product and inventory form appears below the login panel. The request email includes the requestor email address. The show/hide eye control is available next to password fields.

### Customer workflow

Open **Store Operations**, create a customer account with a unique email and a password of at least eight characters, then log in. On first login, finish the customer profile setup; after that, the catalogue and cart are available. Search matches product names and descriptions. The catalogue shows at most 20 products per page, including current inventory. Add products to the side cart, then proceed to checkout. Select a saved shipping address or add and save one before paying. The last used address is selected by default. The selected delivery address is stored with the Kafka order. The screen polls the Kafka saga status and shows success or failure; a failed payment leaves the cart available for retry.

The profile control in the upper left shows the signed-in email and opens customer addresses/order history and verified email-change controls. Gateway email delivery uses Gmail SMTP. Set `MAIL_PASSWORD` to the sender account's Google App Password; sender and approval-recipient addresses are configured in the API Gateway properties.
