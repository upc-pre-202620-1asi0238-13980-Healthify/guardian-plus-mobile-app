package com.example.guardian_plus_mobile_app.features.subscriptions.domain.model

/** Entitlement codes the platform grants with each plan, and the cheapest plan that includes each one. */
object PlanEntitlements {
    const val EMERGENCY_ALERTS = "EMERGENCY_ALERTS"
    const val BASIC_REMINDERS = "BASIC_REMINDERS"

    const val REAL_TIME_LOCATION = "REAL_TIME_LOCATION"
    const val HEALTH_MONITORING = "HEALTH_MONITORING"
    const val GEOFENCING = "GEOFENCING"
    const val FALL_DETECTION = "FALL_DETECTION"

    const val VITAL_SIGNS_HISTORY = "VITAL_SIGNS_HISTORY"
    const val LOCATION_HISTORY = "LOCATION_HISTORY"
    const val TREATMENT_ADHERENCE = "TREATMENT_ADHERENCE"
    const val SLEEP_ACTIVITY_MONITORING = "SLEEP_ACTIVITY_MONITORING"

    /** What every account has, even without a subscription or while its payment is pending ("Esencial"). */
    val ESSENTIAL: Set<String> = setOf(EMERGENCY_ALERTS, BASIC_REMINDERS)

    private val CARE_PRO_ONLY: Set<String> =
        setOf(VITAL_SIGNS_HISTORY, LOCATION_HISTORY, TREATMENT_ADHERENCE, SLEEP_ACTIVITY_MONITORING)

    fun minimumPlan(code: String): MinimumPlan =
        if (code in CARE_PRO_ONLY) MinimumPlan.CARE_PRO else MinimumPlan.GUARDIAN_PLUS
}

enum class MinimumPlan { GUARDIAN_PLUS, CARE_PRO }
