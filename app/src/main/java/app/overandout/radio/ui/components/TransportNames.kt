package app.overandout.radio.ui.components

import app.overandout.core.TransportChannel

fun TransportChannel.shortName(): String =
    when (this) {
        TransportChannel.WIFI_DIRECT -> "Wi-Fi Direct"
        TransportChannel.WIFI_AWARE -> "Wi-Fi Aware"
        TransportChannel.UDP_MESH -> "Wi-Fi"
        TransportChannel.RELAY_PHONE -> "Relayed"
        TransportChannel.LORA_BRIDGE -> "LoRa"
        TransportChannel.NONE -> "No connection"
    }
