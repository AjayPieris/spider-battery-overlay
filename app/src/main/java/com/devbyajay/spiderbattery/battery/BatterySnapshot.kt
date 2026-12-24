package com.devbyajay.spiderbattery.battery

enum class ChargeSource {
    BATTERY,
    AC,
    USB,
    WIRELESS,
    DOCK,
    EXTERNAL,
}

data class BatterySnapshot(
    val percentage: Int,
    val isCharging: Boolean,
    val isFull: Boolean,
    val chargeSource: ChargeSource,
)

