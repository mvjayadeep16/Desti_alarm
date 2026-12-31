package com.destinationalarm.app.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotonResponseTest {

    @Test
    fun toPlaceResult_parsesGeoJsonLonLatOrderAndStationCategory() {
        val feature = PhotonFeature(
            geometry = PhotonGeometry(
                coordinates = listOf(77.2195, 28.6428), // [lon, lat]
                type = "Point"
            ),
            properties = PhotonProperties(
                name = "New Delhi",
                city = "New Delhi",
                state = "Delhi",
                country = "India",
                osmKey = "railway",
                osmValue = "station"
            )
        )

        val result = feature.toPlaceResult()
        assertNotNull(result)
        assertEquals("New Delhi", result!!.name)
        assertEquals(28.6428, result.latitude, 0.0001)
        assertEquals(77.2195, result.longitude, 0.0001)
        assertEquals("Railway Station", result.category)
        assertTrue(result.subtitle.contains("Railway Station"))
        assertTrue(result.subtitle.contains("Delhi"))
    }

    @Test
    fun toPlaceResult_parsesBusStandAndSkipsInvalidGeometry() {
        val busStand = PhotonFeature(
            geometry = PhotonGeometry(coordinates = listOf(72.8777, 19.0760)),
            properties = PhotonProperties(
                name = "Dadar Bus Stand",
                city = "Mumbai",
                state = "Maharashtra",
                osmKey = "amenity",
                osmValue = "bus_station"
            )
        ).toPlaceResult()

        assertNotNull(busStand)
        assertEquals("Bus Stand", busStand!!.category)
        assertTrue(busStand.subtitle.contains("Mumbai"))

        val invalid = PhotonFeature(
            geometry = PhotonGeometry(coordinates = listOf(72.8)),
            properties = PhotonProperties(name = "Broken")
        ).toPlaceResult()
        assertNull(invalid)
    }
}
