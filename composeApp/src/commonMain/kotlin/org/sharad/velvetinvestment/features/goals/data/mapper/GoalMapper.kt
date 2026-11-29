package org.sharad.velvetinvestment.features.goals.data.mapper

import org.sharad.velvetinvestment.features.bottomNavigation.domain.models.GoalsSummaryDomain
import org.sharad.velvetinvestment.shared.data.remote.model.userdata.UserGoal
import org.sharad.velvetinvestment.features.goals.data.remote.model.usergoal.UserGoalHoldingDto
import org.sharad.velvetinvestment.features.goals.data.remote.model.usergoal.UserGoalRetirementDetailsDto
import org.sharad.velvetinvestment.features.goals.domain.models.GoalHoldingDomain
import org.sharad.velvetinvestment.shared.domain.GoalType
import org.sharad.velvetinvestment.features.goals.data.remote.model.calculate.GoalCalculationDto
import org.sharad.velvetinvestment.features.goals.data.remote.model.config.GoalConfigDto
import org.sharad.velvetinvestment.features.goals.domain.models.GoalCalculationDomain
import org.sharad.velvetinvestment.features.goals.domain.models.RetirementProjection
import org.sharad.velvetinvestment.features.goals.domain.models.GoalConfigDomain
import org.sharad.velvetinvestment.features.goals.domain.models.GoalDomain
import org.sharad.velvetinvestment.features.goals.domain.models.goalOptionFor
import org.sharad.velvetinvestment.features.goals.domain.models.toProgressPercent

/**
 * The money and rate fields arrive as JSON strings; a value that will not parse is treated as
 * absent rather than as zero, so a malformed projection shows as missing instead of as a goal
 * that needs nothing.
 */
private fun String?.toAmount(): Double? = this?.toDoubleOrNull()

fun UserGoal.toDomain(): GoalDomain = GoalDomain(
    id = id,
    userId = user_id.orEmpty(),
    goalTypeId = goal_type_id,
    goalType = GoalType.fromId(goal_type_id),
    goalName = goal_name.orEmpty(),
    childName = child_name,
    childAge = child_age,
    assetSubtype = asset_subtype,
    yearsRemaining = years_remaining ?: 0,
    targetDate = target_date,
    currentCost = current_cost.toAmount(),
    targetAmount = target_amount.toAmount(),
    currentSavings = current_savings.toAmount() ?: 0.0,
    inflationRate = inflation_rate.toAmount(),
    expectedReturnRate = expected_return_rate.toAmount(),
    futureTargetAmount = future_target_amount.toAmount() ?: 0.0,
    fvCurrentSavings = fv_current_savings.toAmount() ?: 0.0,
    netRequiredCorpus = net_required_corpus.toAmount() ?: 0.0,
    requiredMonthlySip = required_monthly_sip.toAmount() ?: 0.0,
    requiredLumpsumToday = required_lumpsum_today.toAmount() ?: 0.0,
    status = status ?: GoalDomain.ACTIVE,
    calculationVersion = calculation_version,
    createdAt = createdAt,
    updatedAt = updatedAt,
    progressPercent = (progress_percent ?: 0.0).toProgressPercent(),
    holdings = holdings.map { it.toDomain() },
    totalHoldingsValue = total_holdings_value
        ?: holdings.sumOf { it.current_value.toAmount() ?: 0.0 },
    totalCurrentValue = total_current_value ?: 0.0,
    retirement = retirement_details?.toProjection(yearsRemaining = years_remaining)
)

/**
 * A saved retirement goal's projection, in the same shape `/user-goal/calculate` gives the
 * create screen, so both show it with [RetirementProjection]'s one card. `retirement_details`
 * carries no `years_to_retirement`: the goal's own `years_remaining` is that figure, with the
 * age gap as a fallback.
 */
private fun UserGoalRetirementDetailsDto.toProjection(yearsRemaining: Int?): RetirementProjection {
    val currentAge = current_age ?: 0
    val retirementAge = retirement_age ?: 0
    return RetirementProjection(
        currentAge = currentAge,
        retirementAge = retirementAge,
        planUntilAge = plan_until_age ?: 0,
        yearsToRetirement = yearsRemaining ?: (retirementAge - currentAge).coerceAtLeast(0),
        monthlyCostAtRetirement = monthly_cost_at_retirement ?: 0.0,
        targetCorpus = target_retirement_corpus ?: 0.0,
        fvExistingSavings = fv_existing_savings ?: 0.0,
        remainingCorpusToBuild = remaining_corpus_to_build ?: 0.0,
        totalMonthlySip = total_monthly_sip ?: 0.0,
        additionalLumpsumToday = additional_lumpsum_today ?: 0.0,
        monthlyLifestyleExpense = monthly_lifestyle_expense,
        preRetirementReturn = pre_retirement_return,
        postRetirementReturn = post_retirement_return,
        inflationBeforeRetirement = inflation_before_retirement
    )
}

