package com.sonicflow

import android.content.Context
import android.location.Location

internal enum class ProximityBand { VERY_FAR, FAR, NEAR, VERY_NEAR }
internal enum class SignalTrend { START, WARMING, COOLING }

/** Five-sample RSSI smoothing with hysteresis and a small trend dead zone. */
internal class RssiProximityTracker {
    private val samples = ArrayDeque<Int>()
    var average: Int? = null
        private set
    var band: ProximityBand? = null
        private set
    var trend: SignalTrend = SignalTrend.START
        private set
    private var lastTrendAverage: Int? = null

    fun add(sample: Int): Boolean {
        if (sample !in -127..20) return false
        samples.addLast(sample)
        while (samples.size > 5) samples.removeFirst()
        val oldAverage = average
        average = (samples.sum() / samples.size.toFloat()).toInt()
        val now = average!!
        val previous = band
        band = when (previous) {
            null -> rawBand(now)
            ProximityBand.VERY_FAR -> if (now >= -82) ProximityBand.FAR else previous
            ProximityBand.FAR -> when { now >= -67 -> ProximityBand.NEAR; now < -88 -> ProximityBand.VERY_FAR; else -> previous }
            ProximityBand.NEAR -> when { now >= -52 -> ProximityBand.VERY_NEAR; now < -73 -> ProximityBand.FAR; else -> previous }
            ProximityBand.VERY_NEAR -> if (now < -58) ProximityBand.NEAR else previous
        }
        val baseline = lastTrendAverage ?: oldAverage
        if (baseline != null && kotlin.math.abs(now - baseline) >= 3) {
            trend = if (now > baseline) SignalTrend.WARMING else SignalTrend.COOLING
            lastTrendAverage = now
        }
        return true
    }

    fun reset() {
        samples.clear(); average = null; band = null; trend = SignalTrend.START; lastTrendAverage = null
    }

    private fun rawBand(value: Int) = when {
        value > -55 -> ProximityBand.VERY_NEAR
        value >= -70 -> ProximityBand.NEAR
        value >= -85 -> ProximityBand.FAR
        else -> ProximityBand.VERY_FAR
    }
}

internal data class LastHeadphoneLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float,
    val timestampMillis: Long,
    val deviceName: String
)

internal object LastHeadphoneLocationStore {
    private const val PREFIX = "qcy_last_location_"
    internal fun encode(value: LastHeadphoneLocation) = mapOf(
        "lat" to value.latitude.toString(), "lon" to value.longitude.toString(), "accuracy" to value.accuracyMeters.toString(),
        "time" to value.timestampMillis.toString(), "name" to value.deviceName
    )
    internal fun decode(values: Map<String, String>): LastHeadphoneLocation? {
        val lat = values["lat"]?.toDoubleOrNull() ?: return null
        val lon = values["lon"]?.toDoubleOrNull() ?: return null
        return LastHeadphoneLocation(lat, lon, values["accuracy"]?.toFloatOrNull() ?: 0f, values["time"]?.toLongOrNull() ?: 0L, values["name"].orEmpty())
    }
    fun read(context: Context): LastHeadphoneLocation? {
        val p = context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE)
        return decode(mapOf("lat" to p.getString(PREFIX + "lat", null).orEmpty(), "lon" to p.getString(PREFIX + "lon", null).orEmpty(),
            "accuracy" to p.getFloat(PREFIX + "accuracy", 0f).toString(), "time" to p.getLong(PREFIX + "time", 0L).toString(), "name" to p.getString(PREFIX + "name", "QCY H3").orEmpty()))
    }
    fun save(context: Context, location: Location, name: String) {
        context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).edit()
            .putString(PREFIX + "lat", location.latitude.toString()).putString(PREFIX + "lon", location.longitude.toString())
            .putFloat(PREFIX + "accuracy", if (location.hasAccuracy()) location.accuracy else 0f)
            .putLong(PREFIX + "time", location.time).putString(PREFIX + "name", name).apply()
        context.sendBroadcast(android.content.Intent(ConnectionPopupService.ACTION_LOCATION_SAVED).setPackage(context.packageName))
    }
    fun clear(context: Context) { context.getSharedPreferences("sonicflow", Context.MODE_PRIVATE).edit().remove(PREFIX + "lat").remove(PREFIX + "lon").remove(PREFIX + "accuracy").remove(PREFIX + "time").remove(PREFIX + "name").apply() }
}
