package com.docvault.feature.settings.ui

import androidx.annotation.RawRes
import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.docvault.R
import com.docvault.core.designsystem.component.DocVaultTopBar
import com.docvault.core.designsystem.component.rememberDocVaultTopBarScrollBehavior
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** License families of the bundled libraries; [text] is the full license in `res/raw`. */
private enum class License(@param:StringRes val label: Int, @param:RawRes val text: Int?) {
    APACHE_2_0(R.string.license_apache_2_0, R.raw.license_apache_2_0),
    SQLCIPHER(R.string.license_bsd_sqlcipher, R.raw.license_sqlcipher),
    OFL_OUTFIT(R.string.license_ofl_1_1, R.raw.license_ofl_outfit),
    OFL_WORK_SANS(R.string.license_ofl_1_1, R.raw.license_ofl_work_sans),
    PUBLIC_DOMAIN(R.string.license_public_domain, null),
    /** Proprietary; its terms are not shipped in the APK (they live on Google's site). */
    GOOGLE_PLAY_SERVICES(R.string.license_google_play_services, null),
}

/** A bundled library. Names and authors are proper names, so they are not translated. */
private data class OpenSourceLibrary(val name: String, val author: String, val license: License)

/** Everything shipped inside the APK (direct dependencies and notable transitive ones). */
private val LIBRARIES = listOf(
    OpenSourceLibrary("Android Jetpack (AndroidX): Core, Activity, Fragment, Compose, Material 3, Lifecycle, Navigation, Room, WorkManager, DataStore, Biometric, Hilt integration", "The Android Open Source Project", License.APACHE_2_0),
    OpenSourceLibrary("Material Icons", "Google LLC", License.APACHE_2_0),
    OpenSourceLibrary("Dagger / Hilt", "The Dagger Authors", License.APACHE_2_0),
    OpenSourceLibrary("Kotlin Standard Library, kotlinx.coroutines, kotlinx.serialization", "JetBrains s.r.o. and Kotlin Programming Language contributors", License.APACHE_2_0),
    OpenSourceLibrary("Coil", "Coil Contributors", License.APACHE_2_0),
    OpenSourceLibrary("Okio", "Square, Inc.", License.APACHE_2_0),
    OpenSourceLibrary("Guava: ListenableFuture", "The Guava Authors", License.APACHE_2_0),
    OpenSourceLibrary("SQLCipher for Android", "Zetetic LLC", License.SQLCIPHER),
    OpenSourceLibrary("SQLite", "D. Richard Hipp and contributors", License.PUBLIC_DOMAIN),
    // Section 15: Midnight Vault typefaces.
    OpenSourceLibrary("Outfit (typeface)", "The Outfit Project Authors", License.OFL_OUTFIT),
    OpenSourceLibrary("Work Sans (typeface)", "The Work Sans Project Authors", License.OFL_WORK_SANS),
    // Section 9 (D55): the document scanner and what it brings along.
    OpenSourceLibrary("Firebase Components, Firebase Encoders, Google Android Data Transport", "Google LLC", License.APACHE_2_0),
    OpenSourceLibrary("ML Kit Document Scanner, Google Play services client libraries", "Google LLC", License.GOOGLE_PLAY_SERVICES),
    // Section 12 (D96): text recognition, model bundled in the app.
    OpenSourceLibrary("ML Kit Text Recognition", "Google LLC", License.GOOGLE_PLAY_SERVICES),
)

/** Settings → About → Open-source licenses. Works offline: license texts ship in the APK. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    var shown by rememberSaveable { mutableStateOf<License?>(null) }
    val scrollBehavior = rememberDocVaultTopBarScrollBehavior()
    Scaffold(
        modifier = modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            DocVaultTopBar(
                title = stringResource(R.string.licenses_title),
                scrollBehavior = scrollBehavior,
                onBack = onBack,
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item {
                Text(
                    text = stringResource(R.string.licenses_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
            items(LIBRARIES) { library ->
                ListItem(
                    headlineContent = { Text(library.name) },
                    supportingContent = {
                        Column {
                            Text(library.author)
                            Text(stringResource(library.license.label), color = MaterialTheme.colorScheme.primary)
                        }
                    },
                    modifier = if (library.license.text != null) {
                        Modifier.clickable(role = Role.Button) { shown = library.license }
                    } else {
                        Modifier
                    },
                )
                HorizontalDivider()
            }
        }
    }

    shown?.let { license -> LicenseTextDialog(license, onDismiss = { shown = null }) }
}

@Composable
private fun LicenseTextDialog(license: License, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text by produceState("", license) {
        val raw = license.text ?: return@produceState
        value = withContext(Dispatchers.IO) {
            context.resources.openRawResource(raw).bufferedReader().use { it.readText() }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(license.label)) },
        text = {
            SelectionContainer {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_ok)) }
        },
    )
}
