package com.sonicflow

internal const val AUTO_POWER_OFF_MAX_MINUTES = 65_000
/** The H3 RCSP timer command has not been verified against this headset firmware. */
internal const val AUTO_POWER_OFF_PROTOCOL_VERIFIED = false
private const val AUTO_POWER_OFF_COMMAND_ID = 0x14

/** QCY H3 timer payload: minutes (u16 LE), followed by two reserved bytes. */
internal fun autoPowerOffSetPayload(minutes: Int): ByteArray {
    require(minutes in 0..AUTO_POWER_OFF_MAX_MINUTES)
    return byteArrayOf(
        AUTO_POWER_OFF_COMMAND_ID.toByte(), 4,
        (minutes and 0xFF).toByte(), ((minutes shr 8) and 0xFF).toByte(), 0, 0
    )
}

internal fun autoPowerOffReadPayload(): ByteArray = byteArrayOf(0xFE.toByte(), 0x01, AUTO_POWER_OFF_COMMAND_ID.toByte())

/** Timer value is returned in minutes (u16 LE), followed by current elapsed time. */
internal fun parseAutoPowerOffMinutes(value: ByteArray): Int? {
    if (value.size < 4) return null
    val minutes = (value[0].toInt() and 0xFF) or ((value[1].toInt() and 0xFF) shl 8)
    return minutes.takeIf { it in 0..AUTO_POWER_OFF_MAX_MINUTES }
}
