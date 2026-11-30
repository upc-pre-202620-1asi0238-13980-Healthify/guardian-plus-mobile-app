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

    suspend fun changePlan(
        subscriptionId: String,
        newPlanId: String
    ): Result<Subscription>

    suspend fun requestCancellation(
        subscriptionId: String
    ): Result<Subscription>
}
