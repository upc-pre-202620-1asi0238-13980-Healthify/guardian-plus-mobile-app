package com.example.guardian_plus_mobile_app.features.subscriptions.presentation.myplan

import android.content.Context
import com.example.guardian_plus_mobile_app.R
import dagger.hilt.android.qualifiers.ApplicationContext
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.guardian_plus_mobile_app.features.auth.application.GetCurrentSessionUseCase
import com.example.guardian_plus_mobile_app.features.subscriptions.application.EntitlementStore
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Entitlement
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PaymentInitiation
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PendingPaymentConfirmation
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Plan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanAction
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.Subscription
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.planActionFor
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.upgradeAmount
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.repositories.SubscriptionRepository
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.local.PendingPaymentStore
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.payments.StripeConfiguration
import dagger.hilt.android.lifecycle.HiltViewModel
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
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
    private val entitlementStore: EntitlementStore,
    private val pendingPaymentStore: PendingPaymentStore,
    @ApplicationContext private val appContext: Context
) : ViewModel() {

    private val _uiState = MutableStateFlow(
        MyPlanUiState(isLoading = true)
    )

    val uiState: StateFlow<MyPlanUiState> =
        _uiState.asStateFlow()

    private var subscriberId: String? = null
    private var subscription: Subscription? = null
    private var plans: List<Plan> = emptyList()
    private var entitlements: List<Entitlement> = emptyList()

    private var pendingConfirmation:
            PendingPaymentConfirmation? = null

    private var paymentBaseline: Subscription? = null

    private var operationRunning = false
    private var sheetInFlight = false

    init {
        loadSubscription()
    }

    fun loadSubscription() {
        if (operationRunning || sheetInFlight) return

        val owner = getCurrentSessionUseCase()
            ?.userAccountId

        if (owner == null) {
            _uiState.value = MyPlanUiState(
                errorMessage = localized(R.string.gp_sub_session_unavailable)
            )
            return
        }

        if (subscriberId != owner) {
            subscriberId = owner
            subscription = null
            plans = emptyList()
            entitlements = emptyList()
            pendingConfirmation = null
            paymentBaseline = null
            _uiState.value = MyPlanUiState()
        }

        operationRunning = true

        _uiState.update {
            it.copy(
                isLoading = true,
                errorMessage = null,
                actionError = null,
                actionMessage = null
            )
        }

        viewModelScope.launch {
            try {
                requireOwner(owner)

                pendingConfirmation =
                    pendingConfirmation
                        ?: pendingPaymentStore.read(owner)

                refresh()

                if (!resolveConfirmation()) {
                    if (pendingConfirmation != null) {
                        showAwaitingConfirmation()
                    }
                }

                entitlementStore.refresh()

            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        errorMessage = localized(R.string.gp_sub_load_error),
                        isAwaitingConfirmation =
                            pendingConfirmation != null
                    )
                }
            } finally {
                operationRunning = false

                _uiState.update {
                    it.copy(isLoading = false)
                }
            }
        }
    }

    fun selectPlan(planId: String) {
        if (!canMutate()) return

        val owner = subscriberId ?: return

        val plan = plans.firstOrNull {
            it.id == planId
        } ?: return

        val selectedAction =
            allowedAction(subscription, plan) ?: return

        if (
            selectedAction != PlanAction.DOWNGRADE &&
            plan.requiresPayment &&
            !paymentsConfigured()
        ) {
            showError(localized(R.string.gp_sub_payments_unavailable))
            return
        }

        val previous = subscription

        runAction {
            refresh()

            if (subscription != previous) {
                showMessage(localized(R.string.gp_sub_state_changed))
                return@runAction
            }

            val freshPlan = plans.firstOrNull {
                it.id == planId
            } ?: error("Plan unavailable")

            val action = allowedAction(
                subscription,
                freshPlan
            ) ?: error("Plan action unavailable")

            if (
                action != selectedAction ||
                freshPlan.price.compareTo(plan.price) != 0 ||
                freshPlan.currency != plan.currency ||
                freshPlan.requiresPayment != plan.requiresPayment ||
                freshPlan.billingCycle != plan.billingCycle
            ) {
                showMessage(
                    localized(R.string.gp_sub_state_changed)
                )
                return@runAction
            }

            if (
                action != PlanAction.DOWNGRADE &&
                freshPlan.requiresPayment &&
                !paymentsConfigured()
            ) {
                showError(
                    localized(R.string.gp_sub_payments_unavailable)
                )
                return@runAction
            }

            requireOwner(owner)

            when (action) {
                PlanAction.SUBSCRIBE -> {
                    val requested =
                        subscriptionRepository
                            .requestSubscription(
                                owner,
                                freshPlan.id
                            )
                            .getOrThrow()

                    requireOwner(owner)

                    check(
                        requested.subscriberId == owner &&
                                requested.planId == freshPlan.id
                    )

                    if (
                        freshPlan.requiresPayment &&
                        requested.isPending
                    ) {
                        val payment =
                            subscriptionRepository
                                .initiateActivationPayment(
                                    requested.id
                                )
                                .getOrThrow()

                        startPayment(
                            payment = payment,
                            target = requested,
                            plan = freshPlan,
                            previousPeriodEnd = null
                        )
                    } else {
                        verifyPlanChange(
                            requested.id,
                            freshPlan
                        )
                    }
                }

                PlanAction.PAY_PENDING -> {
                    val pending = subscription
                        ?: error("Subscription unavailable")

                    check(pending.subscriberId == owner)

                    val payment =
                        subscriptionRepository
                            .initiateActivationPayment(
                                pending.id
                            )
                            .getOrThrow()

                    startPayment(
                        payment = payment,
                        target = pending,
                        plan = freshPlan,
                        previousPeriodEnd = null
                    )
                }

                PlanAction.UPGRADE -> {
                    val active = subscription
                        ?: error("Subscription unavailable")

                    check(active.isActive)
                    requireOwner(active.subscriberId)

                    val payment =
                        subscriptionRepository
                            .initiatePlanChangePayment(
                                active.id,
                                freshPlan.id
                            )
                            .getOrThrow()

                    startPayment(
                        payment = payment,
                        target = active,
                        plan = freshPlan,
                        previousPeriodEnd = null,
                        isUpgrade = true
                    )
                }

                PlanAction.DOWNGRADE -> {
                    val active = subscription
                        ?: error("Subscription unavailable")

                    check(active.isActive)
                    requireOwner(active.subscriberId)

                    val keptPlan = planName()

                    subscriptionRepository
                        .changePlan(
                            active.id,
                            freshPlan.id
                        )
                        .getOrThrow()

                    refresh()

                    val updated = subscription
                        ?: error("Subscription unavailable")

                    requireOwner(updated.subscriberId)

                    check(updated.id == active.id)

                    if (
                        updated.isActive &&
                        updated.planId == freshPlan.id
                    ) {
                        verifyPlanChange(
                            updated.id,
                            freshPlan
                        )
                    } else {
                        check(
                            updated.planId == active.planId &&
                            updated.scheduledPlanId == freshPlan.id
                        )

                        entitlementStore.refresh()

                        showMessage(
                            localized(
                                R.string.gp_sub_downgrade_scheduled,
                                keptPlan,
                                updated.currentPeriodEnd.toDateLabel(),
                                freshPlan.name
                            )
                        )
                    }
                }
            }
        }
    }

    fun keepCurrentPlan() {
        if (!canMutate()) return

        val previous = subscription ?: return

        if (!previous.hasScheduledPlanChange) return

        runAction {
            refresh()

            if (subscription != previous) {
                showMessage(
                    localized(R.string.gp_sub_state_changed)
                )
                return@runAction
            }

            val active = subscription
                ?: error("Subscription unavailable")

            requireOwner(active.subscriberId)

            check(active.hasScheduledPlanChange)

            subscriptionRepository
                .cancelScheduledPlanChange(active.id)
                .getOrThrow()

            refresh()

            val updated = subscription
                ?: error("Subscription unavailable")

            requireOwner(updated.subscriberId)

            check(
                updated.id == active.id &&
                updated.planId == active.planId &&
                !updated.hasScheduledPlanChange
            )

            entitlementStore.refresh()

            showMessage(
                localized(
                    R.string.gp_sub_keep_current_success,
                    planName()
                )
            )
        }
    }

    fun renew() {
        if (!canMutate() || !_uiState.value.canRenew) {
            return
        }

        val previous = subscription ?: return

        if (!paymentsConfigured()) {
            showError(localized(R.string.gp_sub_payments_unavailable))
            return
        }

        runAction {
            refresh()

            if (subscription != previous) {
                showMessage(localized(R.string.gp_sub_state_changed))
                return@runAction
            }

            val active = subscription
                ?: error("Subscription unavailable")

            val plan = plans.firstOrNull {
                it.id == active.planId
            } ?: error("Plan unavailable")

            check(active.canRequestRenewal)
            check(plan.requiresPayment)

            val previousEnd =
                active.currentPeriodEnd
                    ?: error("Invalid billing period")

            Instant.parse(previousEnd)

            requireOwner(active.subscriberId)

            val payment =
                subscriptionRepository
                    .initiateRenewalPayment(active.id)
                    .getOrThrow()

            startPayment(
                payment = payment,
                target = active,
                plan = plan,
                previousPeriodEnd = previousEnd
            )
        }
    }

    fun onPaymentSheetPresented() {
        _uiState.update {
            it.copy(paymentRequest = null)
        }
    }

    fun onPaymentSheetResult(
        outcome: PaymentSheetOutcome
    ) {
        if (!sheetInFlight) return

        sheetInFlight = false

        _uiState.update {
            it.copy(paymentRequest = null)
        }

        runAction {
            when (outcome) {
                PaymentSheetOutcome.Completed -> {
                    awaitConfirmation()
                }

                PaymentSheetOutcome.Canceled -> {
                    refresh()

                    if (resolveConfirmation()) {
                        return@runAction
                    }

                    val expected = pendingConfirmation
                    val before = paymentBaseline

                    val unchanged =
                        before != null &&
                                (
                                    subscription == before ||
                                    (
                                        expected?.isRenewal == false &&
                                        before.isPending &&
                                        subscription == null
                                    )
                                )

                    if (expected != null && unchanged) {
                        clearConfirmation()

                        showMessage(
                            localized(R.string.gp_sub_payment_cancelled)
                        )
                    } else {
                        awaitConfirmation()
                    }
                }

                is PaymentSheetOutcome.Failed -> {
                    // A failure may occur before the platform
                    // finishes processing the payment.
                    // Do not automatically initiate another one.
                    awaitConfirmation()
                }
            }
        }
    }

    fun requestCancellation() {
        if (!canMutate() || !_uiState.value.canCancel) {
            return
        }

        val previous = subscription ?: return

        runAction(cancelling = true) {
            refresh()

            if (subscription != previous) {
                showMessage(localized(R.string.gp_sub_state_changed))
                return@runAction
            }

            val current = subscription
                ?: error("Subscription unavailable")

            requireOwner(current.subscriberId)

            val cancelled =
                subscriptionRepository
                    .requestCancellation(current.id)
                    .getOrThrow()

            refresh()
            entitlementStore.refresh()

            val message = when {
                cancelled.status == "CANCELLATION_SCHEDULED" ||
                        cancelled.cancelAtPeriodEnd ->
                    localized(R.string.gp_sub_cancellation_pending)

                cancelled.status == "CANCELLED" ->
                    localized(R.string.gp_sub_cancellation_success)

                else ->
                    localized(R.string.gp_sub_subscription_updated)
            }

            showMessage(message)
        }
    }

    private suspend fun startPayment(
        payment: PaymentInitiation,
        target: Subscription,
        plan: Plan,
        previousPeriodEnd: String?,
        isUpgrade: Boolean = false
    ) {
        requireOwner(target.subscriberId)

        if (isUpgrade) {
            check(
                target.isActive &&
                target.planId != plan.id &&
                previousPeriodEnd == null
            )
        } else {
            check(target.planId == plan.id)
        }

        check(
            payment.canPresentPaymentSheet ||
                    payment.requiresConfirmation
        ) {
            "Payment unavailable"
        }

        val expected = PendingPaymentConfirmation(
            subscriberId = target.subscriberId,
            subscriptionId = target.id,
            planId = plan.id,
            previousPeriodEnd = previousPeriodEnd,
            entitlementCodes = plan.entitlementCodes
        )

        // Persist confirmation before presenting Stripe.
        pendingConfirmation = expected

        pendingPaymentStore.save(expected)

        requireOwner(target.subscriberId)

        paymentBaseline = target

        _uiState.update {
            it.copy(
                isAwaitingConfirmation = true,
                actionError = null
            )
        }

        if (payment.canPresentPaymentSheet) {
            sheetInFlight = true

            _uiState.update {
                it.copy(
                    paymentRequest = PaymentSheetRequest(
                        requireNotNull(payment.clientSecret)
                    )
                )
            }
        } else {
            awaitConfirmation()
        }
    }

    private suspend fun awaitConfirmation() {
        if (pendingConfirmation == null) {
            showError(localized(R.string.gp_sub_operation_error))
            return
        }

        showAwaitingConfirmation()

        repeat(CONFIRMATION_ATTEMPTS) { attempt ->
            try {
                refresh()

                if (resolveConfirmation()) {
                    return
                }

            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                // Keep the pending payment until the platform
                // can be reached again.
            }

            if (attempt < CONFIRMATION_ATTEMPTS - 1) {
                delay(CONFIRMATION_INTERVAL_MILLIS)
            }
        }

        // Keep the persisted record after polling times out.
        showAwaitingConfirmation()
    }

    private suspend fun resolveConfirmation(): Boolean {
        val expected =
            pendingConfirmation ?: return false

        requireOwner(expected.subscriberId)

        if (!expected.matches(subscription, entitlements)) {
            return false
        }

        clearConfirmation()

        entitlementStore.refresh()

        showMessage(
            localized(R.string.gp_sub_payment_confirmed, planName())
        )

        return true
    }

    private suspend fun clearConfirmation() {
        val expected = pendingConfirmation ?: return

        pendingPaymentStore.clear(expected)

        pendingConfirmation = null
        paymentBaseline = null

        _uiState.update {
            it.copy(
                isAwaitingConfirmation = false,
                paymentRequest = null
            )
        }
    }

    private suspend fun verifyPlanChange(
        expectedSubscriptionId: String,
        plan: Plan
    ) {
        refresh()

        val current = subscription
            ?: error("Subscription not confirmed")

        check(
            current.id == expectedSubscriptionId &&
                    current.planId == plan.id &&
                    current.isActive
        )

        val codes = entitlements
            .map { it.code }
            .toSet()

        check(codes.containsAll(plan.entitlementCodes))

        entitlementStore.refresh()

        showMessage(localized(R.string.gp_sub_plan_changed, plan.name))
    }

    private suspend fun refresh() {
        val owner = subscriberId
            ?: error("Session unavailable")

        requireOwner(owner)

        val loadedPlans =
            subscriptionRepository
                .findPlans()
                .getOrThrow()

        val current =
            subscriptionRepository
                .findCurrentSubscription(owner)
                .getOrThrow()

        check(
            current == null ||
                    current.subscriberId == owner
        )

        val loadedEntitlements =
            if (current == null) {
                emptyList()
            } else {
                subscriptionRepository
                    .findEntitlements(owner)
                    .getOrThrow()
            }

        requireOwner(owner)

        plans = loadedPlans

        subscription = current

        entitlements = loadedEntitlements

        render()
    }

    private fun render() {
        val current = subscription

        val currentPlan = plans.firstOrNull {
            it.id == current?.planId
        }

        val scheduledPlan = plans.firstOrNull {
            it.id == current?.scheduledPlanId
        }

        _uiState.update { state ->
            state.copy(
                subscriptionId = current?.id,

                planName =
                    currentPlan?.name ?: "",

                statusLabel =
                    current?.status?.toStatusLabel() ?: "",

                description =
                    localized(R.string.gp_sub_description),

                benefits = entitlements.map {
                    it.localizedName()
                },

                billingCycle =
                    currentPlan?.billingCycle
                        ?.toBillingCycleLabel() ?: "",

                automaticRenewal = false,

                hasSubscription = current != null,

                currentPeriodStart =
                    current?.currentPeriodStart,

                currentPeriodEnd =
                    current?.currentPeriodEnd,

                currentPriceLabel =
                    currentPlan?.toPriceLabel() ?: "",

                cancelAtPeriodEnd =
                    current?.cancelAtPeriodEnd == true ||
                            current?.status == "CANCELLATION_SCHEDULED",

                isPendingPayment =
                    current?.isPending == true,

                plans = plans
                    .filter { it.active }
                    .sortedBy { it.price }
                    .map { plan ->
                        val action = allowedAction(current, plan)

                        PlanOptionUi(
                            id = plan.id,
                            name = plan.name,
                            priceLabel = plan.toPriceLabel(),
                            isCurrent =
                                plan.id == current?.planId,
                            actionLabel = action?.toLabel(plan),
                            entitlementCodes =
                                plan.entitlementCodes,
                            requiresPayment =
                                plan.requiresPayment,
                            action = action,
                            note = planChangeNote(
                                current,
                                currentPlan,
                                plan,
                                action
                            )
                        )
                    },

                canRenew =
                    current?.canRequestRenewal == true &&
                            currentPlan?.requiresPayment == true,

                canCancel =
                    current?.isPending == true ||
                            (
                                current?.isActive == true &&
                                !current.cancelAtPeriodEnd
                            ),

                scheduledChangeNotice =
                    scheduledPlan?.let {
                        localized(
                            R.string.gp_sub_scheduled_change_notice,
                            it.name,
                            current?.currentPeriodEnd.toDateLabel()
                        )
                    },

                canKeepCurrentPlan =
                    current?.hasScheduledPlanChange == true
            )
        }
    }

    private fun allowedAction(
        current: Subscription?,
        plan: Plan
    ): PlanAction? {
        // Match Flutter: while an activation is pending,
        // another plan cannot be selected.
        if (
            current?.isPending == true &&
            current.planId != plan.id
        ) {
            return null
        }

        return planActionFor(current, plan, plans.firstOrNull { it.id == current?.planId })
    }

    private fun canMutate(): Boolean =
        !operationRunning &&
                !sheetInFlight &&
                pendingConfirmation == null &&
                _uiState.value.canMutate

    private fun runAction(
        cancelling: Boolean = false,
        operation: suspend () -> Unit
    ) {
        if (operationRunning) return

        operationRunning = true

        _uiState.update {
            it.copy(
                isProcessing = !cancelling,
                isCancelling = cancelling,
                actionMessage = null,
                actionError = null
            )
        }

        viewModelScope.launch {
            try {
                operation()

            } catch (error: CancellationException) {
                throw error

            } catch (_: Exception) {
                if (pendingConfirmation != null) {
                    showAwaitingConfirmation()
                } else {
                    // Read-only recovery; never retry a payment POST.
                    try {
                        refresh()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // Preserve the last available information.
                    }

                    showError(localized(R.string.gp_sub_operation_error))
                }

            } finally {
                operationRunning = false

                _uiState.update {
                    it.copy(
                        isProcessing = sheetInFlight,
                        isCancelling = false,
                        isAwaitingConfirmation =
                            pendingConfirmation != null
                    )
                }
            }
        }
    }

    private fun requireOwner(owner: String) {
        check(
            subscriberId == owner &&
                    getCurrentSessionUseCase()
                        ?.userAccountId == owner
        ) {
            "Session changed"
        }
    }

    private fun paymentsConfigured(): Boolean =
        stripeConfiguration.isConfigured &&
                stripeConfiguration.publishableKey
                    .startsWith("pk_test_")

    private fun showAwaitingConfirmation() {
        _uiState.update {
            it.copy(
                isAwaitingConfirmation = true,
                actionMessage = localized(R.string.gp_sub_awaiting_confirmation),
                actionError = null
            )
        }
    }

    private fun showMessage(message: String) {
        _uiState.update {
            it.copy(
                actionMessage = message,
                actionError = null
            )
        }
    }

    private fun showError(message: String) {
        _uiState.update {
            it.copy(
                actionMessage = null,
                actionError = message
            )
        }
    }

    private fun planName(): String =
        plans.firstOrNull {
            it.id == subscription?.planId
        }?.name ?: "Guardian+"

    private fun PlanAction.toLabel(plan: Plan): String =
        when (this) {
            PlanAction.SUBSCRIBE ->
                if (plan.requiresPayment) {
                    localized(R.string.gp_sub_subscribe)
                } else {
                    localized(R.string.gp_sub_choose_free)
                }

            PlanAction.PAY_PENDING ->
                localized(R.string.gp_sub_complete_payment)

            PlanAction.UPGRADE ->
                localized(R.string.gp_sub_upgrade)

            PlanAction.DOWNGRADE ->
                localized(R.string.gp_sub_downgrade)
        }

    private fun planChangeNote(
        current: Subscription?,
        currentPlan: Plan?,
        targetPlan: Plan,
        action: PlanAction?
    ): String? = when (action) {

        PlanAction.UPGRADE ->
            upgradeAmount(
                current,
                currentPlan,
                targetPlan
            )?.let { amount ->

                if (currentPlan?.requiresPayment == true) {
                    localized(
                        R.string.gp_sub_upgrade_paid_note,
                        amount.toMoneyLabel(targetPlan.currency),
                        current?.currentPeriodEnd.toDateLabel()
                    )
                } else {
                    localized(
                        R.string.gp_sub_upgrade_free_note,
                        amount.toMoneyLabel(targetPlan.currency)
                    )
                }
            }

        PlanAction.DOWNGRADE ->
            localized(
                R.string.gp_sub_downgrade_note,
                current?.currentPeriodEnd.toDateLabel()
            )

        else ->
            if (targetPlan.id == current?.scheduledPlanId) {
                localized(R.string.gp_sub_change_programmed)
            } else {
                null
            }
    }

    private fun BigDecimal.toMoneyLabel(
        currency: String
    ): String {
        val symbol =
            if (currency == "PEN") "S/" else currency

        val amount =
            setScale(2, RoundingMode.HALF_UP).toPlainString()

        return "$symbol $amount"
    }

    private fun String?.toDateLabel(): String {
        val value = this ?: return localized(
            R.string.gp_sub_period_end_fallback
        )

        return runCatching {
            DateTimeFormatter
                .ofLocalizedDate(FormatStyle.MEDIUM)
                .withZone(ZoneId.systemDefault())
                .format(Instant.parse(value))
        }.getOrElse {
            localized(R.string.gp_sub_period_end_fallback)
        }
    }

    private fun Plan.toPriceLabel(): String {
        if (!requiresPayment) return localized(R.string.gp_sub_free)

        val symbol =
            if (currency == "PEN") "S/" else currency

        val amount = price
            .setScale(2, RoundingMode.HALF_UP)
            .toPlainString()

        val period = when (billingCycle) {
            "MONTHLY" -> " " + localized(R.string.gp_sub_price_month)
            "ANNUAL" -> " " + localized(R.string.gp_sub_price_year)
            else -> ""
        }

        return "$symbol $amount$period"
    }

    private fun String.toBillingCycleLabel(): String =
        when (this) {
            "MONTHLY" -> localized(R.string.gp_sub_monthly)
            "ANNUAL" -> localized(R.string.gp_sub_annual)
            else -> "—"
        }

    private fun String.toStatusLabel(): String =
        when (this) {
            "ACTIVE" -> localized(R.string.gp_sub_active)
            "CANCELLATION_SCHEDULED" ->
                localized(R.string.gp_sub_cancellation_scheduled)
            "PENDING" -> localized(R.string.gp_sub_pending)
            "CANCELLED" -> localized(R.string.gp_sub_cancelled)
            "EXPIRED" -> localized(R.string.gp_sub_expired)
            else -> localized(R.string.gp_sub_unavailable)
        }

    private fun localized(
        resourceId: Int,
        vararg args: Any
    ): String =
        appContext.getString(resourceId, *args)

    private fun Entitlement.localizedName(): String =
        when (code) {
            "EMERGENCY_ALERTS" ->
                localized(R.string.gp_sub_emergency_alerts)
            "BASIC_REMINDERS" ->
                localized(R.string.gp_sub_basic_reminders)
            "REAL_TIME_LOCATION" ->
                localized(R.string.gp_sub_real_time_location)
            "HEALTH_MONITORING" ->
                localized(R.string.gp_sub_health_monitoring)
            "GEOFENCING" ->
                localized(R.string.gp_sub_geofencing)
            "FALL_DETECTION" ->
                localized(R.string.gp_sub_fall_detection)
            "VITAL_SIGNS_HISTORY" ->
                localized(R.string.gp_sub_vital_signs_history)
            "LOCATION_HISTORY" ->
                localized(R.string.gp_sub_location_history)
            "TREATMENT_ADHERENCE" ->
                localized(R.string.gp_sub_treatment_adherence)
            "SLEEP_ACTIVITY_MONITORING" ->
                localized(R.string.gp_sub_sleep_activity_monitoring)
            else -> name.ifBlank { description }
        }

    private companion object {
        const val CONFIRMATION_ATTEMPTS = 8

        const val CONFIRMATION_INTERVAL_MILLIS = 2_000L






    }
}
