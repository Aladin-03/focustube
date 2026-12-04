package dev.aladins.focustube.feature.onboarding.guide

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import dev.aladins.focustube.domain.model.ApiKey

/**
 * Entry point for a guide (23). It shows bundled text and pictures only (no view model, nothing
 * loaded); web pages open in the browser.
 */
@Composable
fun KeyGuideRoute(key: ApiKey, onBack: () -> Unit, onPasteKey: () -> Unit, modifier: Modifier = Modifier) {
    val uriHandler = LocalUriHandler.current
    KeyGuideScreen(
        guide = keyGuide(key),
        onBack = onBack,
        onOpenPage = { url -> runCatching { uriHandler.openUri(url) } },
        onPasteKey = onPasteKey,
        modifier = modifier
    )
}
