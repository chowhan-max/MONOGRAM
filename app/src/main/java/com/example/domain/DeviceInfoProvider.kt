package com.example.domain

import android.os.Build
import java.util.Locale
import java.util.TimeZone

data class DeviceMetadata(
    val deviceName: String,
    val deviceOs: String,
    val locationLabel: String,
)

object DeviceInfoProvider {

    fun current(): DeviceMetadata {
        return DeviceMetadata(
            deviceName = buildDeviceName(),
            deviceOs = buildOsVersion(),
            locationLabel = buildApproximateLocation(),
        )
    }

    private fun buildDeviceName(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val raw = when {
            model.isBlank() && manufacturer.isBlank() -> "Android Device"
            manufacturer.isBlank() -> model
            model.isBlank() -> manufacturer
            model.startsWith(manufacturer, ignoreCase = true) -> model
            else -> "$manufacturer $model"
        }
        return raw
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.US) else it.toString() }
            .take(80)
    }

    private fun buildOsVersion(): String {
        val release = Build.VERSION.RELEASE.orEmpty().trim()
        return if (release.isNotBlank()) "Android $release" else "Android"
    }

    private fun buildApproximateLocation(): String {
        val tzId = TimeZone.getDefault().id.orEmpty().trim()
        val city = tzId
            .substringAfterLast('/', missingDelimiterValue = "")
            .replace('_', ' ')
            .trim()
        val country = Locale.getDefault().displayCountry.orEmpty().trim()
        val region = tzId
            .substringBefore('/', missingDelimiterValue = "")
            .replace('_', ' ')
            .trim()

        val label = when {
            city.isNotBlank() && country.isNotBlank() && !city.equals(country, ignoreCase = true) ->
                "$city, $country"
            city.isNotBlank() && region.isNotBlank() && !city.equals(region, ignoreCase = true) ->
                "$city, $region"
            country.isNotBlank() -> country
            tzId.isNotBlank() -> tzId
            else -> "Unknown location"
        }
        return label.take(100)
    }
}
