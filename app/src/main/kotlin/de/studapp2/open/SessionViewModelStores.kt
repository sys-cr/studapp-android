// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import de.studapp2.open.core.domain.SessionState

/**
 * Holds the screen models of one signed-in session, apart from the Activity's own.
 *
 * Screen models are created with the session's organisation as a parameter. Kept
 * in the Activity's store, a model built for one account would be handed back after
 * signing out and into another, because a store returns the existing instance for
 * a class and ignores new parameters. The overview would then read the old account's
 * wiped cache and refresh with its deleted tokens; the 401 that follows signs
 * the new session out.
 *
 * Living in an Activity-scoped [ViewModel] itself, the store survives rotation and
 * other recreations, and is replaced as soon as the session changes.
 */
internal class SessionViewModelStores : ViewModel() {
    private var sessionKey: String? = null
    private var store = ViewModelStore()

    /** The store for [key]; a different key clears the previous session's models. */
    fun storeFor(key: String): ViewModelStore {
        if (key != sessionKey) {
            store.clear()
            store = ViewModelStore()
            sessionKey = key
        }
        return store
    }

    /** Drops the session's models as soon as it ends, so none keeps working on. */
    fun endSession() {
        store.clear()
        store = ViewModelStore()
        sessionKey = null
    }

    override fun onCleared() {
        store.clear()
    }

    internal companion object {
        /** A new sign-in is a new session even for the same organisation. */
        fun keyOf(session: SessionState): String = "${session.orgId}@${session.loggedInAt}"
    }
}

/** Runs [content] with screen models scoped to [session]. */
@Composable
internal fun SessionViewModelScope(session: SessionState, content: @Composable () -> Unit) {
    val stores: SessionViewModelStores = viewModel()
    val key = SessionViewModelStores.keyOf(session)
    val owner = remember(key) {
        val store = stores.storeFor(key)
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = store
        }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { content() }
}

/**
 * Holds the models of the pages open right now, each page in a store of its
 * own. Living in the session's store, they survive rotation and end with the session.
 */
internal class PageViewModelStores : ViewModel() {
    private val stores = mutableMapOf<String, ViewModelStore>()

    /** The store of the page [key]; a new one once the page was closed. */
    fun storeFor(key: String): ViewModelStore = stores.getOrPut(key) { ViewModelStore() }

    /** The page is gone: its models go too, with everything they hold. */
    fun close(key: String) {
        stores.remove(key)?.clear()
    }

    override fun onCleared() {
        stores.values.forEach { it.clear() }
        stores.clear()
    }
}

/**
 * Runs [content] with screen models that live as long as the page [key] is
 * open. Opened again, the page starts fresh instead of showing what it had.
 */
@Composable
internal fun PageViewModelScope(key: String, content: @Composable () -> Unit) {
    val stores: PageViewModelStores = viewModel()
    val activity = LocalActivity.current
    val owner = remember(stores, key) {
        object : ViewModelStoreOwner {
            override val viewModelStore: ViewModelStore = stores.storeFor(key)
        }
    }
    DisposableEffect(stores, key) {
        // A rotation also takes the page off the screen, but it stays open.
        onDispose { if (activity?.isChangingConfigurations != true) stores.close(key) }
    }
    CompositionLocalProvider(LocalViewModelStoreOwner provides owner) { content() }
}
