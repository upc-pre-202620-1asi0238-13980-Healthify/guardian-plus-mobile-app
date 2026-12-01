package com.example.guardian_plus_mobile_app.features.subscriptions.presentation.myplan

import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanAction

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
    val isLoading: Boolean = false,
    val isCancelling: Boolean = false,
    val isProcessing: Boolean = false,
    val isAwaitingConfirmation: Boolean = false,
    val paymentRequest: PaymentSheetRequest? = null,
    val actionMessage: String? = null,
    val actionError: String? = null,
    val errorMessage: String? = null,

    // Additional subscription details.
    val currentPeriodStart: String? = null,
    val currentPeriodEnd: String? = null,
    val currentPriceLabel: String = "",
    val cancelAtPeriodEnd: Boolean = false,
    val isPendingPayment: Boolean = false,
    val scheduledChangeNotice: String? = null,
    val canKeepCurrentPlan: Boolean = false
) {
    val isBusy: Boolean
        get() = isLoading ||
                isCancelling ||
                isProcessing

    val canMutate: Boolean
        get() = !isBusy &&
                !isAwaitingConfirmation &&
                errorMessage == null

    val canRefresh: Boolean
        get() = !isBusy && paymentRequest == null
}

data class PlanOptionUi(
    val id: String,
    val name: String,
    val priceLabel: String,
    val isCurrent: Boolean,
    val actionLabel: String?,

    // Benefits obtained from the backend catalog.
    val entitlementCodes: Set<String> = emptySet(),
    val requiresPayment: Boolean = false,
    val note: String? = null,
    val action: PlanAction? = null
)

data class PaymentSheetRequest(
    val clientSecret: String
)

sealed interface PaymentSheetOutcome {
    data object Completed : PaymentSheetOutcome

    data object Canceled : PaymentSheetOutcome

    data class Failed(
        val message: String?
    ) : PaymentSheetOutcome
}
