package org.sharad.velvetinvestment.features.portfolio.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.sharad.velvetinvestment.features.core.domain.models.PurchaseMode
import org.sharad.velvetinvestment.features.portfolio.domain.models.ActiveSipItemDomain
import org.sharad.velvetinvestment.features.portfolio.domain.models.FolioFundDomain
import org.sharad.velvetinvestment.features.portfolio.domain.models.MutualFundPortfolioDomain
import org.sharad.velvetinvestment.features.portfolio.domain.usecases.GetActiveSipsUseCase
import org.sharad.velvetinvestment.features.portfolio.domain.usecases.GetFolioFundsUseCase
import org.sharad.velvetinvestment.features.portfolio.domain.usecases.GetPortfolioUseCase
import org.sharad.velvetinvestment.utils.SnackBarController
import org.sharad.velvetinvestment.utils.UiState
import org.sharad.velvetinvestment.utils.networking.NetworkResponse

/** One existing folio that can take more money, in the shape its card renders. */
sealed interface InvestMoreHolding {
    /** The folio a top-up goes into. */
    val folioNumber: String
    val title: String

    /** A running SIP: topping it up starts another SIP of the same mode in the same folio. */
    data class Sip(val plan: ActiveSipItemDomain, override val folioNumber: String) : InvestMoreHolding {
        override val title: String get() = plan.fundName
    }

    /** One folio of a lumpsum holding, with that folio's own figures on [card]. */
    data class Lumpsum(
        val card: MutualFundPortfolioDomain,
        val holdingId: String,
        override val folioNumber: String
    ) : InvestMoreHolding {
        override val title: String get() = card.title
    }
}

/** The user's holdings split by the mode a top-up would run in. */
data class ExistingHoldings(
    val monthlySips: List<InvestMoreHolding.Sip>,
    val dailySips: List<InvestMoreHolding.Sip>,
    val lumpsums: List<InvestMoreHolding.Lumpsum>
) {
    fun forMode(mode: PurchaseMode): List<InvestMoreHolding> = when (mode) {
        PurchaseMode.MONTHLY -> monthlySips
        PurchaseMode.DAILY -> dailySips
        PurchaseMode.ONE_TIME -> lumpsums
    }
}

/** What the buy screen needs to top [folioNumber] up. */
data class InvestMorePurchase(
    val mfProductId: String,
    val isin: String,
    val fundName: String,
    val fundSubtitle: String,
    val folioNumber: String
)

sealed interface InvestMoreEffect {
    data class OpenPurchase(val purchase: InvestMorePurchase) : InvestMoreEffect
}

/**
 * The user's existing holdings, for the investment-method screen (whether to offer "Top Up existing
 * Funds" at all) and for the invest-more list.
 *
 * SIPs come from the running plans (`GET /mf/purchase-plan`), the only payload that says monthly
 * or daily; lumpsum folios come from the portfolio's non-SIP rows, one per folio. Neither carries
 * the product id, and a portfolio row has no ISIN either, so a tapped card reads its folio
 * (`GET /user/portfolio/{folio}`) for both before the buy screen opens.
 */
