package dev.aladins.focustube.core.designsystem.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import dev.aladins.focustube.core.designsystem.icons.FocusTubeIcons
import dev.aladins.focustube.core.designsystem.theme.FocusTubeTheme

/** FocusTube's mark: the launcher symbol, white on a pine circle (Welcome and the keys welcome). */
@Composable
fun LogoMark(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.size(56.dp).background(MaterialTheme.colorScheme.primary, FocusTubeTheme.shapes.pill),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(FocusTubeIcons.LogoMark),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.size(56.dp)
        )
    }
}
