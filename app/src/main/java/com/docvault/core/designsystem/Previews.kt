package com.docvault.core.designsystem

import android.content.res.Configuration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview

/**
 * Light / dark at font scale 1.0 and 1.5. FLAG_SECURE makes emulator screenshots black, so every
 * reworked component has these previews (section 10). Colors are the app's own (dynamic color off).
 */
@Preview(name = "Light", showBackground = true)
@Preview(name = "Dark", showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)
@Preview(name = "Light · 1.5×", showBackground = true, fontScale = 1.5f)
@Preview(name = "Dark · 1.5×", showBackground = true, fontScale = 1.5f, uiMode = Configuration.UI_MODE_NIGHT_YES)
annotation class ThemePreviews

/** Wraps preview content in the app theme (dynamic color off) on the theme's surface. */
@Composable
fun PreviewSurface(content: @Composable () -> Unit) {
    DocVaultTheme(dynamicColor = false) {
        Surface(color = MaterialTheme.colorScheme.surface, content = content)
    }
}
