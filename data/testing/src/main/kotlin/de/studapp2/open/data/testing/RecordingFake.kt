// SPDX-License-Identifier: GPL-3.0-or-later
// SPDX-FileCopyrightText: 2026 Bodo Steffen
// Additional terms under GPL-3.0 section 7: see SUPPLEMENTAL-TERMS.txt

package de.studapp2.open.data.testing

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.util.Collections
import kotlin.coroutines.Continuation
import kotlin.reflect.KClass
import kotlin.reflect.jvm.kotlinFunction

/**
 * A relaxed fake of the interface [T] (typically a Room DAO) that records every
 * call, so a test can say "nothing was deleted" without listing each delete
 * method by hand – a DAO method added later is covered automatically.
 *
 * Unstubbed calls return an empty value: `Unit`, an empty collection, zero,
 * false, null for a nullable type, a single empty list for a `Flow<List<…>>`.
 */
class RecordingFake<T : Any>(private val type: KClass<T>) {
    /** One recorded call; the coroutine continuation of a suspend call is left out. */
    data class Call(val name: String, val args: List<Any?>)

    private val calls: MutableList<Call> = Collections.synchronizedList(mutableListOf())
    private val answers = mutableMapOf<String, (List<Any?>) -> Any?>()

    /** Every call so far, in order. */
    val recorded: List<Call> get() = calls.toList()

    /** Makes calls to the method [name] answer with [answer] (given the call's arguments). */
    fun stub(name: String, answer: (List<Any?>) -> Any?) {
        answers[name] = answer
    }

    @Suppress("UNCHECKED_CAST") // Proxy.newProxyInstance implements exactly [type].
    val instance: T = Proxy.newProxyInstance(type.java.classLoader, arrayOf(type.java)) { proxy, method, args ->
        when (method.name) {
            "toString" -> "RecordingFake<${type.simpleName}>"
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.firstOrNull()
            else -> {
                val params = args.orEmpty().toList()
                val plain = if (params.lastOrNull() is Continuation<*>) params.dropLast(1) else params
                calls += Call(method.name, plain)
                answers[method.name]?.invoke(plain) ?: emptyValue(method)
            }
        }
    } as T

    private fun emptyValue(method: Method): Any? {
        val returnType = method.kotlinFunction?.returnType
        if (returnType?.isMarkedNullable == true) return null
        val classifier = returnType?.classifier ?: method.returnType.kotlin
        if (classifier == Flow::class) {
            val ofList = returnType?.arguments?.firstOrNull()?.type?.classifier == List::class
            return if (ofList) flowOf(emptyList<Any>()) else emptyFlow<Any>()
        }
        return EMPTY_VALUES[classifier]
            ?: throw UnsupportedOperationException("stub ${type.simpleName}.${method.name}: $classifier")
    }

    private companion object {
        val EMPTY_VALUES: Map<KClass<*>, Any> = mapOf(
            Unit::class to Unit,
            List::class to emptyList<Any>(),
            Collection::class to emptyList<Any>(),
            Iterable::class to emptyList<Any>(),
            Set::class to emptySet<Any>(),
            Map::class to emptyMap<Any, Any>(),
            Int::class to 0,
            Long::class to 0L,
            Boolean::class to false,
            String::class to "",
        )
    }
}

/** A [RecordingFake] of [T]. */
inline fun <reified T : Any> recordingFake(): RecordingFake<T> = RecordingFake(T::class)
