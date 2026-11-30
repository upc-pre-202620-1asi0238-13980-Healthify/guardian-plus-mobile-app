package com.example.guardian_plus_mobile_app.features.auth.application

import com.example.guardian_plus_mobile_app.core.session.CareContextStore
import com.example.guardian_plus_mobile_app.features.auth.domain.repositories.SessionRepository
import com.example.guardian_plus_mobile_app.features.subscriptions.application.EntitlementStore
import javax.inject.Inject

/** Forgets the session, whom it cared for and its plan, so the next account starts clean. */
class LogoutUseCase @Inject constructor(
    private val sessionRepository: SessionRepository,
    private val careContextStore: CareContextStore,
    private val entitlementStore: EntitlementStore
) {
    operator fun invoke() {
        sessionRepository.clear()
        careContextStore.clear()
        entitlementStore.clear()
    }
}
