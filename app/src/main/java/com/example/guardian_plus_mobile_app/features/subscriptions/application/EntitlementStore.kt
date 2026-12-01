package com.example.guardian_plus_mobile_app.features.subscriptions.application

import com.example.guardian_plus_mobile_app.features.auth.application.GetCurrentSessionUseCase
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanEntitlements
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.repositories.SubscriptionRepository
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

sealed interface EntitlementState {
    data object Loading : EntitlementState

    data class Loaded(val codes: Set<String>) : EntitlementState

    /** The plan could not be read. Fails open: nothing is locked, so a network hiccup never hides a feature. */
    data object Unavailable : EntitlementState

    fun allows(code: String): Boolean = when (this) {
        is Loaded -> code in codes
        Unavailable -> true
        Loading -> false
    }
}

/** The features the signed-in account's plan includes, shared by every screen that gates on them. */
@Singleton
class EntitlementStore @Inject constructor(
    private val subscriptionRepository: SubscriptionRepository,
    private val getCurrentSession: GetCurrentSessionUseCase
) {
    // Lazy so the store can be built without a main looper (unit tests only call fetch)
    private val scope by lazy { CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate) }
    private val _state = MutableStateFlow<EntitlementState>(EntitlementState.Loading)
    val state: StateFlow<EntitlementState> = _state.asStateFlow()

    private var job: Job? = null
    private var loadedFor: String? = null

    /** Reads the plan again; the previous answer stays visible meanwhile when it belongs to the same account. */
    fun refresh() {
        val subscriberId = getCurrentSession()?.userAccountId
        job?.cancel()
        if (subscriberId == null) {
            loadedFor = null
            _state.value = EntitlementState.Unavailable
            return
        }
        if (subscriberId != loadedFor) _state.value = EntitlementState.Loading
        job = scope.launch {
            _state.value = fetch(subscriberId)
            loadedFor = subscriberId
        }
    }

    /** Forgets the plan of the account that signed out. */
    fun clear() {
        job?.cancel()
        loadedFor = null
        _state.value = EntitlementState.Loading
    }

    internal suspend fun fetch(subscriberId: String): EntitlementState {
        val subscription = subscriptionRepository.findCurrentSubscription(subscriberId)
            .getOrElse { return EntitlementState.Unavailable }
        // No subscription, or one whose payment never arrived (or that already ended): the free plan
        if (subscription == null || subscription.status !in PAID_STATUSES) {
            return EntitlementState.Loaded(PlanEntitlements.ESSENTIAL)
        }
        val entitlements = subscriptionRepository.findEntitlements(subscriberId)
            .getOrElse { return EntitlementState.Unavailable }
        return EntitlementState.Loaded(entitlements.map { it.code }.toSet() + PlanEntitlements.ESSENTIAL)
    }

    private companion object {
        val PAID_STATUSES = setOf("ACTIVE", "CANCELLATION_SCHEDULED")
    }
}
