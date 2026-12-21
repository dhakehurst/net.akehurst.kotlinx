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
//
// The types, from read-only to changeable:
//
// - Reference<R, T>: always has a key. ResolvableReference adds a settable resolved object; its key is fixed.
//   Implementations: ReferenceImmutable, ResolvableReferenceDefault, ManagedResolvableReference.
//   Use these as values, snapshots and elements of collections. Equal by key.
//
// - ReferenceHolder<R, out T>: a read-only view of a single-valued reference property, which may be unset
//   (hold no reference). Not a Reference, because an unset holder has no key; `current` gives the Reference
//   it holds, or null. Covariant in T, so a subtype can narrow the type of a property it redefines.
//   Implementations: ReferenceHolderComputed (a live computed value), ReferenceHolderImmutable (a fixed value).
//
// - MutableReference<R, T>: a ReferenceHolder whose key and resolved object can be changed, or unset.
//   Implementations: ManagedReference (type-checked, reports changes; use it in model code), MutableReferenceDefault.
//
// Holders are compared by identity; a holder never equals a Reference.
//
// The requirements this design meets (R1-R11), the reasons for it, and the simpler designs that were considered
// and rejected are in the "Design reasons" section of this module's README. Read it before changing these types.

/**
 * A key ([reference]) for an object of type [T], and the object itself once it has been looked up ([resolved]).
 * The key is never null: a reference that is not set is the absence of a reference (a null `Reference?`),
 * never a reference with a null key.
 *
 * One reference equals another if the key is the same.
 * Every implementation must follow this, comparing with any other Reference, using [referenceEquals]
 * and [referenceHashCode], so equality is the same whichever side it is called on.
 */
interface Reference<R : Any, out T : Any> {
    //val storeIdentity:List<R>
    val reference: R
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

    /**
     * Whether [value] can be set as the resolved object, without throwing. True unless the reference checks the type
     * of its resolved object (as [ManagedResolvableReference] does) and [value] is not of that type. Use it where the
     * type argument is not known, e.g. to call [resolutionFailed] instead of setting an object of the wrong type.
     */
    fun accepts(value: Any): Boolean = true

    /**
     * Resolves this reference to [value], for a resolver that does not know the type argument [T]
     * (a store's resolve uses it too). [value] is what the resolver found for the key, or null if it found nothing:
     * - found and [accepts]: set as [resolved] (RESOLVED);
     * - found but not accepted (wrong type): [resolutionFailed] (FAILED), nothing is thrown;
     * - not found: an object resolved earlier is kept; if there is none, [resolutionFailed] (FAILED).
     *
     * Returns true only if [value] was accepted and set as [resolved], so a resolver can report a target of the wrong
     * type without calling [accepts] first. A resolver whose "not found" is final whatever was resolved before calls
     * [resolutionFailed] instead of passing null.
     */
    fun resolveWith(value: Any?): Boolean = when {
        null != value && accepts(value) -> {
            @Suppress("UNCHECKED_CAST") // accepted: of the type this reference takes
            resolved = value as T
            true
        }
        null != value || null == resolved -> {
            resolutionFailed()
            false
        }
        else -> false // not found: keep the object resolved earlier
    }
}

/**
 * A read-only view of a single-valued reference property: it holds a reference, or nothing (it is unset).
 *
 * It is not itself a [Reference], because an unset holder has no key. [current] gives the reference
 * it holds, as a fixed snapshot, or null when it is unset. It is covariant in [T], so a subtype can expose
 * a redefined property with a narrower type.
 *
 * Holders are compared by identity: a holder is the property of one owner, never a value. It never equals a
 * [Reference]; compare `holder.current`, or the resolved objects, instead. A holder is never an element of a
 * collection of references: put [ResolvableReference]s there.
 */
interface ReferenceHolder<R : Any, out T : Any> {
    /** Whether this holder holds a reference (has a key). */
    val isSet: Boolean

