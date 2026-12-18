package org.routelab.manual.ui

import java.util.Locale

/** 公尺換成公里，小數 2 位（例如 1234.0 → "1.23"）。 */
internal fun formatKm(meters: Double): String = String.format(Locale.US, "%.2f", meters / 1000.0)