class InvestMoreViewModel(
    private val getPortfolioUseCase: GetPortfolioUseCase,
    private val getActiveSipsUseCase: GetActiveSipsUseCase,
    private val getFolioFundsUseCase: GetFolioFundsUseCase
) : ViewModel() {

    private val _uiState = MutableStateFlow<UiState<ExistingHoldings>>(UiState.Loading)
    val uiState = _uiState.asStateFlow()

    /** The folio whose details are being read for a tapped card; null when nothing is. */
    private val _resolvingFolio = MutableStateFlow<String?>(null)
    val resolvingFolio = _resolvingFolio.asStateFlow()

    private val _effect = Channel<InvestMoreEffect>()
    val effect = _effect.receiveAsFlow()

    init {
        load()
    }

    fun load() {
        viewModelScope.launch {
            _uiState.value = UiState.Loading
            val portfolioCall = async { getPortfolioUseCase() }
            val sipsCall = async { getActiveSipsUseCase() }
            val portfolio = portfolioCall.await()
            val sips = sipsCall.await()

            if (portfolio is NetworkResponse.Error) {
                _uiState.value = UiState.Error(portfolio.error.message)
                return@launch
            }
            if (sips is NetworkResponse.Error) {
                _uiState.value = UiState.Error(sips.error.message)
                return@launch
            }
            val holdings = (portfolio as NetworkResponse.Success).data.mutualFunds
            val plans = (sips as NetworkResponse.Success).data

            _uiState.value = UiState.Success(
                ExistingHoldings(
                    monthlySips = plans.monthlySips.toTopUpTargets(holdings),
                    dailySips = plans.dailySips.toTopUpTargets(holdings),
                    lumpsums = holdings.filter { !it.isSip }.flatMap { it.perFolio() }
                )
            )
        }
    }

    fun onHoldingClick(holding: InvestMoreHolding) {
        if (_resolvingFolio.value != null) return
        viewModelScope.launch {
            _resolvingFolio.value = holding.folioNumber
            val purchase = resolve(holding)
            _resolvingFolio.value = null
            if (purchase == null) {
                SnackBarController.showError("Unable to top up this fund right now")
            } else {
                _effect.send(InvestMoreEffect.OpenPurchase(purchase))
            }
        }
    }

    private suspend fun resolve(holding: InvestMoreHolding): InvestMorePurchase? {
        val funds = (getFolioFundsUseCase(holding.folioNumber) as? NetworkResponse.Success)?.data
            .orEmpty()

        val fund: FolioFundDomain? = when (holding) {
            is InvestMoreHolding.Sip -> funds.firstOrNull {
                it.schemeId.isNotBlank() && it.schemeId.equals(holding.plan.isin, ignoreCase = true)
            }
            is InvestMoreHolding.Lumpsum -> funds.firstOrNull {
                holding.holdingId.isNotBlank() && it.mfHoldingId == holding.holdingId
            }
        } ?: funds.firstOrNull { it.title.trim().equals(holding.title.trim(), ignoreCase = true) }

        val isin = fund?.schemeId?.takeIf { it.isNotBlank() }
            ?: (holding as? InvestMoreHolding.Sip)?.plan?.isin?.takeIf { it.isNotBlank() }
            ?: return null

        return InvestMorePurchase(
            // Blank only when the folio call had nothing; the buy screen's scheme lookup (by
            // ISIN) supplies the product id the purchase endpoints use either way.
            mfProductId = fund?.id.orEmpty(),
            isin = isin,
            fundName = fund?.title?.takeIf { it.isNotBlank() } ?: holding.title,
            fundSubtitle = fund?.category?.takeIf { it.isNotBlank() }
                ?: (holding as? InvestMoreHolding.Sip)?.plan?.fundCategory.orEmpty(),
            folioNumber = holding.folioNumber
        )
    }
}

/**
 * Running plans as top-up targets, one per fund and folio. A plan whose first installment has not
 * been allotted has no folio yet, so there is nothing to top up. The plan writes its folio as
 * "12345/0"; the portfolio's spelling of the same folio is used when it has one.
 */
private fun List<ActiveSipItemDomain>.toTopUpTargets(
    holdings: List<MutualFundPortfolioDomain>
): List<InvestMoreHolding.Sip> {
    val portfolioFolios = holdings.flatMap { row ->
        row.folios.map { it.folioNumber } + listOf(row.folio, row.actualFolio)
    }.filter { it.isNotBlank() }

    return mapNotNull { plan ->
        val key = plan.folioNumber.folioKey().takeIf { it.isNotBlank() } ?: return@mapNotNull null
        val folio = portfolioFolios.firstOrNull { it.folioKey() == key } ?: key
        InvestMoreHolding.Sip(plan = plan, folioNumber = folio)
    }.distinctBy { it.plan.isin.lowercase() to it.folioNumber.folioKey() }
}

/** A portfolio row split into one card per folio, each with that folio's figures. */
private fun MutualFundPortfolioDomain.perFolio(): List<InvestMoreHolding.Lumpsum> {
    if (folios.isEmpty()) {
        val number = actualFolio.ifBlank { folio }.takeIf { it.isNotBlank() } ?: return emptyList()
        return listOf(InvestMoreHolding.Lumpsum(card = this, holdingId = id, folioNumber = number))
    }
    return folios.map { entry ->
        InvestMoreHolding.Lumpsum(
            card = copy(
                id = entry.holdingId.ifBlank { id },
                folio = entry.folioNumber,
                actualFolio = entry.folioNumber,
                amount = entry.amount,
                currentValue = entry.currentValue,
                returnAmount = entry.currentValue - entry.amount,
                balanceUnits = entry.units,
                redeemableUnits = entry.redeemableUnits,
                folios = emptyList()
            ),
            holdingId = entry.holdingId,
            folioNumber = entry.folioNumber
        )
    }
}

private fun String.folioKey(): String = substringBefore('/').trim()
