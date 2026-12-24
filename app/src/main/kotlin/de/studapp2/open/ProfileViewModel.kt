// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.domain.UserProfile
import de.studapp2.open.core.repository.UserRepository
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * The signed-in person's profile for the profile card, cache first as on iOS:
 * the profile stored on this device shows at once, then a live read of
 * `/users/me` replaces it. When that read fails – offline, for example – the
 * stored profile stays; only without one does the card show its error.
 */
class ProfileViewModel(
    private val orgId: String,
    private val userRepository: UserRepository,
) : ViewModel() {

    private val _profile = MutableStateFlow<UserProfile?>(null)
    val profile: StateFlow<UserProfile?> = _profile.asStateFlow()

    private val _loading = MutableStateFlow(true)
    val loading: StateFlow<Boolean> = _loading.asStateFlow()

    private var loadJob: Job? = null

    /** Whether the shown profile was read from the server. */
    private var isLive = false

    init {
        load()
    }

    /** Reads again unless the server has answered or is being asked, e.g. after an offline start. */
    fun loadIfMissing() {
        if (!isLive && loadJob?.isActive != true) load()
    }

    /** Shows the stored profile, then reads `/users/me` live: the user is looking straight at this data. */
    fun load() {
        loadJob = viewModelScope.launch {
            _loading.value = true
            if (_profile.value == null) {
                _profile.value = suspendCatching { userRepository.storedProfile(orgId) }.getOrNull()
            }
            suspendCatching { userRepository.fetchProfile(orgId, refresh = true) }.getOrNull()
                ?.let {
                    _profile.value = it
                    isLive = true
                }
            _loading.value = false
        }
    }
}
