// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.auth.attestation

import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/** A key provider with software EC keys and a made-up chain. */
internal class FakeDeviceKeyProvider : DeviceKeyProvider {
    val chain = listOf(byteArrayOf(1, 2, 3), byteArrayOf(4, 5))
    val challenges = mutableListOf<ByteArray>()
    var failCreate = false

    /** Thrown by [sign]: the Keystore cannot use the key right now. */
    var signFailure: Exception? = null
    private val keys = linkedMapOf<String, KeyPair>()
    private var created = 0

    fun publicKey(alias: String): PublicKey = keys.getValue(alias).public

    override fun newAlias(orgId: String) = "$orgId#${++created}"

    override fun createAttested(alias: String, challenge: ByteArray): List<ByteArray> {
        check(!failCreate) { "keystore unavailable" }
        challenges += challenge
        keys[alias] = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
            .generateKeyPair()
        return chain
    }

    override fun sign(alias: String, message: ByteArray): ByteArray? {
        signFailure?.let { throw it }
        val key = keys[alias]?.private ?: return null
        return Signature.getInstance("SHA256withECDSA").run {
            initSign(key)
            update(message)
            sign()
        }
    }

    override fun aliases(orgId: String) = keys.keys.filter { it.startsWith("$orgId#") }

    override fun delete(alias: String) {
        keys.remove(alias)
    }
}

/** [KnownDeviceKeys] in memory. */
internal class InMemoryKnownDeviceKeys : KnownDeviceKeys {
    private val aliases = mutableMapOf<String, String>()

    override fun deviceKey(orgId: String): String? = aliases[orgId]

    override suspend fun saveDeviceKey(orgId: String, alias: String?) {
        if (alias == null) aliases.remove(orgId) else aliases[orgId] = alias
    }
}