    /** The key, or null if this holder is unset. */
    val referenceOrNull: R?

    /** The key. Reading it while this holder is unset throws IllegalStateException; use [referenceOrNull] or [isSet] first. */
    val reference: R

    /** The resolved object, or null if not resolved or unset. */
    val resolved: T?

    /** As for [Reference.resolution]. NOT_ATTEMPTED while unset. */
    val resolution: ResolutionState

    /** The reference held, as a fixed snapshot ([ReferenceImmutable] of the key and resolved object), or null if unset. */
    val current: Reference<R, T>?
}

/**
 * A [ReferenceHolder] whose key and resolved object can be changed, and which can be unset.
 * Use it for a single-valued reference property; expose it as a [ReferenceHolder] where it must be read-only.
 */
interface MutableReference<R : Any, T : Any> : ReferenceHolder<R, T> {
    /** Assigning a key sets this holder. Reading it while unset throws IllegalStateException. */
    override var reference: R

    /**
     * Setting a non-null value sets [resolution] to RESOLVED; setting null sets it to NOT_ATTEMPTED.
     * Setting a non-null value while unset throws IllegalStateException.
     */
    override var resolved: T?

    /**
     * Sets key and resolved object; [resolution] becomes RESOLVED if [value] is non-null, else NOT_ATTEMPTED.
     * A null [ref] unsets this holder, as [clear] does; [value] must then be null too,
     * else IllegalArgumentException is thrown (an unset holder has no resolved object).
     */
    fun set(ref: R?, value: T?)

    /** Unsets this holder: no key, no resolved object. Same as `set(null, null)`. */
    fun clear()

    /**
     * Whether [value] can be set as the resolved object, without throwing. True unless the holder checks the type
     * of its resolved object (as [ManagedReference] does) and [value] is not of that type. Use it where the type
     * argument is not known, e.g. to call [resolutionFailed] instead of setting an object of the wrong type.
     */
    fun accepts(value: Any): Boolean = true

    /**
     * Records that resolving was tried and failed: [resolved] becomes null and [resolution] FAILED.
     * Throws IllegalStateException while unset, because there is nothing to resolve.
     */
    fun resolutionFailed()

    /** Forgets any resolving: [resolved] becomes null and [resolution] NOT_ATTEMPTED. Does nothing while unset. */
    fun resetResolution()

