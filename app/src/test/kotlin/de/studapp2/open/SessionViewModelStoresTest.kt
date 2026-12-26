// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A screen model built for one signed-in account must not be handed to the next.
 * Otherwise the overview of a new session would read the old account's wiped
 * cache and refresh with its deleted tokens, and the 401 would sign the new
 * session out.
 */
class SessionViewModelStoresTest {

    class Probe : ViewModel() {
        var cleared = false
        override fun onCleared() {
            cleared = true
        }
    }

    private fun probeIn(store: ViewModelStore): Probe {
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = store
        }
        return ViewModelProvider(owner)[Probe::class.java]
    }

    @Test
    fun `the same session keeps its models, for example across a rotation`() {
        val stores = SessionViewModelStores()

        val first = probeIn(stores.storeFor("campus@100"))
        val again = probeIn(stores.storeFor("campus@100"))

        assertSame(first, again)
        assertFalse(first.cleared)
    }

    @Test
    fun `signing in to another account gets fresh models and ends the old ones`() {
        val stores = SessionViewModelStores()
        val old = probeIn(stores.storeFor("nord@100"))

        val fresh = probeIn(stores.storeFor("campus@200"))

        assertNotSame(old, fresh)
        assertTrue("the old account's model must stop working", old.cleared)
    }

    @Test
    fun `signing in again to the same organisation is a new session too`() {
        val stores = SessionViewModelStores()
        val old = probeIn(stores.storeFor("campus@100"))

        val fresh = probeIn(stores.storeFor("campus@300"))

        assertNotSame(old, fresh)
        assertTrue(old.cleared)
    }

    @Test
    fun `a closed page lets its models go and starts fresh when opened again`() {
        val pages = PageViewModelStores()
        val open = probeIn(pages.storeFor("courseware-a"))
        val other = probeIn(pages.storeFor("courseware-b"))
        assertSame(open, probeIn(pages.storeFor("courseware-a")))

        pages.close("courseware-a")

        assertTrue(open.cleared)
        assertFalse(other.cleared)
        assertNotSame(open, probeIn(pages.storeFor("courseware-a")))
    }

    @Test
    fun `the open pages end with their session`() {
        val session = ViewModelStore()
        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = session
        }
        val page = probeIn(ViewModelProvider(owner)[PageViewModelStores::class.java].storeFor("courseware-a"))

        session.clear()

        assertTrue(page.cleared)
    }

    @Test
    fun `ending a session clears its models before the next sign-in`() {
        val stores = SessionViewModelStores()
        val model = probeIn(stores.storeFor("campus@100"))

        stores.endSession()

        assertTrue(model.cleared)
        assertNotSame(model, probeIn(stores.storeFor("campus@100")))
    }
}
