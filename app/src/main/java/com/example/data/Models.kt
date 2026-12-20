package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class MapMode(
    val displayName: String,
    val shortName: String,
    val providerLabel: String,
    val tileUrl: String,
    val attribution: String,
    val maxZoom: Int,
    val subdomains: String = "abc"
) {
    DEFAULT(
        displayName = "Default Map",
        shortName = "Default",
        providerLabel = "OpenStreetMap",
        tileUrl = "https://tile.openstreetmap.org/{z}/{x}/{y}.png",
        attribution = "© OpenStreetMap contributors",
        maxZoom = 19,
        subdomains = ""
    ),
    SATELLITE(
        displayName = "Satellite Map",
        shortName = "Satellite",
        providerLabel = "Esri World Imagery",
        tileUrl = "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/{z}/{y}/{x}",
        attribution = "Tiles © Esri — Source: Esri, Maxar, Earthstar Geographics",
        maxZoom = 18,
        subdomains = ""
    ),
    TERRAIN(
        displayName = "Terrain Map",
        shortName = "Terrain",
        providerLabel = "OpenTopoMap",
        tileUrl = "https://{s}.tile.opentopomap.org/{z}/{x}/{y}.png",
        attribution = "Map data © OpenStreetMap, SRTM | Style © OpenTopoMap",
        maxZoom = 17,
        subdomains = "abc"
    ),
    DARK(
        displayName = "Dark Map",
        shortName = "Dark",
        providerLabel = "CARTO Dark Matter",
        tileUrl = "https://{s}.basemaps.cartocdn.com/dark_all/{z}/{x}/{y}{r}.png",
        attribution = "© OpenStreetMap contributors © CARTO",
        maxZoom = 19,
        subdomains = "abcd"
    ),
    CYCLING(
        displayName = "Cycling Map",
        shortName = "Cycling",
        providerLabel = "CyclOSM",
        tileUrl = "https://{s}.tile-cyclosm.openstreetmap.fr/cyclosm/{z}/{x}/{y}.png",
        attribution = "© OpenStreetMap contributors | CyclOSM",
        maxZoom = 19,
        subdomains = "abc"
    );

    companion object {
        fun fromNameSafe(raw: String?): MapMode =
            entries.firstOrNull { it.name == raw } ?: DEFAULT
    }
}

enum class ExpiryOption(val minutes: Long, val label: String) {
    MIN_15(15L, "15 min"),
    HOUR_1(60L, "1 hour"),
    HOUR_4(240L, "4 hours"),
    HOUR_24(1440L, "24 hours");

    companion object {
        fun fromMinutesSafe(minutes: Long): ExpiryOption =
            entries.firstOrNull { it.minutes == minutes } ?: HOUR_1
    }
}

enum class AppTab(val route: String, val label: String) {
    HOME("home", "Home"),
    SHARING("sharing", "Sharing"),
    FRIENDS("friends", "Friends"),
    PROFILE("profile", "Profile")
}

enum class SecondaryScreen {
    NONE,
    HISTORY,
    SETTINGS,
    HELP,
    ABOUT,
    PRIVACY
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val phoneNumber: String? = null,
    val photoUrl: String? = null,
    val shareAccuracy: Boolean = true,
    val historyEnabled: Boolean = false,
    val defaultMapMode: String = MapMode.DEFAULT.name,
    val defaultExpiryMinutes: Long = ExpiryOption.HOUR_1.minutes,
    val notificationsEnabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FriendEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val friendUid: String = "",
    val friendName: String = "",
    val friendPhotoUrl: String? = null,
    val shareCode: String = "",
    @ServerTimestamp val addedAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LocationHistoryRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val placeLabel: String = "",
    val note: String? = null,
    @ServerTimestamp val savedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ShareCodeSession(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val ownerPhotoUrl: String? = null,
    val code: String = "",
    val status: String = STATUS_ACTIVE,
    val expiresAtEpochMs: Long = 0L,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyMeters: Double? = null,
    val locationLabel: String? = null,
    val shareAccuracy: Boolean = true,
    @ServerTimestamp val lastLocationAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun isEffectivelyActive(nowMs: Long = System.currentTimeMillis()): Boolean =
        status == STATUS_ACTIVE && expiresAtEpochMs > nowMs

    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_REVOKED = "REVOKED"
    }
}

data class FriendLiveStatus(
    val friend: FriendEntry,
    val session: ShareCodeSession? = null,
    val state: FriendShareState = FriendShareState.CHECKING
)

enum class FriendShareState {
    CHECKING,
    ACTIVE,
    ACTIVE_NO_FIX,
    EXPIRED_OR_REVOKED,
    ERROR
}

data class LiveCoordinate(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val timestampMs: Long = System.currentTimeMillis(),
    val label: String? = null
)

data class PlaceSearchResult(
    val displayName: String,
    val shortName: String,
    val latitude: Double,
    val longitude: Double,
    val type: String
)

data class CountryCodeOption(
    val name: String,
    val dialCode: String,
    val flag: String
)

val DEFAULT_COUNTRY_CODES = listOf(
    CountryCodeOption("India", "+91", "IN"),
    CountryCodeOption("United States", "+1", "US"),
    CountryCodeOption("United Kingdom", "+44", "GB"),
    CountryCodeOption("United Arab Emirates", "+971", "AE"),
    CountryCodeOption("Singapore", "+65", "SG"),
    CountryCodeOption("Australia", "+61", "AU"),
    CountryCodeOption("Canada", "+1", "CA"),
    CountryCodeOption("Germany", "+49", "DE")
)
