package com.example.guardian_plus_mobile_app.features.subscriptions.application

import com.example.guardian_plus_mobile_app.features.auth.application.GetCurrentSessionUseCase
import com.example.guardian_plus_mobile_app.features.auth.domain.model.valueobjects.AuthenticatedSession
import com.example.guardian_plus_mobile_app.features.auth.domain.repositories.SessionRepository
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Entitlement
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.MinimumPlan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PaymentInitiation
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Plan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanEntitlements
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.repositories.SubscriptionRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class EntitlementStoreTest {

    private class FakeSubscriptionRepository(
        private val subscription: Result<Subscription?>,
        private val entitlements: Result<List<Entitlement>> = Result.success(emptyList())
    ) : SubscriptionRepository {
        override suspend fun findCurrentSubscription(subscriberId: String) = subscription
        override suspend fun findEntitlements(subscriberId: String) = entitlements

        override suspend fun findPlans(): Result<List<Plan>> = error("unused")
        override suspend fun requestSubscription(subscriberId: String, planId: String): Result<Subscription> = error("unused")
        override suspend fun initiateActivationPayment(subscriptionId: String): Result<PaymentInitiation> = error("unused")
        override suspend fun initiateRenewalPayment(subscriptionId: String): Result<PaymentInitiation> = error("unused")
        override suspend fun initiatePlanChangePayment(subscriptionId: String, newPlanId: String): Result<PaymentInitiation> =
            error("unused")
        override suspend fun changePlan(subscriptionId: String, newPlanId: String): Result<Subscription> = error("unused")
        override suspend fun cancelScheduledPlanChange(subscriptionId: String): Result<Subscription> = error("unused")
        override suspend fun requestCancellation(subscriptionId: String): Result<Subscription> = error("unused")
    }

    private object NoSession : SessionRepository {
        override fun currentSession(): AuthenticatedSession? = null
        override fun save(session: AuthenticatedSession) = Unit
        override fun clear() = Unit
    }

    private fun fetch(repository: SubscriptionRepository): EntitlementState = runBlocking {
        EntitlementStore(repository, GetCurrentSessionUseCase(NoSession)).fetch("account")
    }

    private fun subscription(status: String) = Subscription(
        id = "sub", subscriberId = "account", planId = "guardian", status = status,
        currentPeriodStart = null, currentPeriodEnd = null, cancelAtPeriodEnd = false
    )

    private fun entitlement(code: String) = Entitlement(code = code, name = code, description = "")

    @Test
    fun `without a subscription the account has the Esencial plan`() {
        assertEquals(EntitlementState.Loaded(PlanEntitlements.ESSENTIAL), fetch(FakeSubscriptionRepository(Result.success(null))))
    }

    @Test
    fun `a pending subscription counts as Esencial even if the platform lists more`() {
        val state = fetch(
            FakeSubscriptionRepository(
                Result.success(subscription("PENDING")),
                Result.success(listOf(entitlement(PlanEntitlements.HEALTH_MONITORING)))
            )
        )

        assertEquals(EntitlementState.Loaded(PlanEntitlements.ESSENTIAL), state)
        assertFalse(state.allows(PlanEntitlements.HEALTH_MONITORING))
    }

    @Test
    fun `an active subscription grants what the platform lists`() {
        val state = fetch(
            FakeSubscriptionRepository(
                Result.success(subscription("ACTIVE")),
                Result.success(listOf(entitlement(PlanEntitlements.HEALTH_MONITORING), entitlement(PlanEntitlements.GEOFENCING)))
            )
        )

        assertTrue(state.allows(PlanEntitlements.HEALTH_MONITORING))
        assertTrue(state.allows(PlanEntitlements.GEOFENCING))
        assertTrue(state.allows(PlanEntitlements.EMERGENCY_ALERTS))
        assertFalse(state.allows(PlanEntitlements.VITAL_SIGNS_HISTORY))
    }

    @Test
    fun `a network error fails open`() {
        val state = fetch(FakeSubscriptionRepository(Result.failure(Exception("offline"))))

        assertEquals(EntitlementState.Unavailable, state)
        assertTrue(state.allows(PlanEntitlements.VITAL_SIGNS_HISTORY))
    }

    @Test
    fun `entitlements that cannot be read fail open`() {
        val state = fetch(FakeSubscriptionRepository(Result.success(subscription("ACTIVE")), Result.failure(Exception("500"))))

        assertEquals(EntitlementState.Unavailable, state)
    }

    @Test
    fun `nothing is shown while the plan is loading`() {
        assertFalse(EntitlementState.Loading.allows(PlanEntitlements.HEALTH_MONITORING))
    }

    @Test
    fun `each feature names the cheapest plan that includes it`() {
        assertEquals(MinimumPlan.GUARDIAN_PLUS, PlanEntitlements.minimumPlan(PlanEntitlements.REAL_TIME_LOCATION))
        assertEquals(MinimumPlan.CARE_PRO, PlanEntitlements.minimumPlan(PlanEntitlements.LOCATION_HISTORY))
    }
}
