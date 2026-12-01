package com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.payments

import android.graphics.Color
import com.stripe.android.paymentsheet.PaymentSheet

/**
 * Guardian+ branding for Stripe PaymentSheet.
 *
 * Only affects the payment interface.
 */
object StripePaymentAppearance {

    fun create(): PaymentSheet.Appearance {

        val lightColors = PaymentSheet.Colors.Builder.light()
            .primary(color("#157760"))
            .surface(color("#F5F9F7"))
            .component(color("#FFFFFF"))
            .componentBorder(color("#CDDCD6"))
            .componentDivider(color("#DCE7E1"))
            .onComponent(color("#173B32"))
            .onSurface(color("#173B32"))
            .subtitle(color("#567069"))
            .placeholderText(color("#657A70"))
            .appBarIcon(color("#173B32"))
            .error(color("#BA1A1A"))
            .build()

        return PaymentSheet.Appearance.Builder()
            .colorsLight(lightColors)
            .build()
    }

    private fun color(hex: String): Int =
        Color.parseColor(hex)
}
