package com.dasisiheung.android.feature.provider

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull

data class GeoCoordinate(val latitude: Double, val longitude: Double) {
    // Coordinates pinpoint a space address; keep them out of logs and crash reports.
    override fun toString() = "GeoCoordinate(valid=${latitude.isFinite() && longitude.isFinite()})"
}

sealed interface GeocodeResult {
    data class Found(val coordinate: GeoCoordinate) : GeocodeResult
    data object NotFound : GeocodeResult
    data object Unavailable : GeocodeResult
    data object Failed : GeocodeResult
}

fun interface SpaceGeocoder {
    suspend fun geocode(address: String): GeocodeResult
}

internal val UnavailableSpaceGeocoder = SpaceGeocoder { GeocodeResult.Unavailable }

private const val GEOCODE_TIMEOUT_MS = 10_000L

/**
 * Resolves a Korean road-name address to coordinates using Android's built-in [Geocoder].
 * Devices without a geocoding backend (such as AOSP images without GMS) return
 * [GeocodeResult.Unavailable] so the registration form can fall back to manual coordinates.
 */
class AndroidSpaceGeocoder(
    context: Context,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val isPresent: () -> Boolean = { Geocoder.isPresent() },
) : SpaceGeocoder {
    private val appContext = context.applicationContext

    override suspend fun geocode(address: String): GeocodeResult {
        val query = address.trim()
        if (query.isEmpty()) return GeocodeResult.NotFound
        if (!isPresent()) return GeocodeResult.Unavailable
        val geocoder = Geocoder(appContext, Locale.KOREA)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            geocodeApi33(geocoder, query)
        } else {
            geocodeLegacy(geocoder, query)
        }
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private suspend fun geocodeApi33(geocoder: Geocoder, query: String): GeocodeResult {
        val result = withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                val listener = object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (!cont.isActive) return
                        val coord = addresses.firstValidCoordinate()
                        cont.resume(if (coord != null) GeocodeResult.Found(coord) else GeocodeResult.NotFound)
                    }

                    override fun onError(errorMessage: String?) {
                        if (!cont.isActive) return
                        cont.resume(GeocodeResult.Failed)
                    }
                }
                try {
                    geocoder.getFromLocationName(query, 1, listener)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: IllegalArgumentException) {
                    if (cont.isActive) cont.resume(GeocodeResult.NotFound)
                } catch (_: Exception) {
                    if (cont.isActive) cont.resume(GeocodeResult.Failed)
                }
            }
        }
        return result ?: GeocodeResult.Failed
    }

    @Suppress("DEPRECATION")
    private suspend fun geocodeLegacy(geocoder: Geocoder, query: String): GeocodeResult =
        withTimeoutOrNull(GEOCODE_TIMEOUT_MS) {
            try {
                val addresses = runInterruptible(ioDispatcher) {
                    geocoder.getFromLocationName(query, 1)
                }
                val coord = addresses.firstValidCoordinate()
                if (coord != null) GeocodeResult.Found(coord) else GeocodeResult.NotFound
            } catch (e: CancellationException) {
                throw e
            } catch (_: IllegalArgumentException) {
                GeocodeResult.NotFound
            } catch (_: IOException) {
                GeocodeResult.Failed
            } catch (_: Exception) {
                GeocodeResult.Failed
            }
        } ?: GeocodeResult.Failed
}

private fun List<Address>?.firstValidCoordinate(): GeoCoordinate? {
    val first = this?.firstOrNull() ?: return null
    if (!first.hasLatitude() || !first.hasLongitude()) return null
    val lat = first.latitude
    val lng = first.longitude
    if (!lat.isFinite() || !lng.isFinite()) return null
    if (lat !in -MAX_LATITUDE..MAX_LATITUDE || lng !in -MAX_LONGITUDE..MAX_LONGITUDE) return null
    return GeoCoordinate(lat, lng)
}

@Composable
internal fun rememberSpaceGeocoder(): SpaceGeocoder {
    val context = LocalContext.current.applicationContext
    return remember(context) { AndroidSpaceGeocoder(context) }
}
