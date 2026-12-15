/*
 * Copyright (C) 2026 Dr. David H. Akehurst (https://dr.david.h.akehurst.net)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *          http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package net.akehurst.kotlinx.utils

import kotlin.reflect.KClass

// --- Reference values ---

/**
 * One reference equals another if the reference is the same.
 * Every implementation must follow this, comparing with any other Reference, using [referenceEquals]
 * and [referenceHashCode], so equality is the same whichever side it is called on.
 */
interface Reference<R : Any, out T : Any> {
    //val storeIdentity:List<R>
    val reference: R?
    val resolved: T?

    /**
     * Whether resolving this reference has been tried, and with what result.
     * It never affects equality or hash code.
     * The default, for read-only references, is [ResolutionState.RESOLVED] if [resolved] is set,
     * else [ResolutionState.NOT_ATTEMPTED].
     */
    val resolution: ResolutionState
        get() = if (null != resolved) ResolutionState.RESOLVED else ResolutionState.NOT_ATTEMPTED
}

/** The state of resolving a [Reference]: not tried yet, resolved, or tried and failed. */
enum class ResolutionState { NOT_ATTEMPTED, RESOLVED, FAILED }

/**
 * A reference whose key is fixed, but whose resolved object can be set, e.g. by a store's resolve.
 * Use these for references held in collections, so their key (and so their hash code) can't change.
 */
interface ResolvableReference<R : Any, T : Any> : Reference<R, T> {
    /** Setting a non-null value sets [resolution] to RESOLVED; setting null sets it to NOT_ATTEMPTED. */
    override var resolved: T?

    /** Stored by implementations; changed by setting [resolved], [resolutionFailed] and [resetResolution]. */
    override val resolution: ResolutionState

    /** Records that resolving was tried and failed: [resolved] becomes null and [resolution] FAILED. */
    fun resolutionFailed()

    /** Forgets any resolving: [resolved] becomes null and [resolution] NOT_ATTEMPTED. */
    fun resetResolution()
}

/**
 * A reference whose key can also be changed. Use these for a single-valued reference property,
 * never as an element of a collection or a map key, because equality and hash code follow the key.
 */
interface MutableReference<R : Any, T : Any> : ResolvableReference<R, T> {
    override var reference: R?

    /** Sets key and resolved object; [resolution] becomes RESOLVED if [value] is non-null, else NOT_ATTEMPTED. */
    fun set(ref: R?, value: T?)

    /** Same as `set(null, null)`. */
    fun clear()
}

/** The resolution state that setting [resolved] to [value] gives. */
internal fun resolutionFor(value: Any?): ResolutionState = if (null != value) ResolutionState.RESOLVED else ResolutionState.NOT_ATTEMPTED

/** Equality for [Reference] implementations: equal to any other Reference with the same key. */
fun Reference<*, *>.referenceEquals(other: Any?): Boolean = other is Reference<*, *> && other.reference == this.reference

/** Hash code for [Reference] implementations, consistent with [referenceEquals]. */
fun Reference<*, *>.referenceHashCode(): Int = reference.hashCode()

/** The type check used by the managed references: [element] must be an instance of [expectedType]. */
internal fun checkManagedReferenceType(name: String, expectedType: KClass<*>, element: Any) {
    if (!expectedType.isInstance(element)) {
        throw IllegalArgumentException(
            "Managed Reference violation on '$name': Expected reference to '${expectedType.simpleName}', but got '${element::class.simpleName}'."
        )
    }
}

data class ReferenceImmutable<R : Any, T : Any>(
    override val reference: R?
) : Reference<R, T> {
    constructor(reference: R?, resolved: T?) : this(reference) {
        this.resolved = resolved
    }

    // Set only by the constructor; kept out of the primary constructor so equality stays based on reference only.
    override var resolved: T? = null
        private set

    override fun equals(other: Any?): Boolean = referenceEquals(other)
    override fun hashCode(): Int = referenceHashCode()
}


/** A reference with a fixed key whose resolved object can be set. */
class ResolvableReferenceDefault<R : Any, T : Any>(
    override val reference: R?,
    resolved: T? = null
) : ResolvableReference<R, T> {
    override var resolved: T? = resolved
        set(value) {
            field = value
            resolution = resolutionFor(value)
        }

    override var resolution: ResolutionState = resolutionFor(resolved)
        private set

    override fun resolutionFailed() {
        resolved = null
        resolution = ResolutionState.FAILED
    }

    override fun resetResolution() {
        resolved = null
    }

    override fun equals(other: Any?): Boolean = referenceEquals(other)
    override fun hashCode(): Int = referenceHashCode()
    override fun toString(): String = "ResolvableReference($reference)"
}

