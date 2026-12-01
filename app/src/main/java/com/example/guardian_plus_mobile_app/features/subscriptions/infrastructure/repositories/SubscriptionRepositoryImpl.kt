package com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.repositories

import com.example.guardian_plus_mobile_app.core.network.apiCall
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Entitlement
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PaymentInitiation
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Plan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.repositories.SubscriptionRepository
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.ChangeSubscriptionPlanDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.PlanChangePaymentDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.RequestSubscriptionDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.services.SubscriptionService
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.toDomain
import javax.inject.Inject

class SubscriptionRepositoryImpl @Inject constructor(
    private val service: SubscriptionService
) : SubscriptionRepository {

    override suspend fun findPlans(): Result<List<Plan>> =
        apiCall(
            request = {
                service.getPlans()
            }
        ) { plans ->
            plans.map {
                it.toDomain()
            }
        }

    override suspend fun findCurrentSubscription(
        subscriberId: String
    ): Result<Subscription?> =
        apiCall(
            request = {
                service.getCurrentSubscription(subscriberId)
            },
            onNotFound = { null }
        ) {
            it.toDomain()
        }

    override suspend fun findEntitlements(
        subscriberId: String
    ): Result<List<Entitlement>> =
        apiCall(
            request = {
                service.getEntitlements(subscriberId)
            },
            onNotFound = { emptyList() }
        ) { response ->
            response.entitlements.map {
                it.toDomain()
            }
        }

    override suspend fun requestSubscription(
        subscriberId: String,
        planId: String
    ): Result<Subscription> =
        apiCall(
            request = {
                service.requestSubscription(
                    RequestSubscriptionDto(
                        subscriberId = subscriberId,
                        planId = planId
                    )
                )
            }
        ) {
            it.toDomain()
        }

    override suspend fun initiateActivationPayment(
        subscriptionId: String
    ): Result<PaymentInitiation> =
        apiCall(
            request = {
                service.initiateActivationPayment(subscriptionId)
            }
        ) {
            it.toDomain()
        }

    override suspend fun initiateRenewalPayment(
        subscriptionId: String
    ): Result<PaymentInitiation> =
        apiCall(
            request = {
                service.initiateRenewalPayment(subscriptionId)
            }
        ) {
            it.toDomain()
        }

    override suspend fun changePlan(
        subscriptionId: String,
        newPlanId: String
    ): Result<Subscription> =
        apiCall(
            request = {
                service.changePlan(
                    subscriptionId,
                    ChangeSubscriptionPlanDto(newPlanId)
                )
            }
        ) {
            it.toDomain()
        }

    override suspend fun initiatePlanChangePayment(
        subscriptionId: String,
        newPlanId: String
    ): Result<PaymentInitiation> =
        apiCall(
            request = {
                service.initiatePlanChangePayment(
                    subscriptionId,
                    PlanChangePaymentDto(newPlanId)
                )
            }
        ) {
            it.toDomain()
        }

    override suspend fun cancelScheduledPlanChange(
        subscriptionId: String
    ): Result<Subscription> =
        apiCall(
            request = {
                service.cancelScheduledPlanChange(subscriptionId)
            }
        ) {
            it.toDomain()
        }

    override suspend fun requestCancellation(
        subscriptionId: String
    ): Result<Subscription> =
        apiCall(
            request = {
                service.requestCancellation(subscriptionId)
            }
        ) {
            it.toDomain()
        }
}
