package com.douek.hometv

import com.douek.hometv.data.HomeAssistantClient
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HaParsingTest {

    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun toWebSocketUrlHandlesHttpsHttpAndTrailingSlashes() {
        assertEquals(
            "wss://home.example.org:8123/api/websocket",
            HomeAssistantClient.toWebSocketUrl("https://home.example.org:8123/"),
        )
        assertEquals(
            "ws://192.168.1.50:8123/api/websocket",
            HomeAssistantClient.toWebSocketUrl("http://192.168.1.50:8123"),
        )
        assertEquals(
            "wss://my.ha.local/api/websocket",
            HomeAssistantClient.toWebSocketUrl("my.ha.local"),
        )
    }

    @Test
    fun parseClimateEntityExtractsModesFanAndTemps() {
        val raw = """
            {
              "entity_id": "climate.living_room_ac",
              "state": "heat",
              "attributes": {
                "friendly_name": "Living Room AC",
                "hvac_modes": ["auto", "cool", "dry", "fan_only", "heat", "off"],
                "fan_modes": ["auto", "low", "medium", "high", "turbo"],
                "fan_mode": "auto",
                "current_temperature": 0,
                "temperature": 20.0,
                "min_temp": 16,
                "max_temp": 30,
                "target_temp_step": 1
              }
            }
        """.trimIndent()

        val entity = HomeAssistantClient.parseEntity(json.parseToJsonElement(raw).jsonObject)
        assertNotNull(entity)
        entity!!
        assertEquals("climate", entity.domain)
        assertEquals("Living Room AC", entity.friendlyName)
        assertTrue(entity.isActive)
        assertNull(entity.currentTemperature)
        assertEquals(20.0, entity.targetTemperature!!, 0.01)
        assertEquals(6, entity.hvacModes.size)
        assertEquals("auto", entity.fanMode)
        assertEquals("Heat · 20°", entity.displayState())
    }

    @Test
    fun parseLightAndCoverEntitiesDisplayCorrectly() {
        val lightRaw = """
            {
              "entity_id": "light.living_room_main",
              "state": "on",
              "attributes": {
                "friendly_name": "Living Room Light",
                "supported_color_modes": ["onoff"]
              }
            }
        """.trimIndent()
        val light = HomeAssistantClient.parseEntity(json.parseToJsonElement(lightRaw).jsonObject)!!
        assertTrue(light.isActive)
        assertFalse(light.supportsBrightness)
        assertEquals("On", light.displayState())

        val coverRaw = """
            {
              "entity_id": "cover.living_room_window",
              "state": "open",
              "attributes": {
                "friendly_name": "Living Room Window",
                "current_position": 48,
                "supported_features": 15
              }
            }
        """.trimIndent()
        val cover = HomeAssistantClient.parseEntity(json.parseToJsonElement(coverRaw).jsonObject)!!
        assertTrue(cover.isActive)
        assertTrue(cover.supportsCoverPosition)
        assertEquals(48, cover.currentPosition)
        assertEquals("Open · 48%", cover.displayState())
    }

    @Test
    fun parseAreasReturnsAreaList() {
        val raw = """
            [
              {"area_id": "living_room", "name": "Living Room"},
              {"area_id": "garden", "name": "Garden"}
            ]
        """.trimIndent()
        val areas = HomeAssistantClient.parseAreas(json.parseToJsonElement(raw))
        assertEquals(2, areas.size)
        assertEquals("Living Room", areas[0].name)
        assertEquals("garden", areas[1].areaId)
    }
}
