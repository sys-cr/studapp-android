// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.feature.events

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.studapp2.open.core.connect.SiteUrls
import de.studapp2.open.core.domain.IcalKeyAnswer
import de.studapp2.open.core.repository.AppPreferences
import de.studapp2.open.core.repository.IcalKeyRepository
import de.studapp2.open.core.util.suspendCatching
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * The two ways to the same subscription, decided by the site's discovery
 * (mirrors the iOS `CalendarSubscribeViewModel`):
 *
 * - With the `icalKey` feature the app-connect plugin hands the key out: one
 *   action, no browser, no copying. The key can be reset, which stops every
 *   subscription built on it.
 * - Without it the manual way remains, which [CalendarSubscribeSheet] drives
 *   on its own: open the Stud.IP publish page, create the key there, paste it.
 *
 * Either way the key is kept per organisation and the `webcal://` address goes
 * to the system calendar, which polls the feed by itself.
 */
class CalendarSubscribeViewModel(
    private val orgId: String,
    private val jsonApiBaseUrl: String,
    private val prefs: AppPreferences,
    private val keys: IcalKeyRepository,
) : ViewModel() {

    /**
     * What went wrong last; the sheet turns it into its own wording.
     * [TOO_MANY_NEW_KEYS]: the site made as many keys for the person as it
     * allows within the hour.
     */
    enum class Failure { FETCH, TOO_MANY_NEW_KEYS, RESET }

    /**
     * @property automatic The site named the key route, so one action does it.
     * @property working A call is in flight; the actions are blocked for that
     *   time so a second tap cannot open two dialogs.
     * @property failure The last failed attempt, `null` while nothing failed.
     * @property switchedOff The route answered that the site no longer hands
     *   the key out; the sheet shows the manual way with a short hint.
     * @property resetDone The last reset worked; the sheet says so.
     */
    data class UiState(
        val automatic: Boolean = false,
        val working: Boolean = false,
        val failure: Failure? = null,
        val switchedOff: Boolean = false,
        val resetDone: Boolean = false,
    )

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val available = keys.isAvailable()
            _state.update { it.copy(automatic = available && !it.switchedOff) }
        }
    }

    /**
     * Fetches the key and keeps it, then returns the `webcal://` address for
     * the system calendar; `null` when the route did not answer or the site
     * cannot be subscribed to.
     *
     * Called when the person asks for the subscription, not when the sheet
     * opens: the route creates a key where none exists, and that is a standing
     * read access to the calendar nobody should get by just looking.
     */
    suspend fun subscriptionFromStudIp(): String? {
        if (_state.value.working) return null
        _state.update { it.copy(working = true, failure = null, resetDone = false) }
        try {
            val subscription = when (val answer = keys.subscription()) {
                is IcalKeyAnswer.Key -> answer.subscription
                IcalKeyAnswer.TooManyNewKeys -> {
                    _state.update { it.copy(failure = Failure.TOO_MANY_NEW_KEYS) }
                    return null
                }
                IcalKeyAnswer.Unavailable -> {
                    _state.update { it.copy(failure = Failure.FETCH) }
                    return null
                }
                // The stored discovery is older than the site's switch: the
                // manual way still leads to the same subscription.
                IcalKeyAnswer.SwitchedOff -> {
                    _state.update { it.copy(automatic = false, switchedOff = true) }
                    return null
                }
            }
            // The plugin builds the address from the site it is served at, so
            // it has to name that site: an address on any other host or port
            // would send the calendar app – and the key with it – somewhere else.
            // The app's own rule is the fallback, here and for a site the
            // plugin could not build an address for.
            val url = subscription.subscribeUrl?.takeIf { SiteUrls.isWebcalOfSite(it, jsonApiBaseUrl) }
                ?: icalWebcalUrl(jsonApiBaseUrl, subscription.key)
            if (url == null) {
                _state.update { it.copy(failure = Failure.FETCH) }
                return null
            }
            // Kept so the manual field is filled if the route goes away, and
            // so the next subscription costs no round trip.
            if (isValidIcalKey(subscription.key)) keepKey(subscription.key)
            return url
        } finally {
            _state.update { it.copy(working = false) }
        }
    }

    /** Keeps [key] for the manual field; the subscription does not depend on it. */
    suspend fun keepKey(key: String) {
        suspendCatching { prefs.setIcalKey(orgId, key) }
    }

    /** Runs [resetKey] to its end, also when the sheet is closed meanwhile. */
    fun startReset(): Job = viewModelScope.launch { resetKey() }

    /**
     * Drops the key in Stud.IP and here, which stops every subscription built
     * on it. The next ask fetches a new one.
     */
    suspend fun resetKey() {
        if (_state.value.working) return
        _state.update { it.copy(working = true, failure = null, resetDone = false) }
        try {
            if (!keys.reset()) {
                _state.update { it.copy(failure = Failure.RESET) }
                return
            }
            keepKey("")
            _state.update { it.copy(resetDone = true) }
        } finally {
            _state.update { it.copy(working = false) }
        }
    }
}
