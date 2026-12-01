package com.example.guardian_plus_mobile_app.features.subscriptions.domain.repositories

import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Entitlement
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PaymentInitiation
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Plan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription

interface SubscriptionRepository {

    suspend fun findPlans(): Result<List<Plan>>

    suspend fun findCurrentSubscription(
        subscriberId: String
    ): Result<Subscription?>

    suspend fun findEntitlements(
        subscriberId: String
    ): Result<List<Entitlement>>

    suspend fun requestSubscription(
        subscriberId: String,
        planId: String
    ): Result<Subscription>

    suspend fun initiateActivationPayment(
        subscriptionId: String
    ): Result<PaymentInitiation>

    suspend fun initiateRenewalPayment(
        subscriptionId: String
    ): Result<PaymentInitiation>

    /** Pays the difference to move to a more expensive plan; the plan changes once the payment is confirmed. */
    suspend fun initiatePlanChangePayment(
        subscriptionId: String,
        newPlanId: String
    ): Result<PaymentInitiation>

    /** Schedules a cheaper plan for the end of the current period. */
    suspend fun changePlan(
        subscriptionId: String,
        newPlanId: String
    ): Result<Subscription>

    /** Keeps the current plan instead of the scheduled downgrade. */
    suspend fun cancelScheduledPlanChange(
        subscriptionId: String
    ): Result<Subscription>

    suspend fun requestCancellation(
        subscriptionId: String
    ): Result<Subscription>
}