    /**
     * Resolves the reference this holder holds to [value], for a resolver that does not know the type argument [T]
     * (a store's resolve uses it too). Does nothing while unset. [value] is what the resolver found for the key,
     * or null if it found nothing:
     * - found and [accepts]: set as [resolved] (RESOLVED);
     * - found but not accepted (wrong type): [resolutionFailed] (FAILED), nothing is thrown;
     * - not found: an object resolved earlier is kept; if there is none, [resolutionFailed] (FAILED).
     *
     * Returns true only if [value] was accepted and set as [resolved] (false while unset), so a resolver can report
     * a target of the wrong type without calling [accepts] first. A resolver whose "not found" is final whatever was
     * resolved before calls [resolutionFailed] instead of passing null.
     */
    fun resolveWith(value: Any?): Boolean = when {
        !isSet -> false // nothing to resolve
        null != value && accepts(value) -> {
            @Suppress("UNCHECKED_CAST") // accepted: of the type this holder takes
            resolved = value as T
            true
        }
        null != value || null == resolved -> {
            resolutionFailed()
            false
        }
        else -> false // not found: keep the object resolved earlier
    }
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

private fun unsetError(name: String): Nothing = throw IllegalStateException("Reference '$name' is not set")

private fun checkUnsetValue(value: Any?) {
    require(null == value) { "A reference with no key can't have a resolved object, got '$value'" }
}

data class ReferenceImmutable<R : Any, T : Any>(
    override val reference: R
) : Reference<R, T> {
    constructor(reference: R, resolved: T?) : this(reference) {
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
    override val reference: R,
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
    override val reference: R,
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

    /** False if [value] is not an instance of the expected type, which setting it as [resolved] would throw for. */
    override fun accepts(value: Any): Boolean = expectedType.isInstance(value)

    override fun equals(other: Any?): Boolean = referenceEquals(other)
    override fun hashCode(): Int = referenceHashCode()
    override fun toString(): String = "ManagedResolvableReference($reference)"
}

object ReferenceExt {
    /** This holder as a [MutableReference]; throws ClassCastException if it isn't one (e.g. a [ReferenceHolderImmutable]). */
    @Suppress("UNCHECKED_CAST") // T is only out-projected on ReferenceHolder; the holder's own type argument is the caller's
    inline val <REF : Any, T : Any> ReferenceHolder<REF, T>.mutable: MutableReference<REF, T>
        get() = this as MutableReference<REF, T>

    /** This holder as a [MutableReference], or null if it isn't one. */
    @Suppress("UNCHECKED_CAST") // as for mutable
    inline val <REF : Any, T : Any> ReferenceHolder<REF, T>.mutableOrNull: MutableReference<REF, T>?
        get() = this as? MutableReference<REF, T>
}

/**
 * A read-only [ReferenceHolder] whose value is computed: every read calls [compute] and gives what it returns now,
 * so it is one object for the owner's lifetime that follows the values it is computed from (e.g. a computed or
 * derived property, or a redefinition computed from other properties). Unset while [compute] returns null.
 * Nothing can be set or resolved into it: it is not a [MutableReference].
 */
class ReferenceHolderComputed<R : Any, T : Any>(private val compute: () -> Reference<R, T>?) : ReferenceHolder<R, T> {
    override val isSet: Boolean get() = null != compute()
    override val referenceOrNull: R? get() = compute()?.reference
    override val reference: R get() = compute()?.reference ?: unsetError("ReferenceHolderComputed")
    override val resolved: T? get() = compute()?.resolved
    override val resolution: ResolutionState get() = compute()?.resolution ?: ResolutionState.NOT_ATTEMPTED
    override val current: Reference<R, T>? get() = compute()?.let { ReferenceImmutable(it.reference, it.resolved) }

    override fun toString(): String = "ReferenceHolderComputed(${referenceOrNull ?: "<unset>"})"
}

/**
 * A read-only [ReferenceHolder] with a fixed value: it holds the reference with key [key] and resolved object
 * [resolved], or is unset when [key] is null. For a value that follows other values, use [ReferenceHolderComputed].
 * A null [key] with a non-null [resolved] throws IllegalArgumentException.
 */
class ReferenceHolderImmutable<R : Any, T : Any>(key: R?, resolved: T? = null) : ReferenceHolder<R, T> {
    init {
        if (null == key) checkUnsetValue(resolved)
    }

    override val referenceOrNull: R? = key
    override val resolved: T? = resolved
    override val isSet: Boolean get() = null != referenceOrNull
    override val reference: R get() = referenceOrNull ?: unsetError("ReferenceHolderImmutable")
    override val resolution: ResolutionState get() = resolutionFor(resolved)
    override val current: Reference<R, T>? get() = referenceOrNull?.let { ReferenceImmutable(it, resolved) }

    override fun toString(): String = "ReferenceHolderImmutable(${referenceOrNull ?: "<unset>"})"
}

/**
 * A [MutableReference] holder. Assigning a different key to [reference] keeps the resolved object.
 */
class MutableReferenceDefault<R : Any, T : Any>(
    //override val storeIdentity: List<R>,
    reference: R? = null,
) : MutableReference<R, T> {

    private var _reference: R? = reference

    override val isSet: Boolean get() = null != _reference

    override val referenceOrNull: R? get() = _reference

    override var reference: R
        get() = _reference ?: unsetError("MutableReferenceDefault")
        set(value) {
            _reference = value
        }

    override var resolved: T? = null
        set(value) {
            if (null != value && !isSet) unsetError("MutableReferenceDefault")
            field = value
            failed = false
        }

    // A failure is remembered with its key: assigning a different key to [reference] gives NOT_ATTEMPTED,
    // because the new key has not been tried yet.
    private var failed = false
    private var failedKey: R? = null

    override val resolution: ResolutionState
        get() = when {
            null != resolved -> ResolutionState.RESOLVED
            failed && failedKey == _reference -> ResolutionState.FAILED
            else -> ResolutionState.NOT_ATTEMPTED
        }

    override val current: Reference<R, T>?
        get() = _reference?.let { ReferenceImmutable(it, resolved) }

    override fun set(ref: R?, value: T?) {
        if (null == ref) checkUnsetValue(value)
        _reference = ref
        resolved = value
    }

    override fun resolutionFailed() {
        if (!isSet) unsetError("MutableReferenceDefault")
        resolved = null
        failed = true
        failedKey = _reference
    }

    override fun resetResolution() {
        resolved = null
    }

    override fun clear() = set(null, null)

    override fun toString(): String = "MutableReferenceDefault(${_reference ?: "<unset>"})"
}

/**
 * A [MutableReference] holder for a model property: it checks the type of the resolved object, and reports
 * each change of key or resolved object to [onChanged].
 *
 * [onChanged] is given fixed snapshots ([ReferenceImmutable]) of the reference before and after the change,
 * never this object, so a callback can safely put them in a collection. A null `old` means the holder was unset
 * before the change; a null `new` means it is unset after it.
 */
class ManagedReference<R : Any, T : Any>(
    // override val storeIdentity: List<R>,
    reference: R? = null,
    private val name: String,
    private val expectedType: KClass<*>,
    private val onChanged: ((old: Reference<R, T>?, new: Reference<R, T>?) -> Unit)? = null
) : MutableReference<R, T> {

    private var _reference: R? = reference
    private var _resolved: T? = null

    override var resolution: ResolutionState = ResolutionState.NOT_ATTEMPTED
        private set

    override val isSet: Boolean get() = null != _reference

    override val referenceOrNull: R? get() = _reference

    /**
     * Assigning a different key is the same as `set(newKey, null)`: the object resolved for the old key is
     * dropped, and onChanged is called. Assigning the same key does nothing.
     */
    override var reference: R
        get() = _reference ?: unsetError(name)
        set(value) {
            if (value != _reference) set(value, null)
        }

    override var resolved: T?
        get() = _resolved
        set(value) {
            if (isSet) {
                set(_reference, value)
            } else if (null != value) {
                unsetError(name)
            }
        }

    override val current: Reference<R, T>?
        get() = _reference?.let { ReferenceImmutable(it, _resolved) }

    /**
     * onChanged is called only when the key or the resolved object changes, not for a change of [resolution] alone.
     */
    override fun set(ref: R?, value: T?) {
        if (null == ref) checkUnsetValue(value)
        if (this._resolved != value || this._reference != ref) {
            val old = current
            value?.let { checkManagedReferenceType(name, expectedType, it) }
            this._reference = ref
            this._resolved = value
            this.resolution = resolutionFor(value)
            onChanged?.invoke(old, current)
        } else {
            // already set; setting null still forgets a failed attempt
            this.resolution = resolutionFor(value)
        }
    }

    override fun resolutionFailed() {
        if (!isSet) unsetError(name)
        set(_reference, null)
        resolution = ResolutionState.FAILED
    }

    override fun resetResolution() {
        set(_reference, null)
    }

    override fun clear() = set(null, null)

    /** False if [value] is not an instance of the expected type, which setting it as [resolved] would throw for. */
    override fun accepts(value: Any): Boolean = expectedType.isInstance(value)

    override fun toString(): String = "ManagedReference(${_reference ?: "<unset>"})"
}
