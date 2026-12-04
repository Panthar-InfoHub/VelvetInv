package org.sharad.velvetinvestment.features.webview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import org.sharad.velvetinvestment.domain.webview.WebViewConfig

@Composable
fun UpiPaymentWebViewScreen(
    config: WebViewConfig,
    onAppLinkCaught: (String) -> Unit,
    onExitUrlReached: (String) -> Unit,
    onBackClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val currentOnAppLinkCaught by rememberUpdatedState(onAppLinkCaught)
    val currentOnExitUrlReached by rememberUpdatedState(onExitUrlReached)
    val currentOnBackClick by rememberUpdatedState(onBackClick)

    var finished by remember { mutableStateOf(false) }

    fun finish(action: () -> Unit) {
        if (!finished) {
            finished = true
            action()
        }
    }

    WebViewScreen(
        config = config,
        onExitUrlReached = { url -> finish { currentOnExitUrlReached(url) } },
        onBackClick = { finish { currentOnBackClick() } },
        // This page only exists to produce the UPI app link; once it has, the page is done. It is
        // closed and the link handed back, so the caller opens the app and the user returns to
        // the caller — not to a blank web view. Reporting "opened" keeps WebViewScreen from
        // showing its own app-not-installed error; the caller reports that if it happens.
        openExternalApp = { url ->
            finish { currentOnAppLinkCaught(url) }
            true
        },
        modifier = modifier
    )
}
