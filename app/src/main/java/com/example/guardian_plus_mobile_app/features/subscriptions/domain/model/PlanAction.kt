package com.example.guardian_plus_mobile_app.features.subscriptions.domain.model

import java.time.Instant

/** What choosing a plan does for the current subscription; the same rules the platform enforces. */
enum class PlanAction {
    /** No subscription yet, or a pending one replaced by a free plan: request a new subscription. */
    SUBSCRIBE,

    /** The pending subscription of this paid plan still needs its first payment. */
    PAY_PENDING,

    /** An active subscription moves to a free plan; paid plan changes are not available. */
    SWITCH_TO_FREE
}

fun planActionFor(current: Subscription?, plan: Plan): PlanAction? {
    if (!plan.active) return null

    if (current == null) return PlanAction.SUBSCRIBE

    if (current.isPending) {
        return when {
            current.planId == plan.id && plan.requiresPayment -> PlanAction.PAY_PENDING
            !plan.requiresPayment -> PlanAction.SUBSCRIBE
            else -> null
        }
    }

    return if (
        current.isActive &&
        !current.cancelAtPeriodEnd &&
        current.planId != plan.id &&
        !plan.requiresPayment
    ) {
        PlanAction.SWITCH_TO_FREE
    } else {
        null
    }
}

/**
 * True once the platform reflects a payment: the subscription is active on [planId] and, for a renewal,
 * its period moved past [previousPeriodEnd]. Only the Stripe webhook makes this happen, never the app.
 */
fun Subscription?.confirmsPayment(planId: String, previousPeriodEnd: String?): Boolean {
    if (this == null || !isActive || this.planId != planId) return false

    if (previousPeriodEnd == null) return true

    val end = currentPeriodEnd ?: return false

    return runCatching {
        Instant.parse(end).isAfter(Instant.parse(previousPeriodEnd))
    }.getOrDefault(false)
}