/** A reference with a fixed key whose resolved object can be set, and must be an instance of [expectedType]. */
class ManagedResolvableReference<R : Any, T : Any>(
    override val reference: R?,
    private val name: String,
    private val expectedType: KClass<*>,
    resolved: T? = null
) : ResolvableReference<R, T> {

    override var resolved: T? = resolved?.also { checkManagedReferenceType(name, expectedType, it) }
        set(value) {
            value?.let { checkManagedReferenceType(name, expectedType, it) }
            field = value
            resolution = resolutionFor(value)
        }

    override var resolution: ResolutionState = resolutionFor(resolved)
        private set

    override fun resolutionFailed() {
        resolved = null
        resolution = ResolutionState.FAILED
    }

    override fun resetResolution() {
        resolved = null
    }

    override fun equals(other: Any?): Boolean = referenceEquals(other)
    override fun hashCode(): Int = referenceHashCode()
    override fun toString(): String = "ManagedResolvableReference($reference)"
}

object ReferenceExt {
    inline val <REF : Any, T : Any> Reference<REF, T>.mutable get() = this as MutableReference
    inline val <REF : Any, T : Any> Reference<REF, T>.mutableOrNull get() = this as? MutableReference
}

data class MutableReferenceDefault<R : Any, T : Any>(
    //override val storeIdentity: List<R>,
    override var reference: R? = null,
) : MutableReference<R, T> {
    override var resolved: T? = null
        set(value) {
            field = value
            failed = false
        }

    // Not in the primary constructor, so they are not part of equals, hashCode, toString or copy.
    // A failure is remembered with its key: assigning a different key to [reference] gives NOT_ATTEMPTED,
    // because the new key has not been tried yet.
    private var failed = false
    private var failedKey: R? = null

    override val resolution: ResolutionState
        get() = when {
            null != resolved -> ResolutionState.RESOLVED
            failed && failedKey == reference -> ResolutionState.FAILED
            else -> ResolutionState.NOT_ATTEMPTED
        }

    override fun set(ref: R?, value: T?) {
        reference = ref
        resolved = value
    }

    override fun resolutionFailed() {
        resolved = null
        failed = true
        failedKey = reference
    }

    override fun resetResolution() {
        resolved = null
    }

    override fun clear() = set(null, null)

    override fun equals(other: Any?): Boolean = referenceEquals(other)
    override fun hashCode(): Int = referenceHashCode()
}

class ManagedReference<R : Any, T : Any>(
    // override val storeIdentity: List<R>,
    reference: R? = null,
    private val name: String,
    private val expectedType: KClass<*>,
    private val onChanged: ((old: Reference<R, T>, new: Reference<R, T>) -> Unit)? = null
) : MutableReference<R, T> {

    private var _reference: R? = reference
    private var _resolved: T? = null

    override var resolution: ResolutionState = ResolutionState.NOT_ATTEMPTED
        private set

    /**
     * Assigning a different key is the same as `set(newKey, null)`: the object resolved for the old key is
     * dropped, and onChanged is called. Assigning the same key does nothing.
     */
    override var reference: R?
        get() = _reference
        set(value) {
            if (value != _reference) set(value, null)
        }

    override var resolved: T?
        get() = _resolved
        set(value) {
            set(reference, value)
        }

    /**
     * onChanged is given fixed snapshots of the reference before and after the change, never this object,
     * so a callback can safely put them in a collection. It is called only when the key or the resolved object
     * changes, not for a change of [resolution] alone.
     */
    override fun set(ref: R?, value: T?) {
        if (this._resolved != value || this.reference != ref) {
            val old = ReferenceImmutable(reference, resolved)
            value?.let { checkManagedReferenceType(name, expectedType, it) }
            this._reference = ref
            this._resolved = value
            this.resolution = resolutionFor(value)
            onChanged?.invoke(old, ReferenceImmutable(ref, value))
        } else {
            // already set; setting null still forgets a failed attempt
            this.resolution = resolutionFor(value)
        }
    }

    override fun resolutionFailed() {
        set(reference, null)
        resolution = ResolutionState.FAILED
    }

    override fun resetResolution() {
        set(reference, null)
    }

    override fun clear() = set(null, null)

    override fun equals(other: Any?): Boolean = referenceEquals(other)
    override fun hashCode(): Int = referenceHashCode()

    override fun toString(): String = "ManagedReference($reference)"
}
