package com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote

import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Entitlement
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PaymentInitiation
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Plan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.EntitlementDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.PaymentInitiationDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.PlanDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.SubscriptionDto

fun SubscriptionDto.toDomain() = Subscription(
    id = id,
    subscriberId = subscriberId,
    planId = planId,
    status = status,
    currentPeriodStart = currentPeriodStart,
    currentPeriodEnd = currentPeriodEnd,
    cancelAtPeriodEnd = cancelAtPeriodEnd,
    scheduledPlanId = scheduledPlanId
)

fun EntitlementDto.toDomain() = Entitlement(
    code = code,
    name = name,
    description = description
)

fun PlanDto.toDomain() = Plan(
    id = id,
    name = name,
    price = price,
    currency = currency,
    billingCycle = billingCycle,
    active = active,
    requiresPayment = requiresPayment,
    entitlementCodes = entitlementCodes.orEmpty().toSet()
)

fun PaymentInitiationDto.toDomain() = PaymentInitiation(
    provider = provider,
    externalReference = externalReference,
    status = status,
    clientSecret = clientSecret
)
