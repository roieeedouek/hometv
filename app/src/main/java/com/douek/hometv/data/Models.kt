package com.douek.hometv.data

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlin.math.roundToInt

@Immutable
@Serializable
data class TabConfig(
    val id: String,
    val title: String,
    val icon: String = "home",
    val entityIds: List<String> = emptyList(),
)

@Immutable
@Serializable
data class DashboardConfig(
    val haUrl: String,
    val haToken: String,
    val tabs: List<TabConfig>,
    val showUnavailable: Boolean = false,
    val ambientWeatherEntityId: String? = null,
    val ambientOutdoorTempEntityId: String? = null,
    val autoDiscovered: Boolean = false,
)

@Immutable
@Serializable
data class HaArea(
    val areaId: String,
    val name: String,
)

/**
 * All hot UI fields are eagerly pre-computed once on construction (on Dispatchers.IO),
 * so Jetpack Compose NEVER parses JsonObject attributes on the UI thread!
 */
@Immutable
@Serializable
data class HaEntity(
    val entityId: String,
    val state: String,
    val attributes: JsonObject,
    val lastUpdated: String = "",
    val areaId: String? = null,
    val areaName: String? = null,
) {
    @Transient
    val domain: String = entityId.substringBefore('.')

    @Transient
    val friendlyName: String = attributes.str("friendly_name")
        ?.takeIf { it.isNotBlank() }
        ?: entityId.substringAfter('.').replace('_', ' ')
            .replaceFirstChar { it.uppercaseChar() }

    @Transient
    val isUnavailable: Boolean =
        state.equals("unavailable", ignoreCase = true) ||
            state.equals("unknown", ignoreCase = true)

    @Transient
    val isAvailable: Boolean = !isUnavailable

    @Transient
    val isActive: Boolean = when (domain) {
        "light", "switch", "fan", "input_boolean" -> state == "on"
        "climate" -> isAvailable && state != "off"
        "cover" -> state == "open" || state == "opening"
        "vacuum" -> state == "cleaning" || state == "returning"
        "media_player" -> state == "playing" || state == "on" || state == "paused"
        "lock" -> state == "unlocked"
        else -> state == "on"
    }

    // Climate attributes (pre-parsed)
    @Transient
    val currentTemperature: Double? = if (domain == "climate") attributes.dbl("current_temperature")?.takeIf { it > 0.0 } else null

    @Transient
    val targetTemperature: Double? = if (domain == "climate") attributes.dbl("temperature") else null

    @Transient
    val minTemp: Double = if (domain == "climate") attributes.dbl("min_temp") ?: 16.0 else 16.0

    @Transient
    val maxTemp: Double = if (domain == "climate") attributes.dbl("max_temp") ?: 30.0 else 30.0

    @Transient
    val tempStep: Double = if (domain == "climate") attributes.dbl("target_temp_step") ?: 1.0 else 1.0

    @Transient
    val hvacModes: List<String> = if (domain == "climate") attributes.strList("hvac_modes") else emptyList()

    @Transient
    val fanModes: List<String> = if (domain == "climate") attributes.strList("fan_modes") else emptyList()

    @Transient
    val fanMode: String? = if (domain == "climate") attributes.str("fan_mode") else null

    // Light attributes (pre-parsed)
    @Transient
    val brightness: Int? = if (domain == "light") attributes.int("brightness") else null

    @Transient
    val brightnessPercent: Int? = brightness?.let { ((it / 255.0) * 100.0).roundToInt() }

    @Transient
    val supportedColorModes: List<String> = if (domain == "light") attributes.strList("supported_color_modes") else emptyList()

    @Transient
    val supportsBrightness: Boolean = supportedColorModes.any {
        it in BRIGHTNESS_COLOR_MODES
    }

    @Transient
    val supportsColorTemp: Boolean = "color_temp" in supportedColorModes

    @Transient
    val minColorTempKelvin: Int = if (domain == "light") attributes.int("min_color_temp_kelvin") ?: 2200 else 2200

    @Transient
    val maxColorTempKelvin: Int = if (domain == "light") attributes.int("max_color_temp_kelvin") ?: 6500 else 6500

    // Cover attributes (pre-parsed)
    @Transient
    val currentPosition: Int? = if (domain == "cover") attributes.int("current_position") else null

    @Transient
    val supportedFeatures: Int = if (domain == "cover") attributes.int("supported_features") ?: 0 else 0

    @Transient
    val supportsCoverPosition: Boolean = (supportedFeatures and 4) != 0

    // Media attributes (pre-parsed)
    @Transient
    val mediaTitle: String? = if (domain == "media_player") attributes.str("media_title") else null

    // Sensor & Weather attributes (pre-parsed)
    @Transient
    val unitOfMeasurement: String? = if (domain == "sensor") attributes.str("unit_of_measurement") else null

    @Transient
    val weatherTemperature: Double? = if (domain == "weather") attributes.dbl("temperature") else null

    @Transient
    private val formattedDisplayState: String = computeDisplayState()

    fun displayState(): String = formattedDisplayState

    private fun computeDisplayState(): String {
        if (isUnavailable) return "Unavailable"
        return when (domain) {
            "light", "switch", "fan", "input_boolean" -> {
                if (state == "on") {
                    brightnessPercent?.let { "On · $it%" } ?: "On"
                } else {
                    "Off"
                }
            }
            "climate" -> {
                if (state == "off") "Off"
                else {
                    val mode = formatHvacMode(state)
                    val target = targetTemperature?.let { "${it.formatTemp()}°" }
                    listOfNotNull(mode, target).joinToString(" · ")
                }
            }
            "cover" -> {
                val pos = currentPosition
                when {
                    pos == 0 -> "Closed"
                    pos == 100 -> "Open"
                    pos != null -> "${state.replaceFirstChar { it.uppercaseChar() }} · $pos%"
                    else -> state.replaceFirstChar { it.uppercaseChar() }
                }
            }
            "vacuum" -> state.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
            "script", "button" -> "Tap to run"
            "media_player" -> mediaTitle?.takeIf { it.isNotBlank() }
                ?: state.replaceFirstChar { it.uppercaseChar() }
            "sensor" -> {
                val u = unitOfMeasurement
                if (u != null) "$state $u" else state
            }
            else -> state.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
        }
    }

    companion object {
        private val BRIGHTNESS_COLOR_MODES = setOf("brightness", "color_temp", "hs", "rgb", "rgbw", "rgbww", "xy")
    }
}

