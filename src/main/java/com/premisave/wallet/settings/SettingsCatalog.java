package com.premisave.wallet.settings;

import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Optional;

/** Everything this service lets an administrator change, and which requests each feature switch stops. */
@Component
public class SettingsCatalog {

    /** A request the feature switch stops while it is off. [method] is * for any method. A path that starts with = must match exactly. */
    public record FeatureRoute(String method, String pathPrefix, String feature, String message) {
        boolean matches(String requestMethod, String path) {
            if (!"*".equals(method) && !method.equalsIgnoreCase(requestMethod)) {
                return false;
            }
            if (pathPrefix.startsWith("=")) {
                return path.equals(pathPrefix.substring(1));
            }
            return path.equals(pathPrefix) || path.startsWith(pathPrefix + "/");
        }
    }

    private final List<SettingDef> settings = List.of(
            SettingDef.choice("premisave.environment", "Platform environment", "Environment", "Where this deployment runs. The C2B payment simulator works in development, sandbox and staging, never in production.", "APP_ENV", true, List.of("development", "sandbox", "staging", "production")),
            SettingDef.choice("mpesa.daraja.environment", "M-Pesa environment", "Environment", "Which Safaricom Daraja the service calls. Change the credentials in .env first when you switch.", "MPESA_ENV", true, List.of("sandbox", "production")),
            SettingDef.url("frontend.url", "Web app address", "Addresses", "Where the web app is served. Used for redirects and links.", "FRONTEND_URL", true),
            SettingDef.url("auth.service.url", "Auth service address", "Addresses", "Where the auth service can be reached.", "AUTH_SERVICE_URL", false),
            SettingDef.url("commercial.events.developer-service-url", "Developer service address", "Addresses", "Where payment events are sent for merchants.", "DEVELOPER_SERVICE_URL", false),
            SettingDef.url("mpesa.daraja.callback-url", "STK push callback", "M-Pesa addresses", "Safaricom calls this when a customer finishes an STK push.", "MPESA_CALLBACK_URL", true),
            SettingDef.url("mpesa.daraja.c2b.validation-url", "C2B validation", "M-Pesa addresses", "Safaricom asks this before accepting a Pay Bill payment.", "MPESA_C2B_VALIDATION_URL", true),
            SettingDef.url("mpesa.daraja.c2b.confirmation-url", "C2B confirmation", "M-Pesa addresses", "Safaricom tells this about a completed Pay Bill payment.", "MPESA_C2B_CONFIRMATION_URL", true),
            SettingDef.url("mpesa.daraja.b2c.result-url", "B2C result", "M-Pesa addresses", "The answer to a payout to a phone.", "MPESA_B2C_RESULT_URL", true),
            SettingDef.url("mpesa.daraja.b2c.queue-timeout-url", "B2C timeout", "M-Pesa addresses", "Called when a payout to a phone times out.", "MPESA_B2C_TIMEOUT_URL", true),
            SettingDef.url("mpesa.daraja.b2b.result-url", "B2B result", "M-Pesa addresses", "The answer to a payment to a business.", "MPESA_B2B_RESULT_URL", true),
            SettingDef.url("mpesa.daraja.b2b.queue-timeout-url", "B2B timeout", "M-Pesa addresses", "Called when a payment to a business times out.", "MPESA_B2B_TIMEOUT_URL", true),
            SettingDef.url("mpesa.daraja.transaction-status.result-url", "Transaction status result", "M-Pesa addresses", "The answer to a transaction status query.", "MPESA_STATUS_RESULT_URL", true),
            SettingDef.url("mpesa.daraja.transaction-status.queue-timeout-url", "Transaction status timeout", "M-Pesa addresses", "Called when a status query times out.", "MPESA_STATUS_TIMEOUT_URL", true),
            SettingDef.url("mpesa.daraja.account-balance.result-url", "Account balance result", "M-Pesa addresses", "The answer to an account balance query.", "MPESA_BALANCE_RESULT_URL", true),
            SettingDef.url("mpesa.daraja.account-balance.queue-timeout-url", "Account balance timeout", "M-Pesa addresses", "Called when a balance query times out.", "MPESA_BALANCE_TIMEOUT_URL", true),
            SettingDef.url("mpesa.daraja.reversal.result-url", "Reversal result", "M-Pesa addresses", "The answer to a reversal.", "MPESA_REVERSAL_RESULT_URL", true),
            SettingDef.url("mpesa.daraja.reversal.queue-timeout-url", "Reversal timeout", "M-Pesa addresses", "Called when a reversal times out.", "MPESA_REVERSAL_TIMEOUT_URL", true),
            SettingDef.url("mpesa.daraja.b2-pochi.result-url", "Pochi result", "M-Pesa addresses", "The answer to a Pochi la Biashara payment.", "MPESA_POCHI_RESULT_URL", true),
            SettingDef.url("mpesa.daraja.b2-pochi.queue-timeout-url", "Pochi timeout", "M-Pesa addresses", "Called when a Pochi payment times out.", "MPESA_POCHI_TIMEOUT_URL", true),
            SettingDef.url("mpesa.daraja.pull-transactions.callback-url", "Pull transactions callback", "M-Pesa addresses", "Safaricom sends pulled transactions here.", "MPESA_PULL_CALLBACK_URL", true),
            SettingDef.number("mpesa.daraja.b2c.min-amount", "Smallest payout to a phone (KES)", "M-Pesa limits", "Payouts below this are refused.", null, true),
            SettingDef.number("mpesa.daraja.b2c.max-amount", "Largest payout to a phone (KES)", "M-Pesa limits", "Payouts above this are refused. Confirm your tier with Safaricom.", null, true),
            SettingDef.number("mpesa.daraja.b2b.min-amount", "Smallest payment to a business (KES)", "M-Pesa limits", "Payments below this are refused.", null, true),
            SettingDef.number("mpesa.daraja.b2b.max-amount", "Largest payment to a business (KES)", "M-Pesa limits", "Payments above this are refused.", null, true),
            SettingDef.number("mpesa.daraja.b2-pochi.min-amount", "Smallest Pochi payment (KES)", "M-Pesa limits", "Payments below this are refused.", null, true),
            SettingDef.number("mpesa.daraja.b2-pochi.max-amount", "Largest Pochi payment (KES)", "M-Pesa limits", "Payments above this are refused.", null, true),
            SettingDef.number("mpesa.daraja.b2c-hakikisha.max-checks-per-hour", "Name checks per person each hour", "M-Pesa limits", "How many phone numbers one person may check the registered name of in an hour.", "MPESA_B2C_HAKIKISHA_MAX_PER_HOUR", true),
            SettingDef.url("stripe.connect.return-url", "Stripe return address", "Providers", "Where Stripe sends a person after connecting a payout account.", "STRIPE_CONNECT_RETURN_URL", true),
            SettingDef.url("stripe.connect.refresh-url", "Stripe refresh address", "Providers", "Where Stripe sends a person when the connect link expired.", "STRIPE_CONNECT_REFRESH_URL", true),
            SettingDef.url("paypal.return-url", "PayPal return address", "Providers", "Where PayPal sends a person after approving.", "PAYPAL_RETURN_URL", true),
            SettingDef.url("paypal.cancel-url", "PayPal cancel address", "Providers", "Where PayPal sends a person who cancels.", "PAYPAL_CANCEL_URL", true),
            SettingDef.url("flutterwave.redirect-url", "Flutterwave redirect address", "Providers", "Where Flutterwave sends a person after paying.", "FLUTTERWAVE_REDIRECT_URL", true),
            SettingDef.url("nowpayments.callback-url", "Crypto callback", "Providers", "NOWPayments tells this about a payment.", "NOWPAYMENTS_CALLBACK_URL", true),
            SettingDef.url("nowpayments.base-url", "Crypto provider address", "Providers", "The NOWPayments API address, sandbox or live.", "NOWPAYMENTS_BASE_URL", true),
            SettingDef.url("commercial.mpesa.callback-base-url", "Payments API M-Pesa callback address", "Payments API", "Public https address Safaricom can reach, no trailing path.", "COMMERCIAL_MPESA_CALLBACK_BASE_URL", false),
            SettingDef.url("commercial.links.checkout-base-url", "Checkout page address", "Payments API", "Where payment links open. The link is this address plus /pay/{id}.", "COMMERCIAL_LINKS_CHECKOUT_BASE_URL", false),
            SettingDef.url("commercial.links.sandbox-checkout-base-url", "Sandbox checkout page address", "Payments API", "The same for sandbox links.", "COMMERCIAL_LINKS_SANDBOX_CHECKOUT_BASE_URL", false),
            SettingDef.feature("feature.deposits", "Deposits", "Customers can add money to their wallets."),
            SettingDef.feature("feature.withdrawals", "Withdrawals", "Customers can send money out of their wallets."),
            SettingDef.feature("feature.transfers", "Transfers between wallets", "Customers can send money to another wallet."),
            SettingDef.feature("feature.stripe", "Stripe cards and accounts", "Customers can save cards, connect payout accounts and confirm Stripe deposits."),
            SettingDef.feature("feature.paypal", "PayPal", "Customers can link PayPal and confirm PayPal deposits."),
            SettingDef.feature("feature.flutterwave", "Flutterwave", "Customers can link Flutterwave and confirm Flutterwave deposits."),
            SettingDef.feature("feature.phone-owner-check", "Phone number name check", "People can check the name registered on an M-Pesa number before using it."),
            SettingDef.feature("feature.wallet-merchant-applications", "Merchant applications from the wallet", "Wallet owners can start, fill in and submit a merchant application from the Premisave app."),
            SettingDef.feature("feature.commercial-live", "Live payments API", "Merchants can use the live payments API."),
            SettingDef.feature("feature.commercial-sandbox", "Sandbox payments API", "Developers can use the sandbox payments API.")
    );

