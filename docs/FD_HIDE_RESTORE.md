# Fixed Deposit: temporarily hidden, and how to restore it (Velvet)

**Hidden on:** 2026-11-20
**Why:** FD is switched off for users for now. Nothing was deleted. Code is commented out, and the
FD list route shows a "Coming Soon" screen instead.

Every change carries a `// FD-HIDDEN:` marker. To find them all:

```sh
grep -rn "FD-HIDDEN" composeApp/src
```

All paths below are relative to
`composeApp/src/commonMain/kotlin/org/sharad/velvetinvestment/`.

---

## 1. FD list route → Coming Soon screen

**File:** `shared/Navigation/FdNavigation.kt`, inside `composable<Route.FixedDepositSearchResult>`

Every way into FD opens this route: the Explore tab's "Fixed Deposits" card, Home's `navigateToFD`,
the MF search's "Book FD", and the Portfolio FD empty-state button. Swapping the route's content
covers all of them, so none of those call sites changed.

**Restore:**
1. Delete the `ComingSoonScreen(title = "Fixed Deposit", onBack = ...)` call.
2. Uncomment the original block below it (`val vm: ExploreFdViewModel = koinViewModel()` through
   `FDSearchScreenRoot(...)`).
3. Remove the `import org.sharad.velvetinvestment.shared.compose.ComingSoonScreen` line if nothing
   else uses it.

**New file (keep or delete):** `shared/compose/ComingSoonScreen.kt` is a generic, reusable screen
with a back button, the app logo (as in the loader) and "Coming Soon / This feature is coming soon". Nothing
depends on it once step 1 is undone.

## 2. Explore tab: FD top picks UI

**File:** `features/bottomNavigation/ui/compose/ExploreFundsScreen.kt`

- In `ExploreFundsContent`, the `if (uiState.fixedDepositList.isNotEmpty()) { ... }` block (the
  "Top Picks Fixed Deposit" header and its rows) is commented out.
- The `private fun TopPickFixedDepositRow(...)` composable is commented out.

**Restore:** uncomment both blocks (remove one leading `//` per line) and delete the `FD-HIDDEN`
comment lines. The imports (`AsyncImage`, `fd_placeholder`, `FixedTopPicksUiModel`) were left in
place, so no import changes are needed.

> Note: `composeApp/later/.../presentation/explorefunds/compose/ExploreFundScreen.kt` is the old,
> uncompiled version of this screen and was **not** touched.

## 3. Explore tab: FD top picks load (ViewModel)

**File:** `features/bottomNavigation/ui/viewmodels/ExploreFundsViewModel.kt`, `loadData()`

`loadData()` loads MF and FD top picks together, and it runs on `init` and on retry
(`LoadInitialData`). Only the FD part of it is commented out, so MF top picks still load:
- `val fdDeferred = async { getFixedDepositTopPicksUseCase() }`
- `val fdResponse = fdDeferred.await()`
- the whole `fdResponse.onSuccess { ... }.onError { ... }` chain

Everything else in the VM is untouched. The use case is still injected, `fixedDeposits` is still
declared, and the FD events and effects are still there.

**Restore:** uncomment the three blocks. One line in the chain already read
`//                    SnackBarController.showError(...)` and now reads `////...`. Remove one
`//` per line and it goes back to its original single `//`.

## 4. Portfolio: FD tab removed from the tab bar

**File:** `features/portfolio/ui/models/SelectedPortfolio.kt`

```kotlin
// val tabs = listOf(Dashboard, MutualFunds, ActiveSIP, FixedDeposits)
val tabs = listOf(Dashboard, MutualFunds, ActiveSIP)
```

The pager's page count and the tab switcher both read `tabs`, so the FD page is gone. The
`FixedDeposits` object and its `label()` are kept. In `PortfolioScreen.kt` the pager's
`3 -> FixedDepositPortfolio(...)` branch is unchanged and simply can't be reached now.

**Restore:** delete the 3-tab line and uncomment the 4-tab line.

## 5. Portfolio: FD listing on the Dashboard tab

**File:** `features/portfolio/ui/screens/PortfolioScreen.kt`, `DashboardPortfolio(...)`

The `if (fixedDeposits.isNotEmpty()) { ... }` block (the "Fixed Deposits" header with its see-all
arrow, plus the first two `FixedDepositCard`s) is commented out. The function's parameters
(`fixedDeposits`, `onSeeAllFD`, `onFDClick`) are unchanged.

**Restore:** uncomment the block. Do this together with step 4, because the block's arrow scrolls
to the FD tab.

**Left as is (still shows FD figures):** `TotalInvestmentCard`'s allocation bar and the
"Fixed Deposits (x%)" legend.

---

## Quick restore checklist

- [ ] `FdNavigation.kt`: remove `ComingSoonScreen(...)`, uncomment the original route body
- [ ] `ExploreFundsScreen.kt`: uncomment the FD top-picks block and `TopPickFixedDepositRow`
- [ ] `ExploreFundsViewModel.kt`: uncomment `fdDeferred`, `fdResponse` and the `fdResponse` chain
- [ ] `SelectedPortfolio.kt`: restore the 4-tab list
- [ ] `PortfolioScreen.kt`: uncomment the Dashboard FD block
- [ ] `grep -rn "FD-HIDDEN" composeApp/src` returns nothing
- [ ] Optionally delete `shared/compose/ComingSoonScreen.kt` and this doc