@Immutable
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Connecting : ConnectionState
    data object Connected : ConnectionState
    data class Error(val message: String) : ConnectionState
}

fun formatHvacMode(mode: String): String = when (mode.lowercase()) {
    "heat_cool" -> "Auto"
    "fan_only" -> "Fan"
    "cool" -> "Cool"
    "heat" -> "Heat"
    "dry" -> "Dry"
    "auto" -> "Auto"
    "off" -> "Off"
    else -> mode.replace('_', ' ').replaceFirstChar { it.uppercaseChar() }
}

fun Double.formatTemp(): String =
    if (this % 1.0 == 0.0) this.toInt().toString() else String.format("%.1f", this)

internal fun JsonObject.str(key: String): String? =
    (this[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
        ?: (this[key] as? JsonPrimitive)?.content?.takeIf { it != "null" }

internal fun JsonObject.dbl(key: String): Double? =
    (this[key] as? JsonPrimitive)?.doubleOrNull

internal fun JsonObject.int(key: String): Int? =
    (this[key] as? JsonPrimitive)?.intOrNull ?: (this[key] as? JsonPrimitive)?.doubleOrNull?.roundToInt()

internal fun JsonObject.bool(key: String): Boolean? =
    (this[key] as? JsonPrimitive)?.booleanOrNull

internal fun JsonObject.strList(key: String): List<String> =
    (this[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.content } ?: emptyList()

val CONTROLLABLE_DOMAINS = setOf(
    "light",
    "climate",
    "cover",
    "switch",
    "fan",
    "vacuum",
    "script",
    "scene",
    "media_player",
    "button",
    "input_boolean",
    "sensor",
)

val INSTANT_UPDATE_DOMAINS = setOf(
    "light",
    "climate",
    "cover",
    "switch",
    "fan",
    "vacuum",
    "script",
    "scene",
    "media_player",
    "button",
    "input_boolean",
)
