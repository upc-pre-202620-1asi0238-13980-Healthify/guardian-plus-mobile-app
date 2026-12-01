package com.example.guardian_plus_mobile_app.features.subscriptions.presentation.myplan

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import com.example.guardian_plus_mobile_app.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.example.guardian_plus_mobile_app.BuildConfig
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanAction
import com.stripe.android.PaymentConfiguration
import com.stripe.android.paymentsheet.PaymentSheet
import com.stripe.android.paymentsheet.PaymentSheetResult
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import com.example.guardian_plus_mobile_app.features.subscriptions.infrastructure.payments.StripePaymentAppearance

@Suppress("UNUSED_PARAMETER")
@Composable
fun MyPlanScreen(
    modifier: Modifier = Modifier,
    onBackClick: () -> Unit,
    onManageSubscriptionClick: () -> Unit = {},
    viewModel: MyPlanViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    val context = LocalContext.current


val paymentSheet = remember(viewModel) {
    PaymentSheet.Builder { result ->
        viewModel.onPaymentSheetResult(
            when (result) {
                is PaymentSheetResult.Completed ->
                    PaymentSheetOutcome.Completed

                is PaymentSheetResult.Canceled ->
                    PaymentSheetOutcome.Canceled

                is PaymentSheetResult.Failed ->
                    PaymentSheetOutcome.Failed(null)
            }
        )
    }
}.build()


    LaunchedEffect(uiState.paymentRequest) {
        val request =
            uiState.paymentRequest
                ?: return@LaunchedEffect

        try {
            val publishableKey =
                BuildConfig.STRIPE_PUBLISHABLE_KEY

            check(
                publishableKey.startsWith("pk_test_")
            )

            PaymentConfiguration.init(
                context,
                publishableKey
            )

            paymentSheet.presentWithPaymentIntent(
                request.clientSecret,

                PaymentSheet.Configuration
                    .Builder("Guardian+")
                    .defaultBillingDetails(
                        PaymentSheet.BillingDetails(
                            address = PaymentSheet.Address(
                                country = "PE"
                            )
                        )
                    )
                    .allowsDelayedPaymentMethods(false)
                    .appearance(StripePaymentAppearance.create())
                    .build()
            )

            viewModel.onPaymentSheetPresented()

        } catch (error: CancellationException) {
            throw error

        } catch (_: Exception) {
            viewModel.onPaymentSheetResult(
                PaymentSheetOutcome.Failed(null)
            )
        }
    }

    // Do not interrupt an in-flight operation.
    // A persisted pending confirmation can be checked
    // again after leaving and reopening this screen.
    BackHandler(
        enabled = uiState.isProcessing ||
                uiState.isCancelling
    ) {
        // Intentionally disabled during payment.
    }

    MyPlanContent(
        modifier = modifier,
        uiState = uiState,
        onBackClick = onBackClick,
        onRefresh = viewModel::loadSubscription,
        onCancelSubscriptionClick =
            viewModel::requestCancellation,
        onSelectPlan = viewModel::selectPlan,
        onRenewClick = viewModel::renew,
        onKeepCurrentPlanClick = viewModel::keepCurrentPlan
    )
}

private enum class ConfirmationAction {
    SELECT_PLAN,
    RENEW,
    CANCEL,
    KEEP_CURRENT
}

private data class PlanConfirmation(
    val action: ConfirmationAction,
    val planId: String? = null
)

