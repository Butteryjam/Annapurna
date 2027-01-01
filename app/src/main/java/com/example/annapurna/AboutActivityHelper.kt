package com.example.annapurna

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.ViewCompositionStrategy

object AboutActivityHelper {
    @JvmStatic
    fun setupComposeView(
        composeView: ComposeView,
        versionName: String,
        onBackClick: Runnable,
        onViewLicenseClick: Runnable,
        onViewSourceCodeClick: Runnable,
        onCreatorCreditClick: Runnable
    ) {
        composeView.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
        composeView.setContent {
            AnnapurnaComposeTheme {
                AboutScreen(
                    versionName = versionName,
                    onBackClick = { onBackClick.run() },
                    onViewLicenseClick = { onViewLicenseClick.run() },
                    onViewSourceCodeClick = { onViewSourceCodeClick.run() },
                    onCreatorCreditClick = { onCreatorCreditClick.run() }
                )
            }
        }
    }
}

@Composable
private fun AnnapurnaComposeTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val darkTheme = isSystemInDarkTheme()
    val colorScheme = remember(context, darkTheme) {
        val primary = Color(ThemeHelper.resolveColorAttr(context, R.attr.kitchenPrimary))
        val accent = Color(ThemeHelper.resolveColorAttr(context, R.attr.kitchenAccent))
        val background = Color(ThemeHelper.resolveColorAttr(context, R.attr.kitchenBg))
        val onBackground = Color(ThemeHelper.resolveColorAttr(context, R.attr.kitchenTextMain))
        val onSurfaceVariant = Color(
            ThemeHelper.resolveColorAttr(context, R.attr.kitchenTextSecondary)
        )
        val surface = Color(ThemeHelper.resolveColorAttr(context, R.attr.kitchenSurface))
        val surfaceVariant = Color(
            ThemeHelper.resolveColorAttr(context, R.attr.kitchenSurfaceTonal)
        )
        val outline = Color(ThemeHelper.resolveColorAttr(context, R.attr.kitchenOutline))
        val primaryContainer = Color(
            ThemeHelper.resolveColorAttr(context, R.attr.kitchenPrimaryContainer)
        )
        val onPrimaryContainer = Color(
            ThemeHelper.resolveColorAttr(context, R.attr.kitchenOnPrimaryContainer)
        )

        if (darkTheme) {
            darkColorScheme(
                primary = primary,
                onPrimary = Color.White,
                secondary = accent,
                onSecondary = Color.White,
                tertiary = accent,
                background = background,
                onBackground = onBackground,
                surface = surface,
                onSurface = onBackground,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onSurfaceVariant,
                outline = outline,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondaryContainer = primaryContainer,
                onSecondaryContainer = onPrimaryContainer
            )
        } else {
            lightColorScheme(
                primary = primary,
                onPrimary = Color.White,
                secondary = accent,
                onSecondary = Color.White,
                tertiary = accent,
                background = background,
                onBackground = onBackground,
                surface = surface,
                onSurface = onBackground,
                surfaceVariant = surfaceVariant,
                onSurfaceVariant = onSurfaceVariant,
                outline = outline,
                primaryContainer = primaryContainer,
                onPrimaryContainer = onPrimaryContainer,
                secondaryContainer = primaryContainer,
                onSecondaryContainer = onPrimaryContainer
            )
        }
    }
    MaterialTheme(colorScheme = colorScheme, content = content)
}
