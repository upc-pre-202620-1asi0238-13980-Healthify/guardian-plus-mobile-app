package com.example.guardian_plus_mobile_app.features.subscriptions.domain

import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PaymentInitiation
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PaymentInitiationTest {

    private fun payment(
        provider: String = "stripe",
        status: String = "PENDING",
        clientSecret: String? = "fake_client_secret"
    ) = PaymentInitiation(
        provider = provider,
        externalReference = "payment-01",
        status = status,
        clientSecret = clientSecret
    )

    @Test
    fun `pending stripe payment with secret opens payment sheet`() {
        val result = payment()

        assertTrue(result.isStripe)
        assertTrue(result.isPending)
        assertTrue(result.canPresentPaymentSheet)
        assertFalse(result.requiresConfirmation)
    }

    @Test
    fun `simulated payment cannot open stripe payment sheet`() {
        val result = payment(provider = "simulated")

        assertFalse(result.isStripe)
        assertFalse(result.canPresentPaymentSheet)
        assertFalse(result.requiresConfirmation)
    }

    @Test
    fun `pending payment without secret waits for confirmation`() {
        val result = payment(clientSecret = null)

        assertFalse(result.canPresentPaymentSheet)
        assertTrue(result.requiresConfirmation)
    }

    @Test
    fun `blank secret cannot open payment sheet`() {
        val result = payment(clientSecret = "   ")

        assertFalse(result.canPresentPaymentSheet)
        assertTrue(result.requiresConfirmation)
    }

    @Test
    fun `confirmed payment is verified without presenting payment sheet`() {
        val result = payment(status = "CONFIRMED")

        assertTrue(result.isConfirmed)
        assertFalse(result.canPresentPaymentSheet)
        assertTrue(result.requiresConfirmation)
    }

    @Test
    fun `failed payment cannot start confirmation or payment sheet`() {
        val result = payment(status = "FAILED")

        assertTrue(result.isFailed)
        assertFalse(result.canPresentPaymentSheet)
        assertFalse(result.requiresConfirmation)
    }

    @Test
    fun `provider and status comparisons ignore case`() {
        val result = payment(
            provider = "STRIPE",
            status = "pending"
        )

        assertTrue(result.isStripe)
        assertTrue(result.isPending)
        assertTrue(result.canPresentPaymentSheet)
    }
}
