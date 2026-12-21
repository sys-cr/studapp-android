// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.core.domain

/**
 * App-internal accessibility mode – a user-controllable reinforcement **beyond**
 * the WCAG 2.2 AA baseline. Orthogonal to the system
 * accessibility flags (high-contrast, reduce-motion). Mirrors the iOS
 * `AccessibilityMode` enum so the setting is identical across platforms.
 */
enum class AccessibilityMode {
    /** Default behaviour, WCAG 2.2 AA compatible. */
    Standard,

    /** Low-barrier: opaque surfaces instead of the translucent Aurora wash,
     *  stronger borders. User-controllable via Settings. */
    LowBarrier,
}
