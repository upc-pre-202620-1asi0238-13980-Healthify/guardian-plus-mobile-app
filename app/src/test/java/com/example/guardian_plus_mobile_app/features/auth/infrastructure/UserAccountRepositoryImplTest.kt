package com.example.guardian_plus_mobile_app.features.auth.infrastructure

import com.example.guardian_plus_mobile_app.features.auth.domain.UserAccountNotFoundException
import com.example.guardian_plus_mobile_app.features.auth.infrastructure.remote.dto.EmailAvailabilityDto
import com.example.guardian_plus_mobile_app.features.auth.infrastructure.remote.dto.UserAccountDto
import com.example.guardian_plus_mobile_app.features.auth.infrastructure.remote.services.UserAccountService
import com.example.guardian_plus_mobile_app.features.auth.infrastructure.repositories.UserAccountRepositoryImpl
import kotlinx.coroutines.runBlocking
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.Response

class UserAccountRepositoryImplTest {

    /** Answers /user-accounts/me with [status] and the platform's error body. */
    private class FakeUserAccountService(private val status: Int) : UserAccountService {
        override suspend fun getCurrentUserAccount(): Response<UserAccountDto> = Response.error(
            status,
            """{"code":"USERACCOUNT_NOT_FOUND","message":"Cuenta de usuario no encontrada"}""".toResponseBody()
        )

        override suspend fun getUserAccount(userAccountId: String): Response<UserAccountDto> = error("unused")
        override suspend fun getEmailAvailability(email: String): Response<EmailAvailabilityDto> = error("unused")
    }

    @Test
    fun `an account that no longer exists is told apart`() = runBlocking {
        val failure = UserAccountRepositoryImpl(FakeUserAccountService(404)).getCurrentUserAccount().exceptionOrNull()

        assertTrue(failure is UserAccountNotFoundException)
        assertEquals("Cuenta de usuario no encontrada", failure?.message)
    }

    @Test
    fun `any other failure stays as it is`() = runBlocking {
        val failure = UserAccountRepositoryImpl(FakeUserAccountService(500)).getCurrentUserAccount().exceptionOrNull()

        assertFalse(failure is UserAccountNotFoundException)
    }
}
