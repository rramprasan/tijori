package com.docvault.core.scanner

import android.app.Activity
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import androidx.activity.result.ActivityResult
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.tasks.Task
import com.google.mlkit.vision.documentscanner.GmsDocumentScannerOptions
import com.google.mlkit.vision.documentscanner.GmsDocumentScanning
import com.google.mlkit.vision.documentscanner.GmsDocumentScanningResult
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * What the scanner returned: one JPEG per page and, for the same pages, one PDF.
 * The URIs point at the scanner's temporary output; stage them right away and never keep them.
 */
data class ScanResult(
    val pageUris: List<Uri>,
    val pdfUri: Uri?,
)

/**
 * Wrapper around the ML Kit Document Scanner (section 9, D55). The scanner screen (edge
 * detection, crop, filters, several pages) runs on the device inside Google Play services;
 * Tijori needs no CAMERA or INTERNET permission for it.
 *
 * Phones without Play services (Huawei, de-Googled) report [isAvailable] = false, and the UI
 * keeps the plain "Take photo" flow.
 */
@Singleton
class DocumentScanner @Inject constructor(
    @param:ApplicationContext private val context: Context,
) {
    private val client by lazy {
        GmsDocumentScanning.getClient(
            GmsDocumentScannerOptions.Builder()
                .setScannerMode(GmsDocumentScannerOptions.SCANNER_MODE_FULL)
                .setGalleryImportAllowed(true)
                .setPageLimit(PAGE_LIMIT)
                .setResultFormats(
                    GmsDocumentScannerOptions.RESULT_FORMAT_JPEG,
                    GmsDocumentScannerOptions.RESULT_FORMAT_PDF,
                )
                .build(),
        )
    }

    /** True when Google Play services is installed and usable, so the scanner can be offered. */
    fun isAvailable(): Boolean = try {
        GoogleApiAvailability.getInstance().isGooglePlayServicesAvailable(context) == ConnectionResult.SUCCESS
    } catch (_: Exception) {
        false
    }

    /**
     * The intent that opens the scanner screen, for `StartIntentSenderForResult`. Null when the
     * scanner can't start (no Play services, the scanner module isn't ready yet, too little memory).
     * The first call may make Play services download the scanner module.
     */
    suspend fun startIntent(activity: Activity): IntentSender? {
        if (!isAvailable()) return null
        return try {
            client.getStartScanIntent(activity).awaitOrNull()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Reads the scanner's result. Null when the user cancelled or nothing came back.
     */
    fun parseResult(result: ActivityResult): ScanResult? {
        if (result.resultCode != Activity.RESULT_OK) return null
        val scanning = try {
            GmsDocumentScanningResult.fromActivityResultIntent(result.data)
        } catch (_: Exception) {
            null
        } ?: return null
        val pages = scanning.pages.orEmpty().map { it.imageUri }
        if (pages.isEmpty()) return null
        return ScanResult(pageUris = pages, pdfUri = scanning.pdf?.uri)
    }

    /** Resolves a Play services [Task] without the extra coroutines-play-services library. */
    private suspend fun <T> Task<T>.awaitOrNull(): T? = suspendCancellableCoroutine { continuation ->
        addOnCompleteListener { task ->
            continuation.resume(if (task.isSuccessful) task.result else null)
        }
    }

    companion object {
        /** Most pages in one scan. */
        const val PAGE_LIMIT = 20
    }
}
