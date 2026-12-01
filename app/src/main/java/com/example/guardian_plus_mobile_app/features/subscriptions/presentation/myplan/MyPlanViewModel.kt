package com.example.guardian_plus_mobile_app.features.subscriptions.presentation.myplan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.guardian_plus_mobile_app.features.auth.application.GetCurrentSessionUseCase
import com.example.guardian_plus_mobile_app.features.subscriptions.application.EntitlementStore
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Entitlement
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PaymentInitiation
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Plan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanAction
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.confirmsPayment
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.planActionFor
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.upgradeAmount
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.repositories.SubscriptionRepository
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.payments.StripeConfiguration
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@HiltViewModel
class MyPlanViewModel @Inject constructor(
    private val subscriptionRepository: SubscriptionRepository,
    private val getCurrentSessionUseCase: GetCurrentSessionUseCase,
    private val stripeConfiguration: StripeConfiguration,
    private val entitlementStore: EntitlementStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MyPlanUiState(
            isLoading = true
        )
    )

    val uiState: StateFlow<MyPlanUiState> =
        _uiState.asStateFlow()

    private var subscriberId: String? = null
    private var subscription: Subscription? = null
    private var plans: List<Plan> = emptyList()
    private var entitlements: List<Entitlement> = emptyList()

    /** Plan and previous period end the platform must reflect once Stripe confirms the payment. */
    private var pendingConfirmation: Pair<String, String?>? = null

    init {
        loadSubscription()
    }

    fun loadSubscription() {
        val session = getCurrentSessionUseCase()

        if (session == null) {
            _uiState.value = MyPlanUiState(
                isLoading = false,
                errorMessage = "No se encontró una sesión activa."
            )
            return
        }

        subscriberId = session.userAccountId

        viewModelScope.launch {
            _uiState.value = MyPlanUiState(
                isLoading = true
            )

            refresh()
                .onSuccess {
                    _uiState.update {
                        it.copy(isLoading = false)
                    }
                }
                .onFailure { error ->
                    _uiState.value = MyPlanUiState(
                        isLoading = false,
                        errorMessage =
                            error.message
                                ?: "No se pudo cargar la suscripción."
                    )
                }
        }
    }

    fun selectPlan(planId: String) {
        val owner = subscriberId ?: return
        val plan = plans.firstOrNull { it.id == planId } ?: return
        val action = planActionFor(subscription, plan, currentPlan()) ?: return

        if (isBusy()) return

        // A downgrade is only scheduled, so it charges nothing
        if (plan.requiresPayment && action != PlanAction.DOWNGRADE && !stripeConfiguration.isConfigured) {
            showError(STRIPE_NOT_CONFIGURED)
            return
        }

        viewModelScope.launch {
            startProcessing()

            when (action) {
                PlanAction.SUBSCRIBE ->
                    subscriptionRepository
                        .requestSubscription(owner, plan.id)
                        .onSuccess { requested ->
                            if (plan.requiresPayment) {
                                startPayment(
                                    payment = subscriptionRepository.initiateActivationPayment(requested.id),
                                    planId = plan.id,
                                    previousPeriodEnd = null
                                )
                            } else {
                                finishWithRefresh("Tu plan ahora es ${plan.name}.")
                            }
                        }
                        .onFailure { showError(it.message ?: "No se pudo solicitar el plan.") }

                PlanAction.PAY_PENDING -> {
                    val pending = subscription ?: return@launch

                    startPayment(
                        payment = subscriptionRepository.initiateActivationPayment(pending.id),
                        planId = plan.id,
                        previousPeriodEnd = null
                    )
                }

                PlanAction.UPGRADE -> {
                    val active = subscription ?: return@launch

                    // Confirmed once the platform shows the subscription on the new plan
                    startPayment(
                        payment = subscriptionRepository.initiatePlanChangePayment(active.id, plan.id),
                        planId = plan.id,
                        previousPeriodEnd = null
                    )
                }

                PlanAction.DOWNGRADE -> {
                    val active = subscription ?: return@launch
                    val keptPlan = planName()

                    subscriptionRepository
                        .changePlan(active.id, plan.id)
                        .onSuccess {
                            finishWithRefresh(
                                "Listo: seguirás con $keptPlan hasta el ${active.currentPeriodEnd.toDateLabel()} " +
                                    "y luego pasarás a ${plan.name}."
                            )
                        }
                        .onFailure { showError(it.message ?: "No se pudo programar el cambio de plan.") }
                }
            }
        }
    }

    /** Drops the scheduled downgrade, so the current plan continues. */
    fun keepCurrentPlan() {
        val active = subscription ?: return

        if (!active.hasScheduledPlanChange || isBusy()) return

        viewModelScope.launch {
            startProcessing()

            subscriptionRepository
                .cancelScheduledPlanChange(active.id)
                .onSuccess { finishWithRefresh("Mantendrás tu plan ${planName()}.") }
                .onFailure { showError(it.message ?: "No se pudo mantener tu plan actual.") }
        }
    }

    fun renew() {
        val active = subscription ?: return

        if (!_uiState.value.canRenew || isBusy()) return

        if (!stripeConfiguration.isConfigured) {
            showError(STRIPE_NOT_CONFIGURED)
            return
        }

        viewModelScope.launch {
            startProcessing()

            startPayment(
                payment = subscriptionRepository.initiateRenewalPayment(active.id),
                planId = active.planId,
                previousPeriodEnd = active.currentPeriodEnd
            )
        }
    }

    /** The screen took the request and opened the PaymentSheet. */
    fun onPaymentSheetPresented() {
        _uiState.update {
            it.copy(paymentRequest = null)
        }
    }

    fun onPaymentSheetResult(outcome: PaymentSheetOutcome) {
        when (outcome) {
            PaymentSheetOutcome.Completed ->
                awaitConfirmation()

            PaymentSheetOutcome.Canceled ->
                viewModelScope.launch {
                    val expected = pendingConfirmation

                    refresh()

                    // The sheet can close after a successful payment (e.g. 3DS finished in the background)
                    if (
                        expected != null &&
                        subscription.confirmsPayment(expected.first, expected.second)
                    ) {
                        finish("Pago confirmado. Tu plan ${planName()} está activo.")
                    } else {
                        finish("Pago cancelado. No se realizó ningún cobro.")
                    }
                }

            is PaymentSheetOutcome.Failed ->
                showError(outcome.message ?: "El pago no se pudo completar.")
        }
    }

    fun requestCancellation() {
        val subscriptionId =
            subscription?.id ?: return

        if (isBusy()) {
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isCancelling = true,
                    actionMessage = null,
                    actionError = null
                )
            }

            subscriptionRepository
                .requestCancellation(subscriptionId)
                .onSuccess { cancelled ->

                    refresh()
                    entitlementStore.refresh()

                    _uiState.update {
                        it.copy(
                            isCancelling = false,
                            actionMessage =
                                when (
                                    cancelled.status
                                ) {
                                    "CANCELLATION_SCHEDULED" ->
                                        "La cancelación quedó programada para el final del periodo actual."

                                    "CANCELLED" ->
                                        "La suscripción fue cancelada correctamente."

                                    else ->
                                        "La suscripción fue actualizada correctamente."
                                }
                        )
                    }
                }
                .onFailure { error ->

                    _uiState.update {
                        it.copy(
                            isCancelling = false,
                            actionError =
                                error.message
                                    ?: "No se pudo cancelar la suscripción."
                        )
                    }
                }
        }
    }

    private suspend fun startPayment(
        payment: Result<PaymentInitiation>,
        planId: String,
        previousPeriodEnd: String?
    ) {
        payment
            .onSuccess { initiation ->
                pendingConfirmation = planId to previousPeriodEnd

                when {
                    initiation.canPresentPaymentSheet ->
                        _uiState.update {
                            it.copy(
                                paymentRequest =
                                    PaymentSheetRequest(initiation.clientSecret!!)
                            )
                        }

                    // Already paid on a previous attempt: only the platform's confirmation is missing
                    initiation.status == "CONFIRMED" ->
                        awaitConfirmation()

                    else -> {
                        pendingConfirmation = null
                        showError("No se pudo iniciar el pago.")
                    }
                }
            }
            .onFailure {
                refresh()
                showError(it.message ?: "No se pudo iniciar el pago.")
            }
    }

    /**
     * Stripe only says the customer paid; the plan changes when the platform receives the webhook.
     * Polls the subscription until it reflects the payment, for about 16 seconds.
     */
    private fun awaitConfirmation() {
        val (planId, previousPeriodEnd) =
            pendingConfirmation ?: return

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isAwaitingConfirmation = true,
                    actionMessage = "Confirmando tu pago...",
                    actionError = null
                )
            }

            repeat(CONFIRMATION_ATTEMPTS) { attempt ->
                refresh()

                if (subscription.confirmsPayment(planId, previousPeriodEnd)) {
                    finish("Pago confirmado. Tu plan ${planName()} está activo.")
                    return@launch
                }

                if (attempt < CONFIRMATION_ATTEMPTS - 1) {
                    delay(CONFIRMATION_INTERVAL_MILLIS)
                }
            }

            finish("Recibimos tu pago. Tu plan se activará en unos segundos; vuelve a abrir esta pantalla.")
        }
    }

    private suspend fun refresh(): Result<Unit> {
        val owner = subscriberId
            ?: return Result.failure(Exception("No se encontró una sesión activa."))

        val loadedPlans =
            subscriptionRepository.findPlans()
                .getOrElse { return Result.failure(it) }

        val current =
            subscriptionRepository.findCurrentSubscription(owner)
                .getOrElse { return Result.failure(it) }

        plans = loadedPlans
        subscription = current
        entitlements =
            if (current == null) {
                emptyList()
            } else {
                subscriptionRepository
                    .findEntitlements(owner)
                    .getOrDefault(emptyList())
            }

        render()

        return Result.success(Unit)
    }

    private fun currentPlan(): Plan? = plans.firstOrNull { it.id == subscription?.planId }

    private fun render() {
        val current = subscription
        val currentPlan = currentPlan()
        val scheduledPlan = plans.firstOrNull { it.id == current?.scheduledPlanId }

        _uiState.update { state ->
            state.copy(
                subscriptionId = current?.id,
                planName = currentPlan?.name ?: "Guardian+",
                statusLabel =
                    current?.status?.toStatusLabel() ?: "",
                description =
                    "Protección y seguimiento para el círculo de cuidado",
                benefits =
                    entitlements.map { entitlement ->
                        entitlement.name.ifBlank {
                            entitlement.description
                        }
                    },
                billingCycle =
                    current?.inferBillingCycle() ?: "",
                automaticRenewal =
                    current?.isActive == true &&
                            !current.cancelAtPeriodEnd,
                hasSubscription = current != null,
                plans =
                    plans
                        .filter { it.active }
                        .map { plan ->
                            val action = planActionFor(current, plan, currentPlan)

                            PlanOptionUi(
                                id = plan.id,
                                name = plan.name,
                                priceLabel = plan.toPriceLabel(),
                                isCurrent = plan.id == current?.planId,
                                actionLabel = action?.toLabel(plan),
                                note =
                                    when (action) {
                                        PlanAction.UPGRADE ->
                                            upgradeAmount(current, currentPlan, plan)?.let { amount ->
                                                if (currentPlan?.requiresPayment == true) {
                                                    "Pagas hoy ${amount.toMoneyLabel(plan.currency)}: la diferencia " +
                                                        "hasta el ${current?.currentPeriodEnd.toDateLabel()}, " +
                                                        "cuando renuevas como siempre."
                                                } else {
                                                    "Pagas hoy ${amount.toMoneyLabel(plan.currency)} y tu nuevo " +
                                                        "periodo empieza hoy."
                                                }
                                            }

                                        PlanAction.DOWNGRADE ->
                                            "Se aplica el ${current?.currentPeriodEnd.toDateLabel()}; hasta " +
                                                "entonces mantienes lo que ya pagaste."

                                        else ->
                                            if (plan.id == current?.scheduledPlanId) "Cambio programado" else null
                                    }
                            )
                        },
                canRenew =
                    current?.canRequestRenewal == true &&
                            currentPlan?.requiresPayment == true,
                canCancel =
                    current?.isPending == true ||
                            (current?.isActive == true && !current.cancelAtPeriodEnd),
                scheduledChangeNotice =
                    scheduledPlan?.let {
                        "Tu plan cambiará a ${it.name} el ${current?.currentPeriodEnd.toDateLabel()}."
                    },
                canKeepCurrentPlan = current?.hasScheduledPlanChange == true
            )
        }
    }

    private fun isBusy(): Boolean =
        _uiState.value.let {
            it.isLoading || it.isProcessing || it.isCancelling || it.isAwaitingConfirmation
        }

    private fun startProcessing() {
        _uiState.update {
            it.copy(
                isProcessing = true,
                actionMessage = null,
                actionError = null
            )
        }
    }

    private suspend fun finishWithRefresh(message: String) {
        refresh()
        finish(message)
    }

    private fun finish(message: String) {
        pendingConfirmation = null
        // A payment or a plan change may have unlocked (or locked) features in the rest of the app
        entitlementStore.refresh()

        _uiState.update {
            it.copy(
                isProcessing = false,
                isAwaitingConfirmation = false,
                paymentRequest = null,
                actionMessage = message,
                actionError = null
            )
        }
    }

    private fun showError(message: String) {
        pendingConfirmation = null

        _uiState.update {
            it.copy(
                isProcessing = false,
                isAwaitingConfirmation = false,
                paymentRequest = null,
                actionMessage = null,
                actionError = message
            )
        }
    }

    private fun planName(): String =
        plans.firstOrNull { it.id == subscription?.planId }?.name ?: "Guardian+"

    private fun PlanAction.toLabel(plan: Plan): String =
        when (this) {
            PlanAction.SUBSCRIBE ->
                if (plan.requiresPayment) "Suscribirme" else "Elegir plan gratuito"

            PlanAction.PAY_PENDING ->
                "Completar pago"

            PlanAction.UPGRADE ->
                "Mejorar"

            PlanAction.DOWNGRADE ->
                "Cambiar al vencer"
        }

    private fun BigDecimal.toMoneyLabel(currency: String): String =
        "${if (currency == "PEN") "S/" else currency} ${setScale(2, RoundingMode.HALF_UP).toPlainString()}"

    private fun String?.toDateLabel(): String =
        this?.let {
            runCatching {
                DATE_FORMAT.format(Instant.parse(it).atZone(ZoneId.systemDefault()))
            }.getOrNull()
        } ?: "fin del periodo"

    private fun Plan.toPriceLabel(): String {
        if (!requiresPayment) return "Gratis"

        val symbol = if (currency == "PEN") "S/" else currency
        val amount = price.setScale(2, RoundingMode.HALF_UP).toPlainString()
        val period =
            when (billingCycle) {
                "MONTHLY" -> " / mes"
                "ANNUAL" -> " / año"
                else -> ""
            }

        return "$symbol $amount$period"
    }

    private fun String.toStatusLabel(): String =
        when (this) {
            "ACTIVE" ->
                "Activo"

            "CANCELLATION_SCHEDULED" ->
                "Cancelación programada"

            "PENDING" ->
                "Pendiente"

            "CANCELLED" ->
                "Cancelado"

            "EXPIRED" ->
                "Expirado"

            else ->
                this
        }

    private fun Subscription.inferBillingCycle(): String {
        val start = currentPeriodStart
        val end = currentPeriodEnd

        if (
            start.isNullOrBlank() ||
            end.isNullOrBlank()
        ) {
            return "—"
        }

        return runCatching {

            val days =
                Duration.between(
                    Instant.parse(start),
                    Instant.parse(end)
                ).toDays()

            when {
                days in 27..32 ->
                    "Mensual"

                days in 360..370 ->
                    "Anual"

                else ->
                    "—"
            }

        }.getOrDefault("—")
    }

    private companion object {
        val DATE_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy")
        const val CONFIRMATION_ATTEMPTS = 8
        const val CONFIRMATION_INTERVAL_MILLIS = 2_000L
        const val STRIPE_NOT_CONFIGURED =
            "Los pagos no están configurados en esta app (falta stripe.publishable.key en local.properties)."
    }
}
