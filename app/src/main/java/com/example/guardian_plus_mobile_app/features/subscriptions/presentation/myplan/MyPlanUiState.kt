package com.example.guardian_plus_mobile_app.features.subscriptions.presentation.myplan

data class MyPlanUiState(
    val subscriptionId: String? = null,
    val planName: String = "",
    val statusLabel: String = "",
    val description: String = "",
    val benefits: List<String> = emptyList(),
    val billingCycle: String = "",
    val automaticRenewal: Boolean = false,
    val hasSubscription: Boolean = false,
    val plans: List<PlanOptionUi> = emptyList(),
    val canRenew: Boolean = false,
    val canCancel: Boolean = false,
    /** "Tu plan cambiará a ... el ...", while a downgrade waits for the end of the period. */
    val scheduledChangeNotice: String? = null,
    val canKeepCurrentPlan: Boolean = false,
    val isLoading: Boolean = false,
    val isCancelling: Boolean = false,
    val isProcessing: Boolean = false,
    val isAwaitingConfirmation: Boolean = false,
    val paymentRequest: PaymentSheetRequest? = null,
    val actionMessage: String? = null,
    val actionError: String? = null,
    val errorMessage: String? = null
)

data class PlanOptionUi(
    val id: String,
    val name: String,
    val priceLabel: String,
    val isCurrent: Boolean,
    /** Button text, or null when this plan cannot be chosen right now. */
    val actionLabel: String?,
    /** What choosing it means: what is paid today, or when the change applies. */
    val note: String? = null
)

/** Asks the screen to open the Stripe PaymentSheet for this PaymentIntent. */
data class PaymentSheetRequest(
    val clientSecret: String
)

sealed interface PaymentSheetOutcome {
    data object Completed : PaymentSheetOutcome
    data object Canceled : PaymentSheetOutcome
    data class Failed(val message: String?) : PaymentSheetOutcome
}
