package com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.services

import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.ChangeSubscriptionPlanDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.EntitlementSetDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.PaymentInitiationDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.PlanDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.RequestSubscriptionDto
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.remote.dto.SubscriptionDto
import retrofit2.Response
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.Path

interface SubscriptionService {

    @GET("subscriptions/plans")
    suspend fun getPlans(): Response<List<PlanDto>>

    @GET("subscriptions/subscriber/{subscriberId}/status")
    suspend fun getCurrentSubscription(
        @Path("subscriberId") subscriberId: String
    ): Response<SubscriptionDto>

    @GET("subscriptions/subscriber/{subscriberId}/entitlements")
    suspend fun getEntitlements(
        @Path("subscriberId") subscriberId: String
    ): Response<EntitlementSetDto>

    @POST("subscriptions")
    suspend fun requestSubscription(
        @Body body: RequestSubscriptionDto
    ): Response<SubscriptionDto>

    @POST("subscriptions/{subscriptionId}/payment")
    suspend fun initiateActivationPayment(
        @Path("subscriptionId") subscriptionId: String
    ): Response<PaymentInitiationDto>

    @POST("subscriptions/{subscriptionId}/renewal/payment")
    suspend fun initiateRenewalPayment(
        @Path("subscriptionId") subscriptionId: String
    ): Response<PaymentInitiationDto>

    @PATCH("subscriptions/{subscriptionId}/plan")
    suspend fun changePlan(
        @Path("subscriptionId") subscriptionId: String,
        @Body body: ChangeSubscriptionPlanDto
    ): Response<SubscriptionDto>

    @POST("subscriptions/{subscriptionId}/cancellation")
    suspend fun requestCancellation(
        @Path("subscriptionId") subscriptionId: String
    ): Response<SubscriptionDto>
}
