package com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.payments

import com.example.guardian_plus_mobile_app.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton

/** Publishable key from stripe.publishable.key in local.properties; payments stay off without it. */
@Singleton
class StripeConfiguration @Inject constructor() {

    val publishableKey: String = BuildConfig.STRIPE_PUBLISHABLE_KEY

    val isConfigured: Boolean
        get() = publishableKey.startsWith("pk_test_") ||
                publishableKey.startsWith("pk_live_")
}
