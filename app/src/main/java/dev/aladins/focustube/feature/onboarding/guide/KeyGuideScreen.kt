package dev.aladins.focustube.feature.onboarding.guide

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.PreviewLightDark
import androidx.compose.ui.unit.Dp
import dev.aladins.focustube.R
import dev.aladins.focustube.core.designsystem.components.FtButtonSize
import dev.aladins.focustube.core.designsystem.components.FtTextButton
import dev.aladins.focustube.core.designsystem.components.FtTopBar
import dev.aladins.focustube.core.designsystem.components.InfoBox
import dev.aladins.focustube.core.designsystem.components.PrimaryButton
import dev.aladins.focustube.core.designsystem.components.SecondaryButton
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme
import dev.aladins.focustube.domain.model.ApiKey

/**
 * How to get a key (23): title, the button that opens the right web page, numbered steps (one line
 * and a picture each, some with their own page), the cost note, and "Paste your key". Stateless.
 */
@Composable
fun KeyGuideScreen(
    guide: KeyGuide,
    onBack: () -> Unit,
    onOpenPage: (String) -> Unit,
    onPasteKey: () -> Unit,
    modifier: Modifier = Modifier
) {
    val spacing = FocusTubeTheme.spacing
    Column(modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        FtTopBar(title = stringResource(guide.title), onBack = onBack)
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = spacing.screenHorizontal, vertical = spacing.sm)
        ) {
            PrimaryButton(
                text = stringResource(guide.openLabel),
                onClick = { onOpenPage(guide.url) },
                modifier = Modifier.fillMaxWidth()
            )
            guide.steps.forEachIndexed { i, step ->
                Spacer(Modifier.height(spacing.xxl))
                StepItem(number = i + 1, step = step, onOpenPage = onOpenPage)
            }
            Spacer(Modifier.height(spacing.xxl))
            InfoBox(text = stringResource(guide.cost))
            Spacer(Modifier.height(spacing.xl))
            SecondaryButton(
                text = stringResource(R.string.guide_paste),
                onClick = onPasteKey,
                size = FtButtonSize.Large,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(spacing.xxl))
        }
    }
}

@Composable
private fun StepItem(number: Int, step: GuideStep, onOpenPage: (String) -> Unit) {
    val spacing = FocusTubeTheme.spacing
    Text(
        text = stringResource(R.string.guide_step_number, number),
        style = FocusTubeTheme.typography.mono,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.semantics { heading() }
    )
    Spacer(Modifier.height(spacing.xs))
    Text(
        text = stringResource(step.text),
        style = FocusTubeTheme.typography.body,
        color = MaterialTheme.colorScheme.onBackground
    )
    step.link?.let { url ->
        FtTextButton(text = stringResource(R.string.guide_open_page), onClick = { onOpenPage(url) })
    }
    Spacer(Modifier.height(spacing.sm))
    Image(
        painter = painterResource(step.picture),
        contentDescription = stringResource(R.string.guide_picture_description),
        contentScale = ContentScale.FillWidth,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(FocusTubeTheme.shapes.card)
                .border(Dp.Hairline, MaterialTheme.colorScheme.outline, FocusTubeTheme.shapes.card)
    )
}

@PreviewLightDark
@Composable
private fun KeyGuideScreenPreview() {
    FocusTubeTheme { KeyGuideScreen(keyGuide(ApiKey.YouTube), {}, {}, {}) }
}
