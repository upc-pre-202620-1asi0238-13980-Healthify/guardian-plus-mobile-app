package com.example.guardian_plus_mobile_app.features.subscriptions.domain

import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Entitlement
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PendingPaymentConfirmation
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PendingPaymentConfirmationTest {

    private val activation = PendingPaymentConfirmation(
        subscriberId = "subscriber-01",
        subscriptionId = "subscription-01",
        planId = "premium",
        previousPeriodEnd = null,
        entitlementCodes = setOf(
            "EMERGENCY_ALERTS",
            "BASIC_REMINDERS"
        )
    )

    private val renewal = activation.copy(
        previousPeriodEnd = "2026-12-30T09:00:00Z"
    )

    private val activeSubscription = Subscription(
        id = "subscription-01",
        subscriberId = "subscriber-01",
        planId = "premium",
        status = "ACTIVE",
        currentPeriodStart = "2026-11-30T09:00:00Z",
        currentPeriodEnd = "2026-12-30T09:00:00Z",
        cancelAtPeriodEnd = false
    )

    private val entitlements = listOf(
        Entitlement(
            code = "EMERGENCY_ALERTS",
            name = "Emergency alerts",
            description = "Emergency notifications"
        ),
        Entitlement(
            code = "BASIC_REMINDERS",
            name = "Basic reminders",
            description = "Daily reminders"
        )
    )

    @Test
    fun `activation is confirmed with matching subscription and benefits`() {
        assertFalse(activation.isRenewal)

        assertTrue(
            activation.matches(
                activeSubscription,
                entitlements
            )
        )
    }

    @Test
    fun `missing subscription is not confirmed`() {
        assertFalse(
            activation.matches(null, entitlements)
        )
    }

    @Test
    fun `pending subscription is not confirmed`() {
        assertFalse(
            activation.matches(
                activeSubscription.copy(status = "PENDING"),
                entitlements
            )
        )
    }

    @Test
    fun `different subscriber is rejected`() {
        assertFalse(
            activation.matches(
                activeSubscription.copy(
                    subscriberId = "subscriber-02"
                ),
                entitlements
            )
        )
    }

    @Test
    fun `different subscription is rejected`() {
        assertFalse(
            activation.matches(
                activeSubscription.copy(
                    id = "subscription-02"
                ),
                entitlements
            )
        )
    }

    @Test
    fun `different plan is rejected`() {
        assertFalse(
            activation.matches(
                activeSubscription.copy(planId = "pro"),
                entitlements
            )
        )
    }

    @Test
    fun `missing entitlement prevents confirmation`() {
        assertFalse(
            activation.matches(
                activeSubscription,
                entitlements.take(1)
            )
        )
    }

    @Test
    fun `additional granted entitlements are accepted`() {
        val additional = entitlements + Entitlement(
            code = "HEALTH_MONITORING",
            name = "Health monitoring",
            description = "Health information"
        )

        assertTrue(
            activation.matches(
                activeSubscription,
                additional
            )
        )
    }

    @Test
    fun `invalid billing period prevents confirmation`() {
        assertFalse(
            activation.matches(
                activeSubscription.copy(
                    currentPeriodEnd = "invalid-date"
                ),
                entitlements
            )
        )

        assertFalse(
            activation.matches(
                activeSubscription.copy(
                    currentPeriodEnd = null
                ),
                entitlements
            )
        )
    }

    @Test
    fun `renewal is not confirmed before the period advances`() {
        assertTrue(renewal.isRenewal)

        assertFalse(
            renewal.matches(
                activeSubscription,
                entitlements
            )
        )

        assertFalse(
            renewal.matches(
                activeSubscription.copy(
                    currentPeriodEnd = "2026-12-01T09:00:00Z"
                ),
                entitlements
            )
        )
    }

    @Test
    fun `renewal requires an extended period and all benefits`() {
        val renewed = activeSubscription.copy(
            currentPeriodStart = "2026-12-30T09:00:00Z",
            currentPeriodEnd = "2027-01-30T09:00:00Z"
        )

        assertTrue(
            renewal.matches(
                renewed,
                entitlements
            )
        )

        assertFalse(
            renewal.matches(
                renewed,
                emptyList()
            )
        )
    }

    @Test
    fun `upgrade is not confirmed while the previous plan remains active`() {
        val upgrade = activation.copy(
            planId = "pro"
        )

        assertFalse(
            upgrade.matches(
                activeSubscription,
                entitlements
            )
        )
    }

    @Test
    fun `scheduled plan change does not confirm an upgrade payment`() {
        val upgrade = activation.copy(
            planId = "pro"
        )

        val scheduled = activeSubscription.copy(
            scheduledPlanId = "pro"
        )

        assertFalse(
            upgrade.matches(
                scheduled,
                entitlements
            )
        )
    }

    @Test
    fun `upgrade can be confirmed without extending the billing period`() {
        val upgrade = activation.copy(
            planId = "pro",
            entitlementCodes = activation.entitlementCodes +
                "LOCATION_HISTORY"
        )

        val upgraded = activeSubscription.copy(
            planId = "pro"
        )

        val upgradedEntitlements = entitlements + Entitlement(
            code = "LOCATION_HISTORY",
            name = "Location history",
            description = "Previous locations"
        )

        assertTrue(
            upgrade.matches(
                upgraded,
                upgradedEntitlements
            )
        )
    }

    @Test
    fun `upgrade requires all entitlements of the destination plan`() {
        val upgrade = activation.copy(
            planId = "pro",
            entitlementCodes = activation.entitlementCodes +
                "LOCATION_HISTORY"
        )

        val upgraded = activeSubscription.copy(
            planId = "pro"
        )

        assertFalse(
            upgrade.matches(
                upgraded,
                entitlements
            )
        )
    }
}
