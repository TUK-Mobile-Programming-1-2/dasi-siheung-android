package com.dasisiheung.android.feature.common

/** Hard decode budget for one picked-photo thumbnail (output pixels, long edge) and the largest source we accept. */
internal const val THUMB_MAX_PIXELS = 400_000
internal const val THUMB_MAX_EDGE = 2_048
internal const val THUMB_MAX_SOURCE_EDGE = 100_000

/** Scaled decoders (JPEG native scaling, Skia) round the output size UP: ceil(n / sample), at least 1, in Long. */
private fun scaled(n: Int, sample: Int): Long = ((n.toLong() + sample - 1) / sample).coerceAtLeast(1)

/**
 * `inSampleSize` for a thumbnail of about [targetPx], or null when the bounds are invalid/excessive (decode nothing).
 * Starts from the usual rule (both edges stay >= target) and then keeps doubling until the CEIL-rounded decoded size
 * fits [THUMB_MAX_PIXELS] and [THUMB_MAX_EDGE], so extreme aspect ratios and decoder rounding cannot exceed the budget.
 */
internal fun thumbnailSampleSize(width: Int, height: Int, targetPx: Int): Int? {
    if (width <= 0 || height <= 0 || targetPx <= 0 || width > THUMB_MAX_SOURCE_EDGE || height > THUMB_MAX_SOURCE_EDGE) return null
    var sample = 1
    while (width / (sample * 2) >= targetPx && height / (sample * 2) >= targetPx) sample *= 2
    while (scaled(width, sample) * scaled(height, sample) > THUMB_MAX_PIXELS || maxOf(scaled(width, sample), scaled(height, sample)) > THUMB_MAX_EDGE) sample *= 2
    return sample
}

/** True when an ACTUAL decoded bitmap of this size honours the declared budget (checked before it is retained/displayed). */
internal fun decodedWithinBudget(width: Int, height: Int): Boolean =
    width > 0 && height > 0 && width.toLong() * height <= THUMB_MAX_PIXELS && maxOf(width, height) <= THUMB_MAX_EDGE
