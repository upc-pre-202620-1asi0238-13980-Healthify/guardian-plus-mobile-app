package com.example.guardian_plus_mobile_app.features.subscriptions.domain.model

/** Payment the platform started with its provider; [clientSecret] opens the Stripe PaymentSheet. */
data class PaymentInitiation(
    val provider: String,
    val externalReference: String,
    val status: String,
    val clientSecret: String?
) {
    val canPresentPaymentSheet: Boolean
        get() = provider == "stripe" && status == "PENDING" && !clientSecret.isNullOrBlank()
}
