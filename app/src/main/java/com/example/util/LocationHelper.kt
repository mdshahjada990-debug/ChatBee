package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale

data class ResolvedLocation(
    val latitude: Double,
    val longitude: Double,
    val label: String
)

object LocationHelper {

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(context: Context): Result<ResolvedLocation> = withContext(Dispatchers.IO) {
        try {
            if (!hasLocationPermission(context)) {
                error("Location permission is required to share live location.")
            }
            val client = LocationServices.getFusedLocationProviderClient(context)
            val tokenSource = CancellationTokenSource()
            var loc: Location? = runCatching {
                client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token).await()
            }.getOrNull()

            if (loc == null) {
                loc = runCatching { client.lastLocation.await() }.getOrNull()
            }
            if (loc == null) {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                loc = runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
                    ?: runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
            }
            val finalLoc = loc ?: error("Unable to read GPS signal right now. Please enable Location services and try again.")
            val label = reverseGeocodeLabel(context, finalLoc.latitude, finalLoc.longitude)
            Result.success(ResolvedLocation(finalLoc.latitude, finalLoc.longitude, label))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    @Suppress("DEPRECATION")
    private fun reverseGeocodeLabel(context: Context, lat: Double, lng: Double): String {
        return runCatching {
            val geocoder = Geocoder(context, Locale.getDefault())
            val list = geocoder.getFromLocation(lat, lng, 1)
            val addr = list?.firstOrNull()
            val parts = listOfNotNull(
                addr?.featureName,
                addr?.subLocality,
                addr?.locality,
                addr?.countryName
            ).distinct()
            if (parts.isNotEmpty()) parts.joinToString(", ").take(140)
            else "%.5f, %.5f".format(Locale.US, lat, lng)
        }.getOrElse {
            "%.5f, %.5f".format(Locale.US, lat, lng)
        }
    }

    fun openInMaps(context: Context, lat: Double, lng: Double, label: String) {
        val encodedLabel = Uri.encode(label)
        val uri = Uri.parse("geo:$lat,$lng?q=$lat,$lng($encodedLabel)")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val started = runCatching { context.startActivity(intent); true }.getOrDefault(false)
        if (!started) {
            val webUri = Uri.parse("https://maps.google.com/?q=$lat,$lng")
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, webUri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}
