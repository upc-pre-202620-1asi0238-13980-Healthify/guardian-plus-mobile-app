package com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto

import java.math.BigDecimal

data class SubscriptionDto(
    val id: String,
    val subscriberId: String,
    val planId: String,
    val status: String,
    val currentPeriodStart: String?,
    val currentPeriodEnd: String?,
    val cancelAtPeriodEnd: Boolean,
    val scheduledPlanId: String? = null
)

data class EntitlementDto(
    val code: String,
    val name: String,
    val description: String
)

data class EntitlementSetDto(
    val subscriptionId: String,
    val entitlements: List<EntitlementDto>,
    val updatedAt: String?
)

data class PlanDto(
    val id: String,
    val name: String,
    val price: BigDecimal,
    val currency: String,
    val billingCycle: String,
    val active: Boolean,
    val requiresPayment: Boolean,
    val entitlementCodes: List<String>?
)

data class PaymentInitiationDto(
    val provider: String,
    val externalReference: String,
    val status: String,
    val clientSecret: String?
)

data class RequestSubscriptionDto(
    val subscriberId: String,
    val planId: String
)

data class ChangeSubscriptionPlanDto(
    val newPlanId: String
)

data class PlanChangePaymentDto(
    val newPlanId: String
)
