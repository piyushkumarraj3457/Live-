package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.ExpiryOption
import com.example.data.FriendEntry
import com.example.data.FriendLiveStatus
import com.example.data.FriendShareState
import com.example.data.LiveCoordinate
import com.example.data.LocationHistoryRecord
import com.example.data.LocationService
import com.example.data.MapMode
import com.example.data.MapRepository
import com.example.data.PlaceSearchResult
import com.example.data.ShareCodeSession
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.data.unwrapFirestoreError
import com.example.data.userFriendlyMessage
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModel(
    private val repository: MapRepository,
    private val locationService: LocationService,
    private val currentUserId: String,
    initialDisplayName: String,
    initialEmail: String?,
    initialPhotoUrl: String?
) : ViewModel() {

    private val _snackbarMessage = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val snackbarMessage: SharedFlow<String> = _snackbarMessage.asSharedFlow()

    private val _selectedMapMode = MutableStateFlow(MapMode.DEFAULT)
    val selectedMapMode: StateFlow<MapMode> = _selectedMapMode.asStateFlow()

    private val _hasLocationPermission = MutableStateFlow(locationService.hasLocationPermission())
    val hasLocationPermission: StateFlow<Boolean> = _hasLocationPermission.asStateFlow()

    private val _isGpsEnabled = MutableStateFlow(locationService.isLocationEnabled())
    val isGpsEnabled: StateFlow<Boolean> = _isGpsEnabled.asStateFlow()

    private val _myLocation = MutableStateFlow<LiveCoordinate?>(null)
    val myLocation: StateFlow<LiveCoordinate?> = _myLocation.asStateFlow()

    private val _locationLoading = MutableStateFlow(false)
    val locationLoading: StateFlow<Boolean> = _locationLoading.asStateFlow()

    private val _locationError = MutableStateFlow<String?>(null)
    val locationError: StateFlow<String?> = _locationError.asStateFlow()

    val compassHeading: StateFlow<Float> = locationService.compassAzimuthDegrees()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), 0f)

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _searchResults = MutableStateFlow<List<PlaceSearchResult>>(emptyList())
    val searchResults: StateFlow<List<PlaceSearchResult>> = _searchResults.asStateFlow()

    private val _isSearching = MutableStateFlow(false)
    val isSearching: StateFlow<Boolean> = _isSearching.asStateFlow()

    private val _searchError = MutableStateFlow<String?>(null)
    val searchError: StateFlow<String?> = _searchError.asStateFlow()

    private val _selectedPlace = MutableStateFlow<PlaceSearchResult?>(null)
    val selectedPlace: StateFlow<PlaceSearchResult?> = _selectedPlace.asStateFlow()

    private val _focusedFriend = MutableStateFlow<FriendLiveStatus?>(null)
    val focusedFriend: StateFlow<FriendLiveStatus?> = _focusedFriend.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _addFriendCooldownSec = MutableStateFlow(0)
    val addFriendCooldownSec: StateFlow<Int> = _addFriendCooldownSec.asStateFlow()

    private val _pendingInviteCode = MutableStateFlow<String?>(null)
    val pendingInviteCode: StateFlow<String?> = _pendingInviteCode.asStateFlow()

    private var locationJob: Job? = null
    private var searchJob: Job? = null
    private var cooldownJob: Job? = null
    private var lastPushedMs: Long = 0L
    private var mapModeInitializedFromProfile = false
    private var failedAddAttempts = 0

    // --- FIRESTORE STREAMS WITH TWO-TIER ERROR UNWRAPPING ---

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeUserProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { profile ->
            if (profile != null && !mapModeInitializedFromProfile) {
                mapModeInitializedFromProfile = true
                _selectedMapMode.value = MapMode.fromNameSafe(profile.defaultMapMode)
            }
            UiState.Success(profile)
        }
        .catch { error ->
            val firestoreError = error.unwrapFirestoreError()
            if (firestoreError !is FirebaseFirestoreException && error is CancellationException) {
                throw error
            }
            emit(UiState.Error(firestoreError.userFriendlyMessage("Failed to load profile.")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val shareSessionsState: StateFlow<UiState<List<ShareCodeSession>>> =
        repository.observeOwnShareCodes(currentUserId)
            .map<List<ShareCodeSession>, UiState<List<ShareCodeSession>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = error.unwrapFirestoreError()
                if (firestoreError !is FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                emit(UiState.Error(firestoreError.userFriendlyMessage("Failed to load sharing status.")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val activeShareSession: StateFlow<ShareCodeSession?> = shareSessionsState
        .map { state ->
            when (state) {
                is UiState.Success -> state.data.firstOrNull { it.isEffectivelyActive() }
                else -> null
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), null)

    val friendsState: StateFlow<UiState<List<FriendEntry>>> = repository.observeFriends(currentUserId)
        .map<List<FriendEntry>, UiState<List<FriendEntry>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = error.unwrapFirestoreError()
            if (firestoreError !is FirebaseFirestoreException && error is CancellationException) {
                throw error
            }
            emit(UiState.Error(firestoreError.userFriendlyMessage("Failed to load friends.")))
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    val friendLiveStatuses: StateFlow<List<FriendLiveStatus>> = friendsState
        .flatMapLatest { state ->
            val list = (state as? UiState.Success)?.data.orEmpty()
            if (list.isEmpty()) {
                flowOf(emptyList())
            } else {
                combine(list.map { friend -> repository.observeFriendShareSession(friend) }) { arr ->
                    arr.toList()
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), emptyList())

    val historyState: StateFlow<UiState<List<LocationHistoryRecord>>> =
        repository.observeLocationHistory(currentUserId)
            .map<List<LocationHistoryRecord>, UiState<List<LocationHistoryRecord>>> {
                UiState.Success(it)
            }
            .catch { error ->
                val firestoreError = error.unwrapFirestoreError()
                if (firestoreError !is FirebaseFirestoreException && error is CancellationException) {
                    throw error
                }
                emit(UiState.Error(firestoreError.userFriendlyMessage("Failed to load location history.")))
            }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000L), UiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(initialDisplayName, initialEmail, initialPhotoUrl)
                .onFailure {
                    emitMessage(it.userFriendlyMessage("Unable to initialize your profile."))
                }
        }
        if (locationService.hasLocationPermission()) {
            startLocationTracking()
        }
    }

    // --- LOCATION PERMISSIONS & GPS ---

    fun onPermissionResult(granted: Boolean) {
        _hasLocationPermission.value = granted
        _isGpsEnabled.value = locationService.isLocationEnabled()
        if (granted) {
            _locationError.value = null
            startLocationTracking()
        } else {
            stopLocationTracking()
            _locationError.value = "Location permission denied. Enable it to show live GPS updates."
        }
    }

    fun refreshLocationStatus() {
        val hasPerm = locationService.hasLocationPermission()
        val gpsOn = locationService.isLocationEnabled()
        _hasLocationPermission.value = hasPerm
        _isGpsEnabled.value = gpsOn
        if (hasPerm && locationJob?.isActive != true) {
            startLocationTracking()
        }
    }

    private fun startLocationTracking() {
        if (!locationService.hasLocationPermission()) return
        _isGpsEnabled.value = locationService.isLocationEnabled()
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            _locationLoading.value = true
            _locationError.value = null
            val last = locationService.getLastKnownLocation()
            if (last != null) {
                _myLocation.value = last
                _locationLoading.value = false
                maybePushLocationIfSharing(last, force = true)
            }
            try {
                locationService.liveLocationUpdates(intervalMs = 5000L).collect { coord ->
                    _myLocation.value = coord
                    _locationLoading.value = false
                    _isGpsEnabled.value = true
                    _locationError.value = null
                    maybePushLocationIfSharing(coord)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _locationLoading.value = false
                _locationError.value = "Unable to receive GPS updates. Check location services."
            }
        }
    }

    private fun stopLocationTracking() {
        locationJob?.cancel()
        locationJob = null
        _locationLoading.value = false
    }

    private suspend fun maybePushLocationIfSharing(coord: LiveCoordinate, force: Boolean = false) {
        val active = activeShareSession.value ?: return
        if (!active.isEffectivelyActive()) return
        val now = System.currentTimeMillis()
        if (!force && now - lastPushedMs < 5000L) return
        lastPushedMs = now
        val profile = (profileState.value as? UiState.Success)?.data
        repository.pushLiveLocation(
            code = active.code,
            coord = coord,
            ownerName = profile?.displayName ?: active.ownerName,
            ownerPhotoUrl = profile?.photoUrl ?: active.ownerPhotoUrl,
            shareAccuracy = profile?.shareAccuracy ?: active.shareAccuracy
        )
    }

    // --- MAP LAYER & SEARCH ---

    fun selectMapMode(mode: MapMode, persistAsDefault: Boolean = false) {
        _selectedMapMode.value = mode
        if (persistAsDefault) {
            viewModelScope.launch {
                repository.updateUserProfile(defaultMapMode = mode)
                    .onSuccess { emitMessage("${mode.displayName} set as default.") }
                    .onFailure { emitMessage(it.userFriendlyMessage("Could not save map preference.")) }
            }
        }
    }

    fun onSearchQueryChanged(query: String) {
        _searchQuery.value = query
        _searchError.value = null
        searchJob?.cancel()
        if (query.trim().length < 2) {
            _searchResults.value = emptyList()
            _isSearching.value = false
            return
        }
        searchJob = viewModelScope.launch {
            delay(450L) // debounce Nominatim API
            _isSearching.value = true
            locationService.searchPlaces(query)
                .onSuccess { results ->
                    _searchResults.value = results
                    if (results.isEmpty()) {
                        _searchError.value = "No matching places found."
                    }
                }
                .onFailure { err ->
                    _searchResults.value = emptyList()
                    _searchError.value = err.message ?: "Place search failed."
                }
            _isSearching.value = false
        }
    }

    fun selectPlace(place: PlaceSearchResult) {
        _selectedPlace.value = place
        _searchQuery.value = place.shortName
        _searchResults.value = emptyList()
        _searchError.value = null
        _focusedFriend.value = null
    }

    fun clearSearch() {
        _searchQuery.value = ""
        _searchResults.value = emptyList()
        _searchError.value = null
        _selectedPlace.value = null
    }

    fun focusFriendOnMap(friendStatus: FriendLiveStatus) {
        _focusedFriend.value = friendStatus
    }

    fun clearFocusedFriend() {
        _focusedFriend.value = null
    }

    fun consumePendingInviteCode() {
        _pendingInviteCode.value = null
    }

    fun setPendingInviteCode(code: String) {
        val cleaned = code.trim().uppercase().replace("-", "").replace(" ", "")
        if (MapRepository.SHARE_CODE_REGEX.matches(cleaned)) {
            _pendingInviteCode.value = cleaned
        }
    }

    // --- LIVE LOCATION SHARING ---

    fun startSharing(expiryOption: ExpiryOption, replaceExisting: Boolean = false) {
        viewModelScope.launch {
            if (!locationService.hasLocationPermission()) {
                emitMessage("Grant location permission first to share your live GPS position.")
                return@launch
            }
            _isBusy.value = true
            val profile = (profileState.value as? UiState.Success)?.data
            val currentActive = activeShareSession.value?.code?.takeIf { replaceExisting }
            val result = repository.startShareSession(
                ownerName = profile?.displayName ?: "MAP User",
                ownerPhotoUrl = profile?.photoUrl,
                expiryOption = expiryOption,
                shareAccuracy = profile?.shareAccuracy ?: true,
                initialCoord = _myLocation.value,
                existingActiveCode = currentActive
            )
            result.onSuccess { session ->
                lastPushedMs = System.currentTimeMillis()
                emitMessage(
                    if (replaceExisting) "New share code ${MapRepository.formatCodeForDisplay(session.code)} generated."
                    else "Live sharing started (${expiryOption.label})."
                )
                _myLocation.value?.let { coord ->
                    maybePushLocationIfSharing(coord, force = true)
                }
            }.onFailure { err ->
                emitMessage(err.userFriendlyMessage("Could not start live sharing."))
            }
            _isBusy.value = false
        }
    }

    fun stopSharing() {
        val active = activeShareSession.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.revokeShareCode(active.code)
                .onSuccess {
                    emitMessage("Sharing stopped and access revoked immediately.")
                }
                .onFailure { err ->
                    emitMessage(err.userFriendlyMessage("Failed to revoke sharing."))
                }
            _isBusy.value = false
        }
    }

    fun updateActiveExpiry(expiryOption: ExpiryOption) {
        val active = activeShareSession.value ?: return
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateShareExpiry(active.code, expiryOption)
                .onSuccess { emitMessage("Sharing expiry updated to ${expiryOption.label}.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not update expiry.")) }
            _isBusy.value = false
        }
    }

    // --- FRIENDS ---

    fun addFriendByCode(rawCode: String, onSuccess: () -> Unit = {}) {
        if (_addFriendCooldownSec.value > 0) {
            emitMessage("Please wait ${_addFriendCooldownSec.value}s before trying another code.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.addFriendByShareCode(rawCode)
                .onSuccess { friend ->
                    failedAddAttempts = 0
                    emitMessage("${friend.friendName} added to Friends.")
                    onSuccess()
                }
                .onFailure { err ->
                    failedAddAttempts++
                    val waitSec = if (failedAddAttempts >= 3) 15 else 4
                    startAddCooldown(waitSec)
                    emitMessage(err.userFriendlyMessage("Could not validate share code."))
                }
            _isBusy.value = false
        }
    }

    private fun startAddCooldown(seconds: Int) {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (s in seconds downTo 1) {
                _addFriendCooldownSec.value = s
                delay(1000L)
            }
            _addFriendCooldownSec.value = 0
        }
    }

    fun removeFriend(friend: FriendEntry) {
        viewModelScope.launch {
            repository.removeFriend(friend.friendUid)
                .onSuccess {
                    if (_focusedFriend.value?.friend?.friendUid == friend.friendUid) {
                        _focusedFriend.value = null
                    }
                    emitMessage("${friend.friendName} removed.")
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not remove friend.")) }
        }
    }

    // --- PROFILE & SETTINGS ---

    fun updateProfileDetails(displayName: String, phoneNumber: String, onSuccess: () -> Unit = {}) {
        val cleanName = displayName.trim()
        if (cleanName.isEmpty() || cleanName.length > 60) {
            emitMessage("Name must be between 1 and 60 characters.")
            return
        }
        val cleanPhone = phoneNumber.trim()
        if (cleanPhone.length > 20) {
            emitMessage("Phone number is too long.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.updateUserProfile(
                displayName = cleanName,
                phoneNumber = cleanPhone
            ).onSuccess {
                emitMessage("Profile updated.")
                onSuccess()
            }.onFailure {
                emitMessage(it.userFriendlyMessage("Could not update profile."))
            }
            _isBusy.value = false
        }
    }

    fun updateShareAccuracy(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUserProfile(shareAccuracy = enabled)
                .onFailure { emitMessage(it.userFriendlyMessage("Could not update privacy setting.")) }
        }
    }

    fun updateHistoryEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUserProfile(historyEnabled = enabled)
                .onSuccess {
                    emitMessage(
                        if (enabled) "Location history saving enabled."
                        else "Location history saving paused."
                    )
                }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not update history setting.")) }
        }
    }

    fun updateDefaultExpiry(option: ExpiryOption) {
        viewModelScope.launch {
            repository.updateUserProfile(defaultExpiryMinutes = option.minutes)
                .onSuccess { emitMessage("Default sharing duration set to ${option.label}.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not update preference.")) }
        }
    }

    fun updateNotificationsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            repository.updateUserProfile(notificationsEnabled = enabled)
                .onFailure { emitMessage(it.userFriendlyMessage("Could not update notification setting.")) }
        }
    }

    // --- OPT-IN LOCATION HISTORY ---

    fun saveCurrentLocationToHistory(label: String, note: String?, onSuccess: () -> Unit = {}) {
        val profile = (profileState.value as? UiState.Success)?.data
        if (profile?.historyEnabled != true) {
            emitMessage("Enable Location History saving first to store records.")
            return
        }
        val coord = _myLocation.value
        if (coord == null) {
            emitMessage("Waiting for a GPS fix. Grant location permission and try again.")
            return
        }
        viewModelScope.launch {
            _isBusy.value = true
            repository.saveLocationHistory(
                coord = coord,
                placeLabel = label.ifBlank { "Saved Location" },
                note = note
            ).onSuccess {
                emitMessage("Location saved to history.")
                onSuccess()
            }.onFailure {
                emitMessage(it.userFriendlyMessage("Could not save location record."))
            }
            _isBusy.value = false
        }
    }

    fun deleteHistoryRecord(recordId: String) {
        viewModelScope.launch {
            repository.deleteHistoryRecord(recordId)
                .onSuccess { emitMessage("History record deleted.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not delete record.")) }
        }
    }

    fun clearAllHistory() {
        viewModelScope.launch {
            _isBusy.value = true
            repository.clearAllHistory()
                .onSuccess { emitMessage("Location history cleared.") }
                .onFailure { emitMessage(it.userFriendlyMessage("Could not clear history.")) }
            _isBusy.value = false
        }
    }

    fun emitMessage(msg: String) {
        _snackbarMessage.tryEmit(msg)
    }

    override fun onCleared() {
        super.onCleared()
        stopLocationTracking()
        searchJob?.cancel()
        cooldownJob?.cancel()
    }
}
