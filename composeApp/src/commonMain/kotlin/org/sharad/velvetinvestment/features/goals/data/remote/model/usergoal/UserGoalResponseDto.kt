package org.sharad.velvetinvestment.features.goals.data.remote.model.usergoal

import kotlinx.serialization.Serializable
import org.sharad.velvetinvestment.shared.data.remote.model.userdata.UserGoal

/** `GET /user-goal/` */
@Serializable
data class UserGoalsListDto(
    val success: Boolean = false,
    val message: String = "",
    val `data`: List<UserGoal> = emptyList()
)

/** `GET /user-goal/{id}`, and the echo of a successful `POST /user-goal/`. */
@Serializable
data class UserGoalDto(
    val success: Boolean = false,
    val message: String = "",
    val `data`: UserGoal
)

/**
 * One holding mapped to a goal, as `GET /user-goal/{id}` returns it under `holdings`.
 *
 * [id] is the holding's own id — the value `/user-goal/map` and `/user-goal/remove` are keyed by.
 * Money, units and NAV arrive as JSON strings (Postgres numerics) and are parsed in the mapper.
 */
@Serializable
data class UserGoalHoldingDto(
    val id: String,
    val user_id: String? = null,
    val mf_investment_account: String? = null,
    val folio_number: String? = null,
    val isin: String? = null,
    val fund_name: String? = null,
    val mf_product_id: String? = null,
    val user_goal_id: String? = null,
    val units: String? = null,
    val redeemable_units: String? = null,
    val nav: String? = null,
    val nav_as_on: String? = null,
    val invested_amount: String? = null,
    val current_value: String? = null,
    val unrealized_gain: String? = null,
    val absolute_return: String? = null,
    val avg_nav: String? = null,
    val xirr: String? = null,
    val synced_at: String? = null,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val mf_product: UserGoalMfProductDto? = null
)

/** The scheme behind a holding: the name and logo worth showing, rather than the folio's own. */
@Serializable
data class UserGoalMfProductDto(
    val id: String? = null,
    val name: String? = null,
    val isin: String? = null,
    val img_url: String? = null,
    val latest_nav: String? = null,
    val latest_nav_date: String? = null
)

/**
 * A retirement goal's own projection, as `GET /user-goal/{id}` returns it under
 * `retirement_details` (`null` for other goal types). Unlike the goal's top-level money fields,
 * these arrive as JSON numbers. Only the fields the app reads are declared.
 */
@Serializable
data class UserGoalRetirementDetailsDto(
    val current_age: Int? = null,
    val retirement_age: Int? = null,
    val plan_until_age: Int? = null,
    val retirement_date: String? = null,
    val monthly_lifestyle_expense: Double? = null,
    /** Rates as fractions: 0.1 is 10%. */
    val pre_retirement_return: Double? = null,
    val post_retirement_return: Double? = null,
    val inflation_before_retirement: Double? = null,
    val monthly_cost_at_retirement: Double? = null,
    val target_retirement_corpus: Double? = null,
    val fv_existing_savings: Double? = null,
    val remaining_corpus_to_build: Double? = null,
    val total_monthly_sip: Double? = null,
    val additional_lumpsum_today: Double? = null
)
