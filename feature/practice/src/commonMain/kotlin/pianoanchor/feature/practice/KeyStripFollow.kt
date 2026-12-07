package pianoanchor.feature.practice

/**
 * Scroll target in px so every key in [waitingXs] (each key's left..right edge, px from the strip's start) is inside
 * the [viewportPx]-wide view with [marginPx] to spare; null when they all are already. A group wider than the view
 * puts its lowest key at the left margin.
 */
internal fun followScroll(
    waitingXs: List<ClosedFloatingPointRange<Float>>,
    scrollPx: Float,
    viewportPx: Float,
    marginPx: Float,
): Float? {
    if (waitingXs.isEmpty()) return null
    val left = waitingXs.minOf { it.start }
    val right = waitingXs.maxOf { it.endInclusive }
    val visibleFrom = scrollPx + marginPx
    val visibleTo = scrollPx + viewportPx - marginPx
    return when {
        right - left > viewportPx - 2 * marginPx -> (left - marginPx).takeIf { it != scrollPx }
        left < visibleFrom -> left - marginPx
        right > visibleTo -> right + marginPx - viewportPx
        else -> null
    }
}
