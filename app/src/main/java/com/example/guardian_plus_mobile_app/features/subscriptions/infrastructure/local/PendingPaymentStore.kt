
package com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.local

import android.content.Context
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PendingPaymentConfirmation
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Stores pending payment confirmations per subscriber.
 *
 * Payment credentials and Stripe client secrets are never persisted.
 */
@Singleton
class PendingPaymentStore @Inject constructor(
    @ApplicationContext context: Context
) {

    private val preferences = context.getSharedPreferences(
        PREFERENCES_NAME,
        Context.MODE_PRIVATE
    )

    suspend fun read(
        subscriberId: String
    ): PendingPaymentConfirmation? =
        withContext(Dispatchers.IO) {
            synchronized(preferences) {
                readInternal(subscriberId)
            }
        }

    suspend fun save(
        confirmation: PendingPaymentConfirmation
    ): Unit = withContext(Dispatchers.IO) {

        synchronized(preferences) {

            val existing = readInternal(
                confirmation.subscriberId
            )

            check(existing == null || existing == confirmation) {
                "A different payment confirmation is already pending."
            }

            val codes = JSONArray()

            confirmation.entitlementCodes
                .sorted()
                .forEach { codes.put(it) }

            val json = JSONObject().apply {
                put(
                    "subscriberId",
                    confirmation.subscriberId
                )

                put(
                    "subscriptionId",
                    confirmation.subscriptionId
                )

                put(
                    "planId",
                    confirmation.planId
                )

                put(
                    "previousPeriodEnd",
                    confirmation.previousPeriodEnd
                        ?: JSONObject.NULL
                )

                put("entitlementCodes", codes)
            }

            val saved = preferences.edit()
                .putString(
                    keyFor(confirmation.subscriberId),
                    json.toString()
                )
                .commit()

            check(saved) {
                "Unable to persist pending payment confirmation."
            }
        }
    }

    suspend fun clear(
        confirmation: PendingPaymentConfirmation
    ): Unit = withContext(Dispatchers.IO) {

        synchronized(preferences) {

            val existing = readInternal(
                confirmation.subscriberId
            )

            if (existing == confirmation) {

                val removed = preferences.edit()
                    .remove(
                        keyFor(confirmation.subscriberId)
                    )
                    .commit()

                check(removed) {
                    "Unable to clear pending payment confirmation."
                }
            }
        }
    }

    private fun readInternal(
        subscriberId: String
    ): PendingPaymentConfirmation? {

        val stored = preferences.getString(
            keyFor(subscriberId),
            null
        ) ?: return null

        val json = JSONObject(stored)

        val storedSubscriberId =
            json.getString("subscriberId")

        check(storedSubscriberId == subscriberId) {
            "Payment confirmation belongs to another subscriber."
        }

        val codes = json.getJSONArray(
            "entitlementCodes"
        )

        val entitlementCodes =
            (0 until codes.length())
                .map { codes.getString(it) }
                .toSet()

        return PendingPaymentConfirmation(
            subscriberId = storedSubscriberId,

            subscriptionId =
                json.getString("subscriptionId"),

            planId =
                json.getString("planId"),

            previousPeriodEnd =
                if (json.isNull("previousPeriodEnd")) {
                    null
                } else {
                    json.getString("previousPeriodEnd")
                },

            entitlementCodes = entitlementCodes
        )
    }

    private fun keyFor(subscriberId: String): String =
        "pending_confirmation.v1.$subscriberId"

    private companion object {
        const val PREFERENCES_NAME =
            "guardian_plus_subscription_payments"
    }
}
