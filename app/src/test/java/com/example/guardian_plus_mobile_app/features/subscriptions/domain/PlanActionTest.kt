package com.example.guardian_plus_mobile_app.features.subscriptions.domain

import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Plan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanAction
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.confirmsPayment
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.planActionFor
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanActionTest {

    private val basic = plan("basic", requiresPayment = false)
    private val premium = plan("premium", requiresPayment = true)
    private val pro = plan("pro", requiresPayment = true)

    @Test
    fun `without a subscription any active plan can be requested`() {
        assertEquals(PlanAction.SUBSCRIBE, planActionFor(null, premium))
        assertEquals(PlanAction.SUBSCRIBE, planActionFor(null, basic))
    }

    @Test
    fun `an inactive plan cannot be chosen`() {
        assertNull(planActionFor(null, premium.copy(active = false)))
    }

    @Test
    fun `a pending paid subscription only offers its own payment or a free plan`() {
        val pending = subscription("premium", status = "PENDING")

        assertEquals(PlanAction.PAY_PENDING, planActionFor(pending, premium))
        assertEquals(PlanAction.SUBSCRIBE, planActionFor(pending, basic))
        assertNull(planActionFor(pending, pro))
    }

    @Test
    fun `an active subscription can only move to a free plan`() {
        val active = subscription("premium", status = "ACTIVE")

        assertEquals(PlanAction.SWITCH_TO_FREE, planActionFor(active, basic))
        assertNull(planActionFor(active, pro))
        assertNull(planActionFor(active, premium))
    }

    @Test
    fun `a scheduled cancellation blocks plan changes`() {
        val cancelling = subscription("premium", status = "ACTIVE", cancelAtPeriodEnd = true)

        assertNull(planActionFor(cancelling, basic))
    }

    @Test
    fun `an activation is confirmed once the plan is active`() {
        assertFalse(subscription("premium", status = "PENDING").confirmsPayment("premium", null))
        assertFalse(subscription("basic", status = "ACTIVE").confirmsPayment("premium", null))
        assertTrue(subscription("premium", status = "ACTIVE").confirmsPayment("premium", null))
        assertFalse(null.confirmsPayment("premium", null))
    }

    @Test
    fun `a renewal is confirmed only when the period moves forward`() {
        val previousEnd = "2026-12-30T09:00:00Z"

        val samePeriod = subscription("premium", status = "ACTIVE", periodEnd = previousEnd)
        val renewed = subscription("premium", status = "ACTIVE", periodEnd = "2027-01-29T09:00:00Z")

        assertFalse(samePeriod.confirmsPayment("premium", previousEnd))
        assertTrue(renewed.confirmsPayment("premium", previousEnd))
    }

    @Test
    fun `renewal needs an active subscription that is not being cancelled`() {
        assertTrue(subscription("premium", status = "ACTIVE", periodEnd = "2026-12-30T09:00:00Z").canRequestRenewal)
        assertFalse(subscription("premium", status = "ACTIVE", periodEnd = null).canRequestRenewal)
        assertFalse(
            subscription(
                "premium",
                status = "ACTIVE",
                cancelAtPeriodEnd = true,
                periodEnd = "2026-12-30T09:00:00Z"
            ).canRequestRenewal
        )
    }

    private fun plan(id: String, requiresPayment: Boolean) = Plan(
        id = id,
        name = id,
        price = if (requiresPayment) BigDecimal("29.90") else BigDecimal.ZERO,
        currency = "PEN",
        billingCycle = "MONTHLY",
        active = true,
        requiresPayment = requiresPayment,
        entitlementCodes = emptySet()
    )

    private fun subscription(
        planId: String,
        status: String,
        cancelAtPeriodEnd: Boolean = false,
        periodEnd: String? = "2026-12-30T09:00:00Z"
    ) = Subscription(
        id = "subscription-01",
        subscriberId = "subscriber-01",
        planId = planId,
        status = status,
        currentPeriodStart = "2026-11-30T09:00:00Z",
        currentPeriodEnd = periodEnd,
        cancelAtPeriodEnd = cancelAtPeriodEnd
    )
}
