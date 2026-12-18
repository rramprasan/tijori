package com.docvault.feature.money.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.util.Log
import com.docvault.R
import com.docvault.feature.money.domain.MoneyCsv
import com.docvault.feature.money.domain.MoneyCsvLabels
import com.docvault.feature.money.domain.MoneyRepository
import com.docvault.feature.money.domain.ReportPeriod
import com.docvault.feature.money.domain.TransactionFilter
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.IOException
import java.io.OutputStream
import javax.inject.Inject

/** Writes a month's or a year's entries to a file from the system's "Save as" picker (section 17 part D). */
class MoneyCsvExporter @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val moneyRepository: MoneyRepository,
) {

    /**
     * Returns how many entries were written, or null when [target] couldn't be written; the
     * unfinished file is deleted then. Leaving the screen doesn't stop it halfway.
     */
    suspend fun export(target: Uri, period: ReportPeriod): Int? = withContext(Dispatchers.IO + NonCancellable) {
        try {
            val entries = moneyRepository.observeTransactions(TransactionFilter(period.from, period.to)).first()
            openOutput(target).use { it.write(MoneyCsv.write(entries, labels()).toByteArray()) }
            entries.size
        } catch (e: Exception) {
            Log.w(TAG, "Could not write the export", e)
            discard(target)
            null
        }
    }

    /** "wt" truncates a file being overwritten; some providers only know "w". */
    private fun openOutput(target: Uri): OutputStream {
        val resolver = context.contentResolver
        val stream = try {
            resolver.openOutputStream(target, "wt")
        } catch (_: Exception) {
            resolver.openOutputStream(target, "w")
        }
        return stream ?: throw IOException("No stream for the picked file")
    }

    private fun discard(target: Uri) {
        try {
            DocumentsContract.deleteDocument(context.contentResolver, target)
        } catch (e: Exception) {
            Log.w(TAG, "Could not delete the unfinished export", e)
        }
    }

    private fun labels() = MoneyCsvLabels(
        date = context.getString(R.string.csv_date),
        moneyIn = context.getString(R.string.csv_in),
        moneyOut = context.getString(R.string.csv_out),
        moved = context.getString(R.string.csv_moved),
        currency = context.getString(R.string.csv_currency),
        category = context.getString(R.string.csv_category),
        paidWith = context.getString(R.string.csv_paid_with),
        movedTo = context.getString(R.string.csv_moved_to),
        person = context.getString(R.string.csv_person),
        note = context.getString(R.string.csv_note),
    )

    private companion object {
        const val TAG = "MoneyCsvExporter"
    }
}
