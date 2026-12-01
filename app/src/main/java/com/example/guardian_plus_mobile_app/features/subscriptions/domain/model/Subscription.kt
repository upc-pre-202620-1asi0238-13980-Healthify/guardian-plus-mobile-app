package com.example.guardian_plus_mobile_app.features.subscriptions.domain.model

data class Subscription(
    val id: String,
    val subscriberId: String,
    val planId: String,
    val status: String,
    val currentPeriodStart: String?,
    val currentPeriodEnd: String?,
    val cancelAtPeriodEnd: Boolean,
    /** The cheaper plan the subscription moves to when the current period ends, if one is scheduled. */
    val scheduledPlanId: String? = null
) {
    val isActive: Boolean get() = status == "ACTIVE"

    val isPending: Boolean get() = status == "PENDING"

    val hasScheduledPlanChange: Boolean get() = scheduledPlanId != null

    // Renewing while a downgrade waits would pay for the plan about to be left
    val canRequestRenewal: Boolean
        get() = isActive && !cancelAtPeriodEnd && !hasScheduledPlanChange && currentPeriodEnd != null
}
