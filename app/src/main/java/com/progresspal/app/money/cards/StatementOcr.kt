package com.progresspal.app.money.cards

import android.content.Context
import android.net.Uri
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Reads a photo of a statement on the phone (no internet), keeping each printed line on one line. */
object StatementOcr {
    suspend fun read(ctx: Context, uri: Uri): String {
        val img = InputImage.fromFilePath(ctx, uri)
        val rec = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val result = suspendCancellableCoroutine { cont ->
            rec.process(img).addOnSuccessListener { cont.resume(it) }.addOnFailureListener { cont.resumeWithException(it) }
        }
        // Rebuild rows: text elements whose vertical centres are close belong to the same printed line.
        val els = result.textBlocks.flatMap { b -> b.lines }.mapNotNull { l -> l.boundingBox?.let { it to l.text } }
        if (els.isEmpty()) return result.text
        val h = els.map { it.first.height() }.sorted()[els.size / 2].coerceAtLeast(8)
        val rows = ArrayList<MutableList<Pair<android.graphics.Rect, String>>>()
        for (e in els.sortedBy { it.first.centerY() }) {
            val row = rows.lastOrNull()
            if (row != null && kotlin.math.abs(row.first().first.centerY() - e.first.centerY()) < h * 0.6) row += e else rows += mutableListOf(e)
        }
        return rows.joinToString("\n") { r -> r.sortedBy { it.first.left }.joinToString("  ") { it.second } }
    }
}
