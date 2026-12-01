package com.example.guardian_plus_mobile_app.features.subscriptions.domain.model

import java.time.Instant

/**
 * Non-sensitive information required to verify that the backend
 * has confirmed a subscription payment.
 */
data class PendingPaymentConfirmation(
    val subscriberId: String,
    val subscriptionId: String,
    val planId: String,
    val previousPeriodEnd: String?,
    val entitlementCodes: Set<String>
) {

    val isRenewal: Boolean
        get() = previousPeriodEnd != null

    fun matches(
        subscription: Subscription?,
        entitlements: List<Entitlement>
    ): Boolean {

        if (subscription == null) return false

        if (subscription.subscriberId != subscriberId) return false

        if (subscription.id != subscriptionId) return false

        if (subscription.planId != planId) return false

        if (!subscription.isActive) return false

        val currentEnd = parseInstant(
            subscription.currentPeriodEnd
        ) ?: return false

        if (isRenewal) {
            val previousEnd = parseInstant(
                previousPeriodEnd
            ) ?: return false

            if (!currentEnd.isAfter(previousEnd)) {
                return false
            }
        }

        val grantedCodes = entitlements
            .map { it.code }
            .toSet()

        return grantedCodes.containsAll(entitlementCodes)
    }

    private fun parseInstant(value: String?): Instant? {
        if (value.isNullOrBlank()) return null

        return runCatching {
            Instant.parse(value)
        }.getOrNull()
    }
}
