package com.example.guardian_plus_mobile_app.features.subscriptions.domain.model

import java.math.BigDecimal

data class Plan(
    val id: String,
    val name: String,
    val price: BigDecimal,
    val currency: String,
    val billingCycle: String,
    val active: Boolean,
    val requiresPayment: Boolean,
    val entitlementCodes: Set<String>
)
