// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open

import de.studapp2.open.core.connect.ConnectLinkParser
import de.studapp2.open.core.connect.ConnectLinkResult

/**
 * Debug builds: the local test server from the developer's own Gradle
 * property `studip.dev.baseUrl` (or an untracked local.properties), offered
 * on the connect screen as `host[:port][/base/path]`. Plain http only to localhost /
 * 127.0.0.1, e.g. `http://localhost:8032` with `adb reverse tcp:8032 tcp:8032`.
 * The site data comes from its discovery like for any other site.
 */
internal fun devServerHost(): String? =
    (ConnectLinkParser.parseTypedAddress(BuildConfig.STUDIP_DEV_BASE_URL, debugBuild = true) as? ConnectLinkResult.Accepted)
        ?.request?.address