    private final List<FeatureRoute> routes = List.of(
            new FeatureRoute("POST", "/wallet/deposit", "feature.deposits", "Deposits are switched off by an administrator for now."),
            new FeatureRoute("POST", "/disbursements", "feature.withdrawals", "Withdrawals are switched off by an administrator for now."),
            new FeatureRoute("POST", "/wallet/transfer", "feature.transfers", "Transfers between wallets are switched off by an administrator for now."),
            new FeatureRoute("*", "/wallet/stripe", "feature.stripe", "Stripe is switched off by an administrator for now."),
            new FeatureRoute("POST", "/wallet/deposit/stripe", "feature.stripe", "Stripe is switched off by an administrator for now."),
            new FeatureRoute("*", "/wallet/paypal", "feature.paypal", "PayPal is switched off by an administrator for now."),
            new FeatureRoute("POST", "/wallet/deposit/paypal", "feature.paypal", "PayPal is switched off by an administrator for now."),
            new FeatureRoute("*", "/wallet/flutterwave", "feature.flutterwave", "Flutterwave is switched off by an administrator for now."),
            new FeatureRoute("POST", "/wallet/deposit/flutterwave", "feature.flutterwave", "Flutterwave is switched off by an administrator for now."),
            new FeatureRoute("*", "/wallet/phone-owner", "feature.phone-owner-check", "The phone number name check is switched off by an administrator for now."),
            new FeatureRoute("POST", "/wallet/merchant-applications", "feature.wallet-merchant-applications", "Merchant applications from the wallet are switched off by an administrator for now."),
            new FeatureRoute("PUT", "/wallet/merchant-applications", "feature.wallet-merchant-applications", "Merchant applications from the wallet are switched off by an administrator for now."),
            new FeatureRoute("DELETE", "/wallet/merchant-applications", "feature.wallet-merchant-applications", "Merchant applications from the wallet are switched off by an administrator for now."),
            new FeatureRoute("*", "/internal/commercial/v1/live", "feature.commercial-live", "The live payments API is switched off by an administrator for now."),
            new FeatureRoute("*", "/internal/commercial/v1/sandbox", "feature.commercial-sandbox", "The sandbox payments API is switched off by an administrator for now.")
    );

    public List<SettingDef> all() {
        return settings;
    }

    public Optional<SettingDef> find(String key) {
        return settings.stream().filter(d -> d.key().equals(key)).findFirst();
    }

    public List<FeatureRoute> routes() {
        return routes;
    }
}
