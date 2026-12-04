package org.sharad.velvetinvestment.features.portfolio.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.viewmodel.koinViewModel
import org.sharad.emify.core.ui.theme.Secondary
import org.sharad.velvetinvestment.features.core.domain.models.PurchaseMode
import org.sharad.velvetinvestment.features.portfolio.ui.viewmodel.InvestMoreEffect
import org.sharad.velvetinvestment.features.portfolio.ui.viewmodel.InvestMoreHolding
import org.sharad.velvetinvestment.features.portfolio.ui.viewmodel.InvestMorePurchase
import org.sharad.velvetinvestment.features.portfolio.ui.viewmodel.InvestMoreViewModel
import org.sharad.velvetinvestment.shared.UiStateContainer
import org.sharad.velvetinvestment.shared.compose.BackHeader
import org.sharad.velvetinvestment.shared.compose.EmptyFundScreen

/**
 * The folios that can take more money in [mode]: running monthly SIPs, running daily SIPs, or
 * lumpsum folios. Reached from the investment-method screen's "Top Up existing Funds". The cards
 * are the portfolio's own ([ActiveSipCard] for a SIP, [FolioFundCard] for a lumpsum folio), but a
 * tap goes straight to the buy screen on that folio ([onPurchase]) rather than to its details.
 */
@Composable
fun InvestMoreScreen(
    mode: PurchaseMode,
    onBack: () -> Unit,
    onPurchase: (InvestMorePurchase) -> Unit,
    onExploreNewFunds: () -> Unit,
) {
    val viewModel: InvestMoreViewModel = koinViewModel()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val resolvingFolio by viewModel.resolvingFolio.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.effect.collect { effect ->
            when (effect) {
                is InvestMoreEffect.OpenPurchase -> onPurchase(effect.purchase)
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Color.White),
    ) {
        BackHeader(title = mode.investMoreTitle(), showBack = true, onBack = onBack)

        Box(modifier = Modifier.weight(1f).fillMaxSize()) {
            UiStateContainer(
                uiState = uiState,
                onRetry = viewModel::load
            ) { holdings ->
                val items = holdings.forMode(mode)
                if (items.isEmpty()) {
                    EmptyFundScreen(
                        title = "Nothing to top up",
                        subtitle = "You have no ${mode.investMoreNoun()} to add to yet. Start a fresh investment instead.",
                        buttonText = "Explore New Funds",
                        onActionClick = onExploreNewFunds
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        itemsIndexed(
                            items,
                            key = { index, item -> "${item.folioNumber}_${item.title}_$index" }
                        ) { _, item ->
                            val onClick = { viewModel.onHoldingClick(item) }
                            when (item) {
                                is InvestMoreHolding.Sip -> ActiveSipCard(item = item.plan, onClick = onClick)
                                is InvestMoreHolding.Lumpsum -> FolioFundCard(
                                    fundItem = item.card,
                                    onClick = onClick,
                                    showTypeTag = false
                                )
                            }
                        }
                    }
                }
            }

            // The folio is being read for the buy screen; block further taps until it opens.
            if (resolvingFolio != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White.copy(alpha = 0.6f))
                        .clickable(
                            onClick = {},
                            indication = null,
                            interactionSource = remember { MutableInteractionSource() }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = Secondary)
                }
            }
        }
    }
}

private fun PurchaseMode.investMoreTitle(): String = when (this) {
    PurchaseMode.MONTHLY -> "Top Up Monthly SIPs"
    PurchaseMode.DAILY -> "Top Up Daily SIPs"
    PurchaseMode.ONE_TIME -> "Top Up Lumpsum Funds"
}

private fun PurchaseMode.investMoreNoun(): String = when (this) {
    PurchaseMode.MONTHLY -> "running monthly SIPs"
    PurchaseMode.DAILY -> "running daily SIPs"
    PurchaseMode.ONE_TIME -> "lumpsum funds"
}
