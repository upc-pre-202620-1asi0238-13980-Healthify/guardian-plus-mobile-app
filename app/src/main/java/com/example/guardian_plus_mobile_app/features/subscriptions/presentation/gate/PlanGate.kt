package com.example.guardian_plus_mobile_app.features.subscriptions.presentation.gate

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.guardian_plus_mobile_app.R
import com.example.guardian_plus_mobile_app.core.designsystem.theme.GuardianTheme
import com.example.guardian_plus_mobile_app.features.subscriptions.application.EntitlementState
import com.example.guardian_plus_mobile_app.features.subscriptions.application.EntitlementStore
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.MinimumPlan
import com.example.guardian_plus_mobile_app.features.subscriptions.domain.model.PlanEntitlements
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.StateFlow

/** Hands the shared [EntitlementStore] to composables. */
@HiltViewModel
class PlanGateViewModel @Inject constructor(store: EntitlementStore) : ViewModel() {
    val state: StateFlow<EntitlementState> = store.state
}

/** Which features the signed-in account's plan includes, for screens that adapt instead of locking. */
@Composable
fun entitlementState(): EntitlementState {
    val viewModel: PlanGateViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    return state
}

/**
 * Shows [content] when the plan includes [entitlement], a loader while the plan is read, and otherwise
 * a [PlanLockedScreen] that leads to "Mi plan". If the plan cannot be read, the content is shown.
 */
@Composable
fun PlanGate(
    entitlement: String,
    onUpgrade: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    when (val state = entitlementState()) {
        EntitlementState.Loading -> Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }

        else -> if (state.allows(entitlement)) {
            content()
        } else {
            PlanLockedScreen(
                minimumPlan = PlanEntitlements.minimumPlan(entitlement),
                onUpgrade = onUpgrade,
                modifier = modifier,
                onBack = onBack
            )
        }
    }
}

@Composable
fun PlanLockedScreen(
    minimumPlan: MinimumPlan,
    onUpgrade: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null
) {
    Box(modifier = modifier.fillMaxSize()) {
        PlanLockedCard(
            minimumPlan = minimumPlan,
            onUpgrade = onUpgrade,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(20.dp)
        )
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.padding(8.dp)) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.plan_locked_back)
                )
            }
        }
    }
}

/** Lock, what is missing and "Mejorar plan"; also used inline where only part of a screen is locked. */
@Composable
fun PlanLockedCard(
    minimumPlan: MinimumPlan,
    onUpgrade: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Column(
            modifier = Modifier.padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Outlined.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp)
            )
            Text(
                text = stringResource(R.string.plan_locked_title),
                modifier = Modifier.padding(top = 12.dp),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Text(
                text = stringResource(
                    when (minimumPlan) {
                        MinimumPlan.GUARDIAN_PLUS -> R.string.plan_locked_from_guardian_plus
                        MinimumPlan.CARE_PRO -> R.string.plan_locked_in_care_pro
                    }
                ),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onUpgrade,
                modifier = Modifier.padding(top = 16.dp),
                shape = MaterialTheme.shapes.medium
            ) {
                Text(text = stringResource(R.string.plan_locked_upgrade))
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun PlanLockedScreenPreview() {
    GuardianTheme(dynamicColor = false) {
        PlanLockedScreen(minimumPlan = MinimumPlan.CARE_PRO, onUpgrade = {}, onBack = {})
    }
}
