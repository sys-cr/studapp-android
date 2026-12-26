// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * Author, copyright year and licence of the app: the one place the
 * attribution comes from.
 *
 * Settings › About renders these values as the app's Appropriate Legal
 * Notices in the sense of the GPL: author and copyright, the licence with its
 * additional terms, the right to convey, the absence of warranty and the
 * bundled licence texts. The additional terms under GPL-3.0 section 7
 * (SUPPLEMENTAL-TERMS.txt) require these notices to keep the author
 * attribution and the licence notice; wording, place and design are free.
 */
object AppAttribution {
    /** Original author. */
    const val AUTHOR = "Bodo Steffen"

    /** Year of the copyright notice. */
    const val COPYRIGHT_YEAR = "2026"

    /** Project website. */
    const val WEBSITE_URL = "https://studapp2.de"

    /**
     * Website opened from the app: the `from=app` marker so the site can show
     * its voluntary donation prompt, plus `lang=en` in English so it shows the
     * English prompt (German is the site default and needs no parameter). An
     * external browser gets no other signal that the visit came from the app.
     * The markers are added only here; [WEBSITE_URL] itself stays clean for
     * display and the legal notices.
     */
    fun websiteFromApp(english: Boolean): String =
        if (english) "$WEBSITE_URL?from=app&lang=en" else "$WEBSITE_URL?from=app"

    /**
     * Support of the app itself. Reports about barriers in the app go here,
     * not to the institution: the app, not the site, is what they are about.
     */
    const val SUPPORT_EMAIL = "support@studapp2.de"

    /** SPDX identifier of the licence; the additional terms apply on top of it. */
    const val LICENSE_ID = "GPL-3.0-or-later"

    /** Asset directory the build copies the licence texts from the repository root into. */
    const val LICENSE_ASSET_DIR = "licenses"
}

/**
 * A licence text shipped with the app, read from the assets at [assetPath].
 * A [tabular] text is laid out in columns and is shown as written, not
 * reflowed into paragraphs.
 */
enum class LicenseDocument(val fileName: String, val tabular: Boolean = false) {
    /** The GNU General Public License, version 3, verbatim. */
    Gpl("GPL-3.0-or-later.txt"),

    /** Additional terms under section 7: attribution, origin, names and marks. */
    SupplementalTerms("SUPPLEMENTAL-TERMS.txt"),

    /** Additional permission under section 7 for distribution through the app stores. */
    StoreException("LICENSE.STORE-EXCEPTION.md"),

    /** The third-party components in the app and the licence each keeps. */
    ThirdPartyNotices("THIRD-PARTY-NOTICES", tabular = true),

    /** The licence texts of these components: everything in the repository's `legal/`, in one file. */
    ComponentLicenses("COMPONENT-LICENSES.txt"),
    ;

    /** Path inside the APK's assets. */
    val assetPath: String get() = "${AppAttribution.LICENSE_ASSET_DIR}/$fileName"
}
