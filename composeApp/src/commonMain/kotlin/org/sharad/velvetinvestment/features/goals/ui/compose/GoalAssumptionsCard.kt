package org.sharad.velvetinvestment.features.goals.ui.compose

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.sharad.emify.core.ui.theme.titleColor
import org.sharad.velvetinvestment.features.goals.ui.viewmodels.ProjectedImpactUiData
import org.sharad.velvetinvestment.shared.genericDropShadow
import org.sharad.velvetinvestment.shared.theme.Poppins
import org.sharad.velvetinvestment.shared.theme.VelvetTheme
import org.sharad.velvetinvestment.shared.theme.subHeading
import org.sharad.velvetinvestment.shared.theme.titlesStyle
import kotlin.math.roundToLong

/**
 * The assumptions a goal's projection rests on, and a line on how it was worked out. Retirement
 * shows its own rates (before and after retiring, and how long the plan runs); every other type
 * shows its inflation and return. Rates are the goal's own, as the server stored them; a rate the
 * server did not send is left out rather than shown as 0%.
 */
@Composable
fun GoalAssumptionsCard(
    data: ProjectedImpactUiData,
    modifier: Modifier = Modifier
) {
    val retirement = data.retirement
    val rows: List<Pair<String, String>>
    val title: String
    val explanation: String

    if (retirement != null) {
        title = "Retirement Assumptions"
        rows = listOfNotNull(
            (retirement.inflationBeforeRetirement ?: data.inflationRate)
                ?.let { "Inflation rate" to it.asRatePerAnnum() },
            (retirement.preRetirementReturn ?: data.expectedReturnRate)
                ?.let { "Pre-retirement returns" to it.asRatePerAnnum() },
            retirement.postRetirementReturn?.let { "Post-retirement returns" to it.asRatePerAnnum() },
            retirement.planUntilAge.takeIf { it > 0 }?.let { "Life expectancy" to "$it years" }
        )
        explanation = "Your retirement corpus is calculated using your monthly expenses, " +
            "retirement age, inflation, existing savings and expected investment returns."
    } else {
        title = "Goal Assumptions"
        rows = listOfNotNull(
            // "Build My Savings" names its corpus directly, so it has no inflation to show.
            data.inflationRate?.takeUnless { data.isFixedCorpus }
                ?.let { "Inflation rate" to it.asRatePerAnnum() },
            data.expectedReturnRate?.let { "Expected returns" to it.asRatePerAnnum() },
            // The server sizes a flat SIP: no goal API carries a step-up.
            "Annual SIP step-up" to "0%"
        )
        explanation =
            "Your goal amount is adjusted for inflation. The required monthly investment is " +
                "calculated using your target duration, existing savings and expected returns."

    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .genericDropShadow(RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(Color.White)
            .padding(20.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = title,
                style = subHeading,
                fontFamily = Poppins,
                color = Color.Black,
                fontWeight = FontWeight.SemiBold
            )

            HorizontalDivider(color = titleColor.copy(alpha = 0.2f))

            rows.forEach { (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(text = label, style = titlesStyle, fontFamily = Poppins, color = titleColor)
                    Text(
                        text = value,
                        style = titlesStyle,
                        fontFamily = Poppins,
                        color = Color.Black,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            HorizontalDivider(color = titleColor.copy(alpha = 0.2f))

            Text(
                text = "How is it calculated?",
                style = titlesStyle,
                fontFamily = Poppins,
                color = Color.Black,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = explanation,
                style = titlesStyle,
                fontFamily = Poppins,
                color = Color.Black
            )
            Text(
                text = "Projections are indicative. Actual returns may vary.",
                style = titlesStyle.copy(fontSize = 11.sp),
                fontFamily = Poppins,
                color = titleColor
            )
        }
    }
}

/** A stored fraction as a yearly rate: 0.06 → "6% p.a.", 0.075 → "7.5% p.a.". */
private fun Double.asRatePerAnnum(): String {
    val hundredths = (this * 10_000).roundToLong()
    val whole = hundredths / 100
    val fraction = hundredths % 100
    val percent = when {
        fraction == 0L -> "$whole"
        fraction % 10 == 0L -> "$whole.${fraction / 10}"
        else -> "$whole.${fraction.toString().padStart(2, '0')}"
    }
    return "$percent% p.a."
}

@Preview(showBackground = true)
@Composable
private fun GoalAssumptionsCardPreview() {
    VelvetTheme {
        Box(modifier = Modifier.padding(16.dp)) {
            GoalAssumptionsCard(
                data = ProjectedImpactUiData(
                    goalId = "goal",
                    goalTypeId = 4,
                    goalName = "My New Car",
                    goalTypeName = "Buy a Vehicle",
                    todaysCost = 1_000_000.0,
                    futureValue = 1_276_281.56,
                    currentSavings = 0.0,
                    fvCurrentSavings = 0.0,
                    netRequiredCorpus = 1_276_281.56,
                    monthlySip = 14_401.77,
                    lumpsumToday = 692_470.43,
                    yearsRemaining = 5,
                    targetYear = 2031,
                    progressPercent = 0,
                    currentValue = 0.0,
                    progressTargetAmount = 1_276_281.56,
                    feasibilityScore = 0f,
                    increasedBy = 276_281.56,
                    isFixedCorpus = false,
                    holdings = emptyList(),
                    inflationRate = 0.06,
                    expectedReturnRate = 0.12
                )
            )
        }
    }
}
