package com.example.guardian_plus_mobile_app.features.auth.infrastructure.repositories

import com.example.guardian_plus_mobile_app.core.network.apiCall
import com.example.guardian_plus_mobile_app.features.auth.domain.UserAccountNotFoundException
import com.example.guardian_plus_mobile_app.features.auth.domain.model.aggregates.UserAccount
import com.example.guardian_plus_mobile_app.features.auth.domain.model.valueobjects.Email
import com.example.guardian_plus_mobile_app.features.auth.domain.repositories.UserAccountRepository
import com.example.guardian_plus_mobile_app.features.auth.infrastructure.remote.services.UserAccountService
import com.example.guardian_plus_mobile_app.features.auth.infrastructure.remote.toDomain
import javax.inject.Inject

class UserAccountRepositoryImpl @Inject constructor(
    private val service: UserAccountService
) : UserAccountRepository {

    // The token is still valid, but the account it names may be gone
    override suspend fun getCurrentUserAccount(): Result<UserAccount> = apiCall(
        { service.getCurrentUserAccount() },
        onError = { code, message -> if (code == HTTP_NOT_FOUND) UserAccountNotFoundException(message) else Exception(message) }
    ) { it.toDomain() }

    override suspend fun getUserAccount(userAccountId: String): Result<UserAccount> =
        apiCall({ service.getUserAccount(userAccountId) }) { it.toDomain() }

    override suspend fun isEmailAvailable(email: Email): Result<Boolean> =
        apiCall({ service.getEmailAvailability(email.value) }) { it.available }

    private companion object {
        const val HTTP_NOT_FOUND = 404
    }
}