/**
 * The scheme's own name beats the folio's shouted one (`INVESCO INDIA SMALL CAP FUND - REGULAR
 * GROWTH`), and its published NAV is the one the rest of the app shows.
 */
fun UserGoalHoldingDto.toDomain(): GoalHoldingDomain = GoalHoldingDomain(
    holdingId = id,
    fundName = mf_product?.name?.takeIf { it.isNotBlank() } ?: fund_name.orEmpty(),
    folioNumber = folio_number.orEmpty(),
    units = units.toAmount() ?: 0.0,
    nav = nav.toAmount() ?: mf_product?.latest_nav.toAmount() ?: 0.0,
    currentValue = current_value.toAmount() ?: 0.0,
    imageUrl = mf_product?.img_url
)

/**
 * A goal as a list card: "current / target", where current is the goal's
 * [GoalDomain.totalCurrentValue] and target is [GoalDomain.progressTargetAmount].
 */
fun GoalDomain.toSummary(): GoalsSummaryDomain = GoalsSummaryDomain(
    goalId = id,
    goalTypes = goalOptionFor(goalTypeId, displayName),
    title = displayName,
    amount = totalCurrentValue.toLong(),
    targetAmount = progressTargetAmount.toLong(),
    progressPercent = progressPercent,
    requiredMonthlySip = requiredMonthlySip,
    yearsRemaining = yearsRemaining
)

fun GoalConfigDto.toDomain(): GoalConfigDomain = GoalConfigDomain(
    id = id,
    goalTypeId = goal_type_id,
    name = name,
    purpose = purpose,
    calculationMode = calculation_mode,
    inflationRate = inflation_rate,
    expectedReturnRate = expected_return_rate,
    minYears = min_years,
    maxYears = max_years,
    tenureSuggestions = tenure_suggestions,
    costChips = cost_chips,
    assetSubtypes = asset_subtypes.orEmpty(),
    configVersion = config_version,
    isVelvet = is_velvet
)

fun GoalCalculationDto.toDomain(): GoalCalculationDomain =
    if (years_to_retirement != null) toRetirementDomain() else GoalCalculationDomain(
    goalTypeId = goal_type_id,
    yearsRemaining = years_remaining,
    currentCost = current_cost,
    targetAmount = target_amount,
    currentSavings = current_savings,
    inflationRateUsed = inflation_rate_used,
    expectedReturnRateUsed = expected_return_rate_used,
    futureTargetAmount = future_target_amount,
    fvCurrentSavings = fv_current_savings,
    netRequiredCorpus = net_required_corpus,
    requiredMonthlySip = required_monthly_sip,
    requiredLumpsumToday = required_lumpsum_today
)

/**
 * Retirement's projection, fitted to the shared shape: the corpus to retire with is the target
 * (shown like "Build My Savings"' fixed corpus), dated at the retirement year.
 */
private fun GoalCalculationDto.toRetirementDomain(): GoalCalculationDomain {
    val corpus = target_retirement_corpus ?: 0.0
    return GoalCalculationDomain(
        goalTypeId = goal_type_id,
        yearsRemaining = years_to_retirement ?: 0,
        currentCost = null,
        targetAmount = corpus,
        currentSavings = 0.0,
        inflationRateUsed = inflation_before_used,
        expectedReturnRateUsed = pre_retirement_return_used,
        futureTargetAmount = corpus,
        fvCurrentSavings = fv_existing_savings ?: 0.0,
        netRequiredCorpus = remaining_corpus_to_build ?: 0.0,
        requiredMonthlySip = total_monthly_sip ?: 0.0,
        requiredLumpsumToday = additional_lumpsum_today ?: 0.0,
        retirement = RetirementProjection(
            currentAge = current_age ?: 0,
            retirementAge = retirement_age ?: 0,
            planUntilAge = plan_until_age ?: 0,
            yearsToRetirement = years_to_retirement ?: 0,
            monthlyCostAtRetirement = monthly_cost_at_retirement ?: 0.0,
            targetCorpus = corpus,
            fvExistingSavings = fv_existing_savings ?: 0.0,
            remainingCorpusToBuild = remaining_corpus_to_build ?: 0.0,
            totalMonthlySip = total_monthly_sip ?: 0.0,
            additionalLumpsumToday = additional_lumpsum_today ?: 0.0,
            preRetirementReturn = pre_retirement_return_used,
            inflationBeforeRetirement = inflation_before_used
        )
    )
}
