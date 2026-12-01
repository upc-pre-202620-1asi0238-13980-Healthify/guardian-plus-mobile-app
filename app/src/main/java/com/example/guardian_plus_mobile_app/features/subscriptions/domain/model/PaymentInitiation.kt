package com.example.guardian_plus_mobile_app.features.subscriptions.domain.model

/**
 * Payment initiated by the platform.
 * The client secret is used only to present Stripe PaymentSheet.
 */
data class PaymentInitiation(
    val provider: String,
    val externalReference: String,
    val status: String,
    val clientSecret: String?
) {

    val isStripe: Boolean
        get() = provider.equals(
            "stripe",
            ignoreCase = true
        )

    val isPending: Boolean
        get() = status.equals(
            "PENDING",
            ignoreCase = true
        )

    val isConfirmed: Boolean
        get() = status.equals(
            "CONFIRMED",
            ignoreCase = true
        )

    val isFailed: Boolean
        get() = status.equals(
            "FAILED",
            ignoreCase = true
        )

    val canPresentPaymentSheet: Boolean
        get() = isStripe &&
                isPending &&
                !clientSecret.isNullOrBlank()

    val requiresConfirmation: Boolean
        get() = isStripe &&
                (isConfirmed ||
                 (isPending && clientSecret.isNullOrBlank()))
}
