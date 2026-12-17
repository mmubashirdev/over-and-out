package app.overandout.core

/**
 * Identifies the transport mechanism that carried or will carry a packet.
 * Ordered roughly by bandwidth and latency (best → worst).
 */
enum class TransportChannel {
    WIFI_DIRECT,   // Wi-Fi Direct P2P — highest throughput, shortest range
    WIFI_AWARE,    // Wi-Fi Aware (NAN) — device-to-device on the same SSID, bypasses AP isolation
    UDP_MESH,      // UDP multicast/broadcast through the LAN/university router
    RELAY_PHONE,   // Store-and-forward relay via another phone in the mesh
    LORA_BRIDGE,   // LoRa radio bridge via Bluetooth serial to LoRa module
    NONE,          // No transport available
}
