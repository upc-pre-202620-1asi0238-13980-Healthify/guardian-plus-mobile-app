package com.example.guardian_plus_mobile_app.features.subscriptions.domain

import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Plan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanAction
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.confirmsPayment
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.planActionFor
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.upgradeAmount
import java.math.BigDecimal
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanActionTest {

    private val basic = plan("basic", requiresPayment = false)
    private val premium = plan("premium", requiresPayment = true)
    private val pro = plan("pro", requiresPayment = true, price = "39.90")

    @Test
    fun `without a subscription any active plan can be requested`() {
        assertEquals(PlanAction.SUBSCRIBE, planActionFor(null, premium, null))
        assertEquals(PlanAction.SUBSCRIBE, planActionFor(null, basic, null))
    }

    @Test
    fun `an inactive plan cannot be chosen`() {
        assertNull(planActionFor(null, premium.copy(active = false), null))
    }

    @Test
    fun `a pending paid subscription only offers its own payment or a free plan`() {
        val pending = subscription("premium", status = "PENDING")

        assertEquals(PlanAction.PAY_PENDING, planActionFor(pending, premium, premium))
        assertEquals(PlanAction.SUBSCRIBE, planActionFor(pending, basic, premium))
        assertNull(planActionFor(pending, pro, premium))
    }

    @Test
    fun `an active subscription upgrades to a pricier plan and downgrades to a cheaper one`() {
        val active = subscription("premium", status = "ACTIVE")

        assertEquals(PlanAction.UPGRADE, planActionFor(active, pro, premium))
        assertEquals(PlanAction.DOWNGRADE, planActionFor(active, basic, premium))
        assertNull(planActionFor(active, premium, premium))
    }

    @Test
    fun `a scheduled downgrade is not offered again and blocks renewal`() {
        val downgrading = subscription("premium", status = "ACTIVE", scheduledPlanId = "basic")

        assertNull(planActionFor(downgrading, basic, premium))
        assertEquals(PlanAction.UPGRADE, planActionFor(downgrading, pro, premium))
        assertFalse(downgrading.canRequestRenewal)
    }

    @Test
    fun `an upgrade charges the difference left in the period`() {
        val active = subscription("premium", status = "ACTIVE")
        val halfway = Instant.parse("2026-12-15T09:00:00Z")

        // Half of the S/ 10 difference between Cuidado Pro and Guardian+
        assertEquals(BigDecimal("5.00"), upgradeAmount(active, premium, pro, halfway))
        // Near the end the provider minimum applies
        assertEquals(BigDecimal("2.00"), upgradeAmount(active, premium, pro, Instant.parse("2026-12-30T08:00:00Z")))
        // From a free plan the whole plan is paid
        assertEquals(BigDecimal("39.90"), upgradeAmount(subscription("basic", status = "ACTIVE"), basic, pro, halfway))
        // A downgrade costs nothing now
        assertNull(upgradeAmount(active, premium, basic, halfway))
    }

    @Test
    fun `a scheduled cancellation blocks plan changes`() {
        val cancelling = subscription("premium", status = "ACTIVE", cancelAtPeriodEnd = true)

        assertNull(planActionFor(cancelling, basic, premium))
        assertNull(planActionFor(cancelling, pro, premium))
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

    private fun plan(id: String, requiresPayment: Boolean, price: String = "29.90") = Plan(
        id = id,
        name = id,
        price = if (requiresPayment) BigDecimal(price) else BigDecimal.ZERO,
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
        periodEnd: String? = "2026-12-30T09:00:00Z",
        scheduledPlanId: String? = null
    ) = Subscription(
        id = "subscription-01",
        subscriberId = "subscriber-01",
        planId = planId,
        status = status,
        currentPeriodStart = "2026-11-30T09:00:00Z",
        currentPeriodEnd = periodEnd,
        cancelAtPeriodEnd = cancelAtPeriodEnd,
        scheduledPlanId = scheduledPlanId
    )
}
