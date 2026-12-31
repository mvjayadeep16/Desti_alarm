package com.destinationalarm.app.data.remote

import com.destinationalarm.app.data.model.PlaceSearchResult
import com.google.gson.annotations.SerializedName

data class PhotonResponse(
    val features: List<PhotonFeature> = emptyList()
)

data class PhotonFeature(
    val geometry: PhotonGeometry? = null,
    val properties: PhotonProperties? = null
) {
    fun toPlaceResult(): PlaceSearchResult? {
        val coords = geometry?.coordinates ?: return null
        if (coords.size < 2) return null
        val lon = coords[0]
        val lat = coords[1]
        val props = properties ?: return null

        val primaryName = listOfNotNull(
            props.name?.takeIf { it.isNotBlank() },
            props.city?.takeIf { it.isNotBlank() },
            props.street?.takeIf { it.isNotBlank() }
        ).firstOrNull() ?: return null

        val category = formatCategory(props.osmKey, props.osmValue)

        val locationParts = listOfNotNull(
            props.city?.takeIf { it.isNotBlank() && !it.equals(primaryName, ignoreCase = true) },
            props.district?.takeIf { it.isNotBlank() && !it.equals(primaryName, ignoreCase = true) },
            props.state?.takeIf { it.isNotBlank() && !it.equals(primaryName, ignoreCase = true) },
            props.country?.takeIf { it.isNotBlank() }
        ).distinct()

        val subtitle = buildString {
            if (category.isNotBlank()) append(category)
            if (locationParts.isNotEmpty()) {
                if (isNotEmpty()) append(" • ")
                append(locationParts.joinToString(", "))
            }
            if (isEmpty()) {
                append("%.4f, %.4f".format(lat, lon))
            }
        }

        return PlaceSearchResult(
            name = primaryName,
            subtitle = subtitle,
            category = category.ifBlank { "Place" },
            latitude = lat,
            longitude = lon
        )
    }

    private fun formatCategory(osmKey: String?, osmValue: String?): String {
        return when (osmValue?.lowercase()) {
            "station" -> if (osmKey == "railway") "Railway Station" else "Station"
            "halt" -> "Railway Halt"
            "subway_entrance", "subway" -> "Metro Station"
            "bus_station" -> "Bus Stand"
            "bus_stop" -> "Bus Stop"
            "tram_stop" -> "Tram Stop"
            "city" -> "City"
            "town" -> "Town"
            "village" -> "Village"
            "suburb", "neighbourhood" -> "Area"
            "aerodrome" -> "Airport"
            else -> osmValue?.replace('_', ' ')
                ?.replaceFirstChar { it.uppercaseChar() }
                ?: ""
        }
    }
}

data class PhotonGeometry(
    val coordinates: List<Double> = emptyList(),
    val type: String? = null
)

data class PhotonProperties(
    val name: String? = null,
    val city: String? = null,
    val district: String? = null,
    val state: String? = null,
    val country: String? = null,
    val street: String? = null,
    @SerializedName("osm_key") val osmKey: String? = null,
    @SerializedName("osm_value") val osmValue: String? = null,
    val type: String? = null
)
