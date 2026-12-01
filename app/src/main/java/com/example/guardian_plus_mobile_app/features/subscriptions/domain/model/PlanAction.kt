package com.example.guardian_plus_mobile_app.features.subscriptions.domain.model

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant

/** What choosing a plan does for the current subscription; the same rules the platform enforces. */
enum class PlanAction {
    /** No subscription yet, or a pending one replaced by a free plan: request a new subscription. */
    SUBSCRIBE,

    /** The pending subscription of this paid plan still needs its first payment. */
    PAY_PENDING,

    /** A more expensive plan: the price difference is paid now and the plan changes at once. */
    UPGRADE,

    /** A cheaper plan: it takes over when the period already paid ends. */
    DOWNGRADE
}

/** [currentPlan] is the plan of [current], whose price tells an upgrade from a downgrade. */
fun planActionFor(current: Subscription?, plan: Plan, currentPlan: Plan?): PlanAction? {
    if (!plan.active) return null

    if (current == null) return PlanAction.SUBSCRIBE

    if (current.isPending) {
        return when {
            current.planId == plan.id && plan.requiresPayment -> PlanAction.PAY_PENDING
            !plan.requiresPayment -> PlanAction.SUBSCRIBE
            else -> null
        }
    }

    if (
        !current.isActive ||
        current.cancelAtPeriodEnd ||
        current.planId == plan.id ||
        current.scheduledPlanId == plan.id ||
        currentPlan == null
    ) {
        return null
    }

    return if (plan.price > currentPlan.price) PlanAction.UPGRADE else PlanAction.DOWNGRADE
}

/** Smallest charge Stripe accepts, which the platform applies to an upgrade. */
private val MINIMUM_CHARGE = BigDecimal("2.00")

/**
 * What an upgrade costs today, as the platform charges it: the price difference for the rest of the period, or the
 * whole plan coming from a free one. Null when [plan] is not an upgrade.
 */
fun upgradeAmount(current: Subscription?, currentPlan: Plan?, plan: Plan, now: Instant = Instant.now()): BigDecimal? {
    if (current == null || planActionFor(current, plan, currentPlan) != PlanAction.UPGRADE) return null
    if (currentPlan!!.price.signum() == 0) return plan.price.setScale(2, RoundingMode.HALF_UP)

    val start = current.currentPeriodStart?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
    val end = current.currentPeriodEnd?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
    val period = Duration.between(start, end).seconds
    if (period <= 0) return null
    val remaining = Duration.between(now, end).seconds.coerceIn(0, period)

    val difference = plan.price - currentPlan.price
    val prorated = (difference * BigDecimal(remaining)).divide(BigDecimal(period), 2, RoundingMode.HALF_UP)
    return prorated.max(MINIMUM_CHARGE.min(difference)).setScale(2, RoundingMode.HALF_UP)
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