@Composable
private fun MyPlanContent(
    modifier: Modifier = Modifier,
    uiState: MyPlanUiState,
    onBackClick: () -> Unit,
    onRefresh: () -> Unit,
    onCancelSubscriptionClick: () -> Unit,
    onSelectPlan: (String) -> Unit,
    onRenewClick: () -> Unit,
    onKeepCurrentPlanClick: () -> Unit = {}
) {
    var confirmation by remember {
        mutableStateOf<PlanConfirmation?>(null)
    }

    val canLeave =
        !uiState.isProcessing &&
                !uiState.isCancelling

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),

            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = 32.dp
            ),

            verticalArrangement =
                Arrangement.spacedBy(16.dp)
        ) {
            item {
                MyPlanHeader(
                    canLeave = canLeave,
                    onBackClick = onBackClick,
                    canRefresh = uiState.canRefresh,
                    onRefresh = onRefresh
                )
            }

            if (uiState.isProcessing ||
                uiState.isCancelling
            ) {
                item {
                    ProcessingCard(
                        message =
                            if (
                                uiState.isAwaitingConfirmation
                            ) {
                                stringResource(R.string.gp_sub_verifying)
                            } else {
                                stringResource(R.string.gp_sub_processing)
                            }
                    )
                }
            }

            if (uiState.isAwaitingConfirmation) {
                item {
                    InformationCard(
                        message =
                            stringResource(R.string.gp_sub_awaiting_notice)
                    )
                }
            }

            uiState.actionMessage?.let { message ->
                if (!uiState.isAwaitingConfirmation) {
                    item {
                        InformationCard(
                            message = message
                        )
                    }
                }
            }

            uiState.actionError?.let { message ->
                item {
                    ErrorCard(message = message)
                }
            }

            when {
                uiState.isLoading -> {
                    item {
                        LoadingContent()
                    }
                }

                uiState.errorMessage != null -> {
                    item {
                        Column(
                            verticalArrangement =
                                Arrangement.spacedBy(12.dp)
                        ) {
                            ErrorCard(
                                message =
                                    uiState.errorMessage
                            )

                            OutlinedButton(
                                onClick = onRefresh,

                                enabled =
                                    uiState.canRefresh,

                                modifier =
                                    Modifier.fillMaxWidth()
                            ) {
                                Text(stringResource(R.string.gp_sub_retry))
                            }
                        }
                    }
                }

                else -> {
                    item {
                        SectionTitle(stringResource(R.string.gp_sub_current_plan))
                    }

                    if (uiState.hasSubscription) {
                        item {
                            CurrentPlanCard(uiState)
                        }

                        if (
                            uiState.isPendingPayment &&
                            !uiState.isAwaitingConfirmation
                        ) {
                            item {
                                InformationCard(
                                    message =
                                        stringResource(R.string.gp_sub_pending_notice)
                                )
                            }
                        }

                        item {
                            SectionTitle(
                                stringResource(R.string.gp_sub_included_benefits)
                            )
                        }

                        item {
                            BenefitsCard(
                                benefits = uiState.benefits
                            )
                        }

                        item {
                            SectionTitle(
                                stringResource(R.string.gp_sub_subscription)
                            )
                        }

                        item {
                            SubscriptionDetailsCard(
                                uiState
                            )
                        }

                        if (
                            uiState.cancelAtPeriodEnd
                        ) {
                            item {
                                InformationCard(
                                    message =
                                        stringResource(R.string.gp_sub_cancellation_notice)
                                )
                            }
                        }

                        uiState.scheduledChangeNotice?.let { notice ->
                            item {
                                InformationCard(message = notice)
                            }
                        }

                        if (uiState.canKeepCurrentPlan) {
                            item {
                                OutlinedButton(
                                    onClick = {
                                        confirmation = PlanConfirmation(
                                            ConfirmationAction.KEEP_CURRENT
                                        )
                                    },
                                    enabled = uiState.canMutate,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Text(
                                        text = stringResource(
                                            R.string.gp_sub_keep_current
                                        ),
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (uiState.canRenew) {
                            item {
                                Button(
                                    onClick = {
                                        confirmation =
                                            PlanConfirmation(
                                                ConfirmationAction.RENEW
                                            )
                                    },

                                    enabled =
                                        uiState.canMutate,

                                    modifier =
                                        Modifier
                                            .fillMaxWidth()
                                            .height(52.dp),

                                    shape =
                                        RoundedCornerShape(
                                            12.dp
                                        )
                                ) {
                                    Text(
                                        text =
                                            stringResource(R.string.gp_sub_renew),

                                        fontWeight =
                                            FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (uiState.canCancel) {
                            item {
                                OutlinedButton(
                                    onClick = {
                                        confirmation =
                                            PlanConfirmation(
                                                ConfirmationAction.CANCEL
                                            )
                                    },

                                    enabled =
                                        uiState.canMutate,

                                    modifier =
                                        Modifier.fillMaxWidth(),

                                    border =
                                        BorderStroke(
                                            1.dp,
                                            MaterialTheme
                                                .colorScheme
                                                .error
                                        )
                                ) {
                                    Text(
                                        text =
                                            stringResource(R.string.gp_sub_cancel),

                                        color =
                                            if (
                                                uiState.canMutate
                                            ) {
                                                MaterialTheme
                                                    .colorScheme
                                                    .error
                                            } else {
                                                MaterialTheme
                                                    .colorScheme
                                                    .onSurface
                                                    .copy(
                                                        alpha = 0.38f
                                                    )
                                            }
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            InformationCard(
                                message =
                                    stringResource(R.string.gp_sub_no_subscription)
                            )
                        }
                    }

                    item {
                        SectionTitle(
                            stringResource(R.string.gp_sub_available_plans)
                        )
                    }

                    if (uiState.plans.isEmpty()) {
                        item {
                            InformationCard(
                                message =
                                    stringResource(R.string.gp_sub_no_plans)
                            )
                        }
                    }

                    items(
                        items = uiState.plans,
                        key = { it.id }
                    ) { plan ->
                        PlanOptionCard(
                            plan = plan,

                            enabled =
                                uiState.canMutate,


                            onSelect = {
                                confirmation =
                                    PlanConfirmation(
                                        action =
                                            ConfirmationAction.SELECT_PLAN,

                                        planId = plan.id
                                    )
                            }
                        )
                    }

                    item {
                        InformationCard(
                            message =
                                stringResource(R.string.gp_sub_benefits_notice)
                        )
                    }
                }
            }
        }
    }

    confirmation?.let { pending ->

        val selectedPlan =
            uiState.plans.firstOrNull {
                it.id == pending.planId
            }

        val title = when (pending.action) {
            ConfirmationAction.SELECT_PLAN ->
                stringResource(R.string.gp_sub_confirm_plan)

            ConfirmationAction.RENEW ->
                stringResource(R.string.gp_sub_renew)

            ConfirmationAction.CANCEL ->
                stringResource(R.string.gp_sub_cancel)

            ConfirmationAction.KEEP_CURRENT ->
                stringResource(R.string.gp_sub_keep_current)
        }

        val message = when (pending.action) {
            ConfirmationAction.SELECT_PLAN -> {
                when (selectedPlan?.action) {
                    PlanAction.UPGRADE ->
                        stringResource(
                            R.string.gp_sub_confirm_upgrade,
                            selectedPlan.name
                        )

                    PlanAction.DOWNGRADE ->
                        stringResource(
                            R.string.gp_sub_confirm_downgrade,
                            selectedPlan.name
                        )

                    else ->
                        if (selectedPlan?.requiresPayment == true) {
                            stringResource(
                                R.string.gp_sub_confirm_paid_plan,
                                selectedPlan.name,
                                selectedPlan.priceLabel
                            )
                        } else {
                            stringResource(
                                R.string.gp_sub_confirm_free_plan,
                                selectedPlan?.name.orEmpty()
                            )
                        }
                }
            }

            ConfirmationAction.RENEW ->
                stringResource(R.string.gp_sub_confirm_renewal)

            ConfirmationAction.CANCEL -> {
                if (uiState.isPendingPayment) {
                    stringResource(R.string.gp_sub_cancel_pending_question)
                } else {
                    stringResource(R.string.gp_sub_confirm_cancellation)
                }
            }
            ConfirmationAction.KEEP_CURRENT ->
                stringResource(R.string.gp_sub_confirm_keep_current)
        }

        AlertDialog(
            onDismissRequest = {
                confirmation = null
            },

            title = {
                Text(title)
            },

            text = {
                Text(message)
            },

            confirmButton = {
                TextButton(
                    enabled =
                        uiState.canMutate &&
                                (
                                    pending.action !=
                                            ConfirmationAction.SELECT_PLAN ||
                                            selectedPlan?.actionLabel != null
                                ),

                    onClick = {
                        confirmation = null

                        when (pending.action) {
                            ConfirmationAction.SELECT_PLAN ->
                                pending.planId?.let(
                                    onSelectPlan
                                )

                            ConfirmationAction.RENEW ->
                                onRenewClick()

                            ConfirmationAction.CANCEL ->
                                onCancelSubscriptionClick()

                            ConfirmationAction.KEEP_CURRENT ->
                                onKeepCurrentPlanClick()
                        }
                    }
                ) {
                    Text(
                        text =
                            if (
                                pending.action ==
                                ConfirmationAction.CANCEL
                            ) {
                                stringResource(R.string.gp_sub_confirm_cancel)
                            } else {
                                stringResource(R.string.gp_sub_continue)
                            }
                    )
                }
            },

            dismissButton = {
                TextButton(
                    onClick = {
                        confirmation = null
                    }
                ) {
                    Text(stringResource(R.string.gp_sub_back))
                }
            }
        )
    }
}

@Composable
private fun MyPlanHeader(
    canLeave: Boolean,
    onBackClick: () -> Unit,
    canRefresh: Boolean,
    onRefresh: () -> Unit
) {
    Column(
        verticalArrangement =
            Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment =
                Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBackClick,
                enabled = canLeave
            ) {
                Icon(
                    imageVector =
                        Icons.AutoMirrored.Outlined.ArrowBack,

                    contentDescription = stringResource(R.string.gp_sub_back)
                )
            }

            Text(
                text = stringResource(R.string.gp_sub_title),

                modifier = Modifier.weight(1f),

                style =
                    MaterialTheme.typography.headlineSmall,

                fontWeight = FontWeight.Bold
            )

            IconButton(
                onClick = onRefresh,
                enabled = canRefresh
            ) {
                Icon(
                    imageVector =
                        Icons.Outlined.Refresh,

                    contentDescription =
                        stringResource(R.string.gp_sub_refresh)
                )
            }
        }

        Text(
            text =
                stringResource(R.string.gp_sub_subtitle),

            style =
                MaterialTheme.typography.bodyMedium,

            color =
                MaterialTheme.colorScheme.onSurfaceVariant
        )

        OutlinedButton(
            onClick = onRefresh,
            enabled = canRefresh,
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(
                imageVector =
                    Icons.Outlined.Refresh,

                contentDescription = null,

                modifier = Modifier.size(18.dp)
            )

            Text(
                text = stringResource(R.string.gp_sub_refresh),

                modifier =
                    Modifier.padding(start = 8.dp)
            )
        }
    }
}

@Composable
private fun CurrentPlanCard(
    uiState: MyPlanUiState
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(18.dp),

        color =
            MaterialTheme.colorScheme.primaryContainer
    ) {
        Column(
            modifier = Modifier.padding(20.dp),

            verticalArrangement =
                Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text =
                    uiState.planName.ifBlank {
                        "Guardian+"
                    },

                style =
                    MaterialTheme.typography.headlineSmall,

                fontWeight = FontWeight.Bold,

                color =
                    MaterialTheme
                        .colorScheme
                        .onPrimaryContainer
            )

            if (
                uiState.currentPriceLabel.isNotBlank()
            ) {
                Text(
                    text = uiState.currentPriceLabel,

                    style =
                        MaterialTheme.typography.titleLarge,

                    fontWeight = FontWeight.Bold,

                    color =
                        MaterialTheme
                            .colorScheme
                            .onPrimaryContainer
                )
            }

            Surface(
                shape = RoundedCornerShape(20.dp),

                color =
                    MaterialTheme.colorScheme.surface
            ) {
                Text(
                    text = uiState.statusLabel.ifBlank {
                        stringResource(R.string.gp_sub_unavailable)
                    },

                    modifier =
                        Modifier.padding(
                            horizontal = 12.dp,
                            vertical = 6.dp
                        ),

                    style =
                        MaterialTheme.typography.labelMedium,

                    fontWeight = FontWeight.SemiBold,

                    color =
                        MaterialTheme.colorScheme.primary
                )
            }

            if (uiState.description.isNotBlank()) {
                Text(
                    text = uiState.description,

                    style =
                        MaterialTheme.typography.bodyMedium,

                    color =
                        MaterialTheme
                            .colorScheme
                            .onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun BenefitsCard(
    benefits: List<String>
) {
    PlanSurface {
        if (benefits.isEmpty()) {
            Text(
                text =
                    stringResource(R.string.gp_sub_no_benefits),

                style =
                    MaterialTheme.typography.bodyMedium
            )
        } else {
            benefits.forEach { benefit ->
                BenefitRow(benefit)
            }
        }
    }
}

@Composable
private fun PlanOptionCard(
    plan: PlanOptionUi,
    enabled: Boolean,
    onSelect: () -> Unit
) {
    PlanSurface(
        highlighted = plan.isCurrent
    ) {
        Text(
            text = plan.name,

            style =
                MaterialTheme.typography.titleLarge,

            fontWeight = FontWeight.Bold
        )

        Text(
            text = plan.priceLabel,

            style =
                MaterialTheme.typography.headlineSmall,

            color = MaterialTheme.colorScheme.primary,

            fontWeight = FontWeight.Bold
        )

        if (plan.isCurrent) {
            Text(
                text = stringResource(R.string.gp_sub_selected),

                color =
                    MaterialTheme.colorScheme.primary,

                style =
                    MaterialTheme.typography.labelMedium,

                fontWeight = FontWeight.SemiBold
            )
        }

        plan.entitlementCodes
            .sorted()
            .forEach { code ->
                BenefitRow(
                    benefitLabel(code)
                )
            }

        plan.note?.let { note ->
            InformationCard(message = note)
        }

        if (plan.actionLabel != null) {
            Button(
                onClick = onSelect,

                enabled = enabled,

                modifier =
                    Modifier.fillMaxWidth(),

                shape =
                    RoundedCornerShape(12.dp)
            ) {
                Text(plan.actionLabel)
            }
        }
    }
}

@Composable
private fun BenefitRow(
    text: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),

        verticalAlignment =
            Alignment.CenterVertically,

        horizontalArrangement =
            Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Outlined.Check,

            contentDescription = null,

            tint =
                MaterialTheme.colorScheme.primary,

            modifier = Modifier.size(18.dp)
        )

        Text(
            text = text,

            modifier = Modifier.weight(1f),

            style =
                MaterialTheme.typography.bodyMedium
        )
    }
}


@Composable
private fun SubscriptionDetailsCard(
    uiState: MyPlanUiState
) {
    PlanSurface {
        DetailRow(
            label = stringResource(R.string.gp_sub_billing_cycle),
            value = uiState.billingCycle
        )


        DetailRow(
            label = stringResource(R.string.gp_sub_period_start),
            value =
                formatPeriodDate(
                    uiState.currentPeriodStart
                )
        )

        DetailRow(
            label = stringResource(R.string.gp_sub_period_end),
            value =
                formatPeriodDate(
                    uiState.currentPeriodEnd
                )
        )

        DetailRow(
            label = stringResource(R.string.gp_sub_renewal),

            value =
                if (uiState.cancelAtPeriodEnd) {
                    stringResource(R.string.gp_sub_cancellation_scheduled)
                } else if (uiState.canRenew) {
                    stringResource(R.string.gp_sub_manual)
                } else {
                    stringResource(R.string.gp_sub_unavailable)
                }
        )
    }
}


@Composable
private fun DetailRow(
    label: String,
    value: String
) {
    Row(
        modifier =
            Modifier.fillMaxWidth(),

        horizontalArrangement =
            Arrangement.spacedBy(12.dp),

        verticalAlignment =
            Alignment.Top
    ) {

        Text(
            text = label,

            modifier = Modifier.weight(1f),

            style =
                MaterialTheme.typography.bodyMedium,

            color =
                MaterialTheme.colorScheme.onSurfaceVariant
        )



        Text(
            text = value.ifBlank { "—" },

            modifier = Modifier.weight(1f),

            style =
                MaterialTheme.typography.bodyMedium,

            fontWeight = FontWeight.SemiBold
        )
    }
}


@Composable
private fun PlanSurface(
    highlighted: Boolean = false,
    content: @Composable () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(16.dp),

        color = MaterialTheme.colorScheme.surface,

        border = BorderStroke(
            width =
                if (highlighted) 2.dp else 1.dp,

            color =
                if (highlighted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme
                        .colorScheme
                        .outlineVariant
                }
        )
    ) {
        Column(
            modifier = Modifier.padding(18.dp),

            verticalArrangement =
                Arrangement.spacedBy(12.dp)
        ) {
            content()
        }
    }
}


@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,

        style =
            MaterialTheme.typography.labelLarge,

        fontWeight = FontWeight.Bold,

        color =
            MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun InformationCard(
    message: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(14.dp),

        color =
            MaterialTheme.colorScheme.secondaryContainer
    ) {
        Row(
            modifier = Modifier.padding(16.dp),

            horizontalArrangement =
                Arrangement.spacedBy(10.dp),

            verticalAlignment =
                Alignment.Top
        )
         {
            Icon(
                imageVector = Icons.Outlined.Info,

                contentDescription = null,

                modifier = Modifier.size(20.dp),

                tint =
                    MaterialTheme
                        .colorScheme
                        .onSecondaryContainer
            )

            Text(
                text = message,

                modifier = Modifier.weight(1f),

                style =
                    MaterialTheme.typography.bodyMedium,

                color =
                    MaterialTheme
                        .colorScheme
                        .onSecondaryContainer
            )
        }
    }
}


@Composable
private fun ErrorCard(
    message: String
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),

        shape = RoundedCornerShape(14.dp),

        color =
            MaterialTheme.colorScheme.errorContainer
    ) {
        Text(
            text = message,

            modifier = Modifier.padding(16.dp),

            style =
                MaterialTheme.typography.bodyMedium,

            color =
                MaterialTheme.colorScheme.onErrorContainer
        )
    }
}


@Composable
private fun ProcessingCard(
    message: String
) {
    PlanSurface {
        Row(
            modifier = Modifier.fillMaxWidth(),

            verticalAlignment =
                Alignment.CenterVertically,

            horizontalArrangement =
                Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(24.dp),
                strokeWidth = 2.dp
            )

            Text(
                text = message,

                modifier = Modifier.weight(1f),

                style =
                    MaterialTheme.typography.bodyMedium
            )
        }
    }
}


@Composable
private fun LoadingContent() {
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(vertical = 56.dp),

        horizontalAlignment =
            Alignment.CenterHorizontally
    ) {
        CircularProgressIndicator()

        Spacer(
            modifier = Modifier.height(16.dp)
        )

        Text(
            text = stringResource(R.string.gp_sub_loading),

            style =
                MaterialTheme.typography.bodyMedium
        )
    }
}

private fun formatPeriodDate(
    value: String?
): String {
    if (value.isNullOrBlank()) return "—"

    return runCatching {
        val formatter =
            DateTimeFormatter
                .ofLocalizedDate(
                    FormatStyle.MEDIUM
                )
                .withLocale(
                    Locale.getDefault()
                )
                .withZone(
                    ZoneId.systemDefault()
                )

        formatter.format(
            Instant.parse(value)
        )
    }.getOrDefault("—")
}

@Composable
private fun benefitLabel(
    code: String
): String = when (code) {
    "EMERGENCY_ALERTS" ->
        stringResource(R.string.gp_sub_emergency_alerts)

    "BASIC_REMINDERS" ->
        stringResource(R.string.gp_sub_basic_reminders)

    "REAL_TIME_LOCATION" ->
        stringResource(R.string.gp_sub_real_time_location)

    "HEALTH_MONITORING" ->
        stringResource(R.string.gp_sub_health_monitoring)

    "GEOFENCING" ->
        stringResource(R.string.gp_sub_geofencing)

    "FALL_DETECTION" ->
        stringResource(R.string.gp_sub_fall_detection)

    "VITAL_SIGNS_HISTORY" ->
        stringResource(R.string.gp_sub_vital_signs_history)

    "LOCATION_HISTORY" ->
        stringResource(R.string.gp_sub_location_history)

    "TREATMENT_ADHERENCE" ->
        stringResource(R.string.gp_sub_treatment_adherence)

    "SLEEP_ACTIVITY_MONITORING" ->
        stringResource(R.string.gp_sub_sleep_activity_monitoring)

    else ->
        code.replace('_', ' ')
}


@Preview(
    showBackground = true,
    widthDp = 360
)
@Composable
private fun MyPlanPreview() {
    MaterialTheme {
        MyPlanContent(
            uiState = MyPlanUiState(
                subscriptionId = "preview",
                planName = "Guardian+",
                statusLabel = stringResource(R.string.gp_sub_active),
                hasSubscription = true,
                billingCycle = "Mensual",
                currentPriceLabel = "S/ 19.00 / mes",
                currentPeriodStart =
                    "2026-11-30T12:00:00Z",
                currentPeriodEnd =
                    "2026-12-30T12:00:00Z",
                canRenew = true,
                canCancel = true,
                benefits = listOf(
                    stringResource(R.string.gp_sub_emergency_alerts),
                    stringResource(R.string.gp_sub_basic_reminders),
                    stringResource(R.string.gp_sub_fall_detection)
                )
            ),
            onBackClick = {},
            onRefresh = {},
            onCancelSubscriptionClick = {},
            onSelectPlan = {},
            onRenewClick = {}
        )
    }
}
