# kotlinx-utils

Small multiplatform helpers used by the other kotlinx modules: glob patterns, observable values and
references, derived (computed) values, reference stores, unique identities, lazy values computed by a `suspend` function, and a
JSON serializer for `Any`.

```kotlin
val kotlinFiles = "src/**/*.kt".toRegexFromGlob('/')
kotlinFiles.matches("src/main/App.kt")   // true

val config by asyncLazy { loadConfig() } // loadConfig() is a suspend function
config()                                 // computed once, on first call

UniqueIdentityGenerator.GLOBAL.generate("node")   // "node_0", then "node_1", ...
```

## Contents

- [Setup](#setup)
- [Glob patterns](#glob-patterns)
- [Values](#values)
- [Derived values](#derived-values)
- [References](#references)
- [Reference stores](#reference-stores)
- [Unique identities](#unique-identities)
- [Async lazy values](#async-lazy-values)
- [Serializing `Any` to JSON](#serializing-any-to-json)
- [Other helpers](#other-helpers)
- [JS only](#js-only)
- [API](#api)

## Setup

The module is published to Maven Central under the group `net.akehurst.kotlinx`. It is built for
JVM, JS and Wasm (JS). The macOS (Arm64) target is switched off for now, because it needs Xcode to build.

```kotlin
// build.gradle.kts
kotlin {
    sourceSets {
        commonMain {
            dependencies {
                implementation("net.akehurst.kotlinx:kotlinx-utils:<version>")
            }
        }
    }
}
```

## Glob patterns

`String.toRegexFromGlob(separator, options)` turns a glob into a `Regex`. The `separator` is the
character between the parts of a name: `'/'` for file paths, `'.'` for Kotlin qualified names.

```kotlin
import net.akehurst.kotlinx.text.toRegexFromGlob

"com.example.**".toRegexFromGlob('.').matches("com.example.model.Person")   // true
"*.kt".toRegexFromGlob('/').matches("src/App.kt")                         // false: * stops at '/'
```

| Glob | Matches |
|---|---|
| `*` | Any characters except the separator, including none |
| `**` as a whole part (`**/`, `/**/`, `/**`, or the whole glob) | Zero or more whole parts: `**/b` matches `b` and `a/x/b` |
| `**` inside a part (e.g. `a**b`) | The same as `*` |
| `?` | Exactly one character, not the separator |
| `[abc]`, `[a-z]` | One of the characters, never the separator |
| `[!abc]` | One character not in the list, never the separator |
| `{a,b,c}` | Any one of the alternatives |
| `\` | Makes the next character literal, e.g. `\*`, `\{` or `\d` (a `d`, not a digit). A `\` at the end matches a `\` |

An unmatched `[`, `]` or `{` throws an exception. The whole name must match, as with `Regex.matches`.

## Values

A `Value<T>` wraps a value behind `get()`. `MutableValue<T>` adds `set()`.

| Class | Use |
|---|---|
| `ValueImmutable(value)` | A value that never changes |
| `MutableValueDefault(value)` | A value you can change |
| `ManagedValue(value, name, expectedType, onChanged)` | A value that checks its type and reports changes |

```kotlin
val title = ManagedValue<Any>("draft", "title", String::class) { old, new -> println("$old -> $new") }

title.set("final")   // prints "draft -> final"
title.set(42)        // throws IllegalArgumentException: not a String
```

`set(x)` and assigning `title.value = x` behave the same: the type is checked, and `onChanged` is
called. Both do nothing if the new value equals the current one. The starting value is checked too
(but doesn't call `onChanged`). `null` is always allowed. Two `ManagedValue` objects are only equal if
they are the same object.

`accepts(value)` says whether `set(value)` would succeed without throwing: `null` or an instance of the
expected type for a `ManagedValue`, anything for other `MutableValue`s. Use it where the type argument is
not known, e.g. `if (holder.accepts(x)) holder.set(x)`, in place of catching the exception.

`ValueExt.mutable` casts a `Value` to `MutableValue`.

## Derived values

A `Derived<T>` is the read-only counterpart of `Value<T>` for computed properties: it stores nothing
and computes its value each time `get()` is called. `MutableDerived<T>` adds `set()`, for derived
values that have an inverse: `set` writes the stored values the derivation reads, so that it then
gives the new value.

| Class | Use |
|---|---|
| `DerivedDefault(derivation)` | A value computed by `derivation` |
| `ManagedDerived(name, expectedType, derivation)` | The same, and checks the type of each computed value, like `ManagedValue` |
| `ManagedMutableDerived(name, expectedType, derivation, inverse)` | A `ManagedDerived` that can be set; `set(x)` calls `inverse(x)` |

```kotlin
class Person(var first: String, var last: String) {
    val fullName = ManagedMutableDerived<String>("fullName", String::class,
        derivation = { "$first $last" },
        inverse = { v -> first = v.substringBefore(' '); last = v.substringAfter(' ') },
    )
}

val p = Person("Ada", "Byron")
p.fullName.get()                  // "Ada Byron"
p.fullName.set("Ada Lovelace")    // p.last is now "Lovelace"
```

`ManagedDerived` throws `IllegalStateException`, naming the property, if the derivation gives a value
of the wrong type. `null` is always allowed. `DerivedExt.mutable` casts a `Derived` to `MutableDerived`.

Derived collections, whose content is computed in the same way, are in `kotlinx-collections`.

## References

A `Reference<R, T>` holds a key (`reference`, of type `R`) for an object of type `T`, and the object
itself once it has been looked up (`resolved`). A reference can exist before the object it points to,
and be resolved later from a [reference store](#reference-stores).

The key of a `Reference` is never null. A reference that is not set is the absence of a reference
(a null `Reference?`), not a reference with a null key.

| Interface | Key | Resolved object | Use for |
|---|---|---|---|
| `Reference` | fixed | read only | Reading |
| `ResolvableReference` (a `Reference`) | fixed | can be set, e.g. by a store's `resolve` | Elements of collections of references |
| `ReferenceHolder` (a holder, not a `Reference`) | fixed or computed, may be unset | read only | A read-only, covariant view of a single-valued reference property |
| `MutableReference` (a `ReferenceHolder`) | can change, or be unset | can be set | A single-valued reference property |

| Class | Interface | Use |
|---|---|---|
| `ReferenceImmutable(reference, resolved)` | `Reference` | A fixed reference, e.g. a snapshot |
| `ResolvableReferenceDefault(reference, resolved)` | `ResolvableReference` | A collection element |
| `ManagedResolvableReference(reference, name, expectedType, resolved)` | `ResolvableReference` | A collection element that checks the type of the resolved object |
| `ReferenceHolderComputed(compute)` | `ReferenceHolder` | A computed or derived property: every read gives what `compute` returns now; unset while it returns null |
| `ReferenceHolderImmutable(key, resolved)` | `ReferenceHolder` | A holder with a fixed value; unset when `key` is null |
| `MutableReferenceDefault(reference)` | `MutableReference` | A property you can change with `set(ref, value)` and `clear()` |
| `ManagedReference(reference, name, expectedType, onChanged)` | `MutableReference` | A property that checks the type of the resolved object and reports changes. Use it for the properties of model objects |

### Reference holders

A `ReferenceHolder<R, out T>` holds a reference or nothing: a single-valued property can be unset.
Because an unset holder has no key, a holder is not itself a `Reference`. It is read-only and covariant
in `T`, so a model API can expose a property as a `ReferenceHolder`, and a subtype can redefine it with
a narrower type. It has:

- `isSet`, and `referenceOrNull`: the key, or null when unset;
- `reference`: the key; reading it while unset throws `IllegalStateException`;
- `resolved` and `resolution`;
- `current`: the reference it holds, as a fixed `ReferenceImmutable`, or null when unset.

A `MutableReference` is a `ReferenceHolder` that can be changed:

- assigning `reference` sets the key, and `resolved` can be assigned;
- `accepts(value)`: whether `value` can be set as the resolved object without throwing (a `ManagedReference` checks
  its expected type; assigning an object of the wrong type to `resolved` throws `IllegalArgumentException`);
- `set(ref, value)`, and `clear()`. `clear()` and `set(null, null)` unset the holder. `set(null, value)`
  with a non-null value throws `IllegalArgumentException`: an unset holder has no resolved object.

`resolveWith(value)`, on a `MutableReference` and on a `ResolvableReference`, resolves to what a resolver found
for the key, without the caller knowing the type argument. It sets an accepted `value` (RESOLVED), marks an
object of the wrong type FAILED without throwing, and for `null` (nothing found) keeps an object resolved earlier,
or else marks FAILED, the same as a store's `resolve`. It returns true only when `value` was accepted and set, so
a resolver can report a target of the wrong type. An unset holder is not changed. A resolver for which "not found"
is final, even when an object was resolved before, calls `resolutionFailed()` instead of passing `null`. Both have
a default implementation, so existing implementations need no change.

`ReferenceExt.mutable` gives a `ReferenceHolder` as a `MutableReference` (it throws `ClassCastException` if it
isn't one), and `mutableOrNull` gives null instead. So a realisation can hold a `ManagedReference`, expose it
as a `ReferenceHolder`, and change it through `holder.mutable`.

A holder can be created unset: `ManagedReference(null, name, expectedType)`, `MutableReferenceDefault()`,
`ReferenceHolderImmutable(null)`.

Model code uses `ManagedReference` for its single-valued reference properties: it checks the type of what is
set or resolved, and reports every change of the key or the resolved object, including those made by resolving
(`resolveWith`, a store's `resolve`, `resolutionFailed()` dropping an object resolved earlier). A change of
`resolution` alone is not reported. A property computed from others is a `ReferenceHolderComputed`, so it has
the same type as a stored one:

```kotlin
val typeHolder: ReferenceHolder<String, Type> = ReferenceHolderComputed { if (isTyped) declaredType.current else null }
```

```kotlin
val owner = ManagedReference<String, Any>("bob", "owner", Person::class) { old, new ->
    println("${old?.reference} -> ${new?.reference}")
}

owner.set("alice", alice)   // prints "bob -> alice"
owner.clear()               // prints "alice -> null"
```

Assigning a different key, `owner.reference = "carol"`, is the same as `owner.set("carol", null)`:
the object resolved for the old key is dropped and `onChanged` is called. Resolve it again to get the
new object. Assigning the same key does nothing.

`onChanged` is given fixed snapshots (`ReferenceImmutable`) of the reference before and after the
change, never the `ManagedReference` itself, so a callback can put them in a collection. `old` is null
when the holder was unset before the change, and `new` is null when it is unset after it.

### Reference keys

The key can be of any type. `ReferenceKey` is the standard one: a possibly-qualified name, stored as its parts.

```kotlin
val key = ReferenceKey(listOf("shapes", "c1"))
val ref = ResolvableReferenceDefault<ReferenceKey, Circle>(key)

key.part             // [shapes, c1]
key.asString("::")   // "shapes::c1"
```

Keys are equal when their parts are equal. A separator is never part of the key, so a part can contain any
character: the key with parts `["a.b"]` is not equal to the one with `["a", "b"]`, although `toString()`, which joins the
parts with `.` for debugging, gives the same text for both. `ReferenceKey` does not parse a qualified name from one
string, because the separator and the quoting rules belong to the language that the names come from.

### Equality

All references are equal when their `reference` keys are equal, whatever their class: a
`ReferenceImmutable("k")` equals a `ResolvableReferenceDefault("k")`. Classes that implement
`Reference` should do the same, using `referenceEquals` and `referenceHashCode`.

Holders are compared by identity. A holder is a property of one owner, not a value: two owners whose
properties hold the same key still have two different properties, and a holder keeps its identity while its key
changes, so it is safe in an identity-based set or map. A holder never equals a `Reference`: compare
`holder.current`, or the resolved objects, instead. Collections of references hold `ResolvableReference`s,
whose key is fixed, never holders.

### Design reasons

The reference types look more complex than one class with a nullable key would be. They were kept, after a
review in December 2026, because the uses below need all of them. Read this section before changing these types.

**Requirements.** A model library built on these types (for example a model with single-valued and many-valued
reference properties, redefined with narrower types in subtypes, resolved by name after loading) needs:

- **R1** A read-only API type for a reference property, with a generic way to get the mutable view.
- **R2** One object per property, for the owner's whole lifetime: callers may keep it, and the owner's API
  returns the same object every time.
- **R3** "Unset" is a state of that object; the property itself is never null.
- **R4** A subtype can redefine a property with a narrower target type (covariance).
- **R5** Anything that is a `Reference` always has a key.
- **R6** A property can be set by key, by key and target, or unset.
- **R7** Late resolution in place, by a resolver that does not know the type argument: an object of the wrong
  type is a resolution failure, not an exception; an unset property is skipped.
- **R8** Type safety at run time: setting an object of the wrong type is caught.
- **R9** Change notification, including changes made by resolving and the loss of an object when re-resolving
  fails; the before and after values are safe to keep.
- **R10** A computed property has the same type as a stored one, and is read-only.
- **R11** The elements of many-valued reference properties have fixed keys and are equal by key; a single-valued
  property's holder is never such an element.

How the design meets them: `ReferenceHolder` (R1, R3, R4); `ReferenceExt.mutable` (R1); one `ManagedReference`
per property (R2, R6, R8, R9); `Reference` and `ResolvableReference` always keyed and equal by key (R5, R11);
`accepts`, `resolveWith` and the stores' `resolve` (R7); `ReferenceHolderComputed` (R10); holders compared by
identity (R2, R11).

**Simpler designs that were rejected.**

- *One mutable `Reference` type with `isSet` (a reference whose key may be null).* It breaks R5: code given any
  `Reference` could no longer trust its key, equality of keyless references is undefined, and every lookup needs
  a "no key" branch. See the next paragraphs.
- *A nullable `Reference<R, T>?` property in the API, with the state kept in a private slot.* It breaks R2 and R3:
  each read gives a new snapshot or null, so there is no object to keep, observe or change, and the generic
  mutable view (R1) and notification of resolution (R9) have nothing to hang on.
- *Holders equal by key.* Two owners' properties with the same key are not the same property (R2), and an
  equality that changes with the key makes a holder unsafe in any hash-based collection.

**A `Reference` always has a key.** The key is what a reference is: "the object identified by K". The resolved
object comes later, from a store, by that key. So:

- a reference without a key points at nothing and can never be resolved; "no reference" is already said by `null`;
- references are compared and hashed by key, in sets, maps and when one is removed by a `ReferenceImmutable`
  with the same key. With null keys, all keyless references would be equal, and a set could hold only one;
- every lookup (stores, resolvers) would need a "no key" branch, which before silently skipped such references;
- "unset" could be written two ways (`null` and a reference with a null key), and code had to handle both.

**A `ReferenceHolder` is not a `Reference`.** A single-valued property can be empty, and an empty holder has no
key, so it can't keep the promise above. If a holder were a `Reference`:

- `reference` would throw on some References, so code given any `Reference` could not trust its key;
- equality would break: an empty holder would have to be equal to nothing, to every other empty holder, or throw,
  and either side of `equals` could disagree;
- its key can change, and a key must not change while a reference is in a hash set or map.

So the "may be empty, may change" part stays in the holder, every `Reference` is safe as a value, and
`holder.current` gives the reference it holds when one is needed. In use, a holder is a nullable `Reference?`
made into an object that can be kept, observed (`ManagedReference.onChanged`) and changed.

**A holder is read-only and covariant; `MutableReference` adds the setters.** A model API can expose a property
read-only, and a subtype can redefine it with a narrower type; the realisation holds a `ManagedReference` and
changes it through `holder.mutable`.

**An object of the wrong type gives FAILED, not an exception, when resolving.** The stores' `resolve` looks up
the declared type, which can be wider than the type a managed reference or holder checks (a `ManagedReference`
of `Circle` seen as a holder of `Shape`). Finding a `Square` then means "not resolved to anything this property
can hold", which is a resolution result, not a programming error, and one bad lookup must not end a whole
resolution pass. `accepts(value)` lets callers that set `resolved` themselves, without knowing the type argument,
check first. Assigning an object of the wrong type directly is still a programming error and throws.

## Reference stores

A `ReferenceStore<R>` keeps objects by type and key, so references can be resolved later.

```kotlin
import net.akehurst.kotlinx.utils.ReferenceStoreExt.resolve

val store = ReferenceStoreByHashMap<String>()
store[Person::class, "alice"] = alice

val ref = MutableReferenceDefault<String, Person>("alice")
store.resolve(ref)   // returns alice, and sets ref.resolved to alice
```

Objects are stored under the exact class given: something stored as `Person::class` is not found
when looked up as `Any::class`.

`store.remove(Person::class, "alice")` removes an entry; setting a `null` value does the same.
Removing doesn't change references that were already resolved: they keep the old object in
`resolved`. So a non-null `resolved` means the object was found once, not that it is still in the store.

For a `ResolvableReference`, the type looked up is the declared type, and a reference that does not accept the
found object (`accepts(value)`, e.g. a `ManagedResolvableReference` of a narrower type) is marked FAILED and `resolve`
returns null; nothing is thrown. Assigning an object of the wrong type to its `resolved` still throws.

When `resolve` finds nothing for a key, it returns `null` and by default leaves `resolved` as it was.
That makes it safe to run again and again, and it never wipes a reference whose object was set by value
and isn't in a store. To make references follow removals, pass `clearIfNotFound = true`:

```kotlin
store.resolve(ref, clearIfNotFound = true)   // not found: ref.resolved becomes null
```

`resolve` takes a `Reference` or a `ReferenceHolder`. For a holder, the type looked up is the holder's declared
type, so a covariant holder needs no cast; a `MutableReference` gets the found object, or is marked FAILED if it
does not accept it (`accepts(value)`, e.g. a `ManagedReference` of a narrower type); any other holder is not changed,
and an unset holder is ignored.
Both stores' `resolve` take `clearIfNotFound`.

`store.values(Person::class)` lists the objects stored under exactly that type, in the order their
keys were first stored (objects stored under other types, even subtypes, are not included).

`HierarchicalReferenceStoreByHashMap(parent, identity)` is a store with a parent, so stores form a
tree. `get` and `set` only use the store itself. To find an object anywhere in the tree, use
`HierarchicalReferenceStoreExt.resolve`, from any store in the tree:

```kotlin
import net.akehurst.kotlinx.utils.HierarchicalReferenceStoreExt.resolve

val model = HierarchicalReferenceStoreByHashMap<String>(null, "model")
val shapes = HierarchicalReferenceStoreByHashMap(model, "shapes")
shapes[Circle::class, "c1"] = c1

model.resolve(MutableReferenceDefault<String, Circle>("c1"))   // c1
model.resolve(MutableReferenceDefault<String, Shape>("c1"))    // c1, a Circle is a Shape
```

- **Each type belongs to one store.** The first store to set an object of a type becomes that type's
  owner. If a different store then sets an object of the same type, it throws `IllegalStateException`.
  A store stays the owner even after all its objects of that type are removed.
- **`resolve` looks in the owner of the reference's type first.** If the object isn't there, it looks
  for an object with the same key, stored under any other type, that is an instance of the
  reference's type. So a reference to `Shape` finds a `Circle`. If more than one object matches, it
  throws `IllegalStateException`. `findInTree(clazz, key)` does the same lookup without a reference.

`findAllInTree(clazz)` lists every object in the whole tree that is an instance of `clazz`, whichever
store it is called on and whatever type it was stored under. Each object is listed once (compared with
`===`), even if it is stored under more than one type or key. The order is by the type it is stored
under (in the order types were first stored in the tree), then by key order.

```kotlin
model.findAllInTree(Shape::class)   // [c1, ...]: every Circle, Square, ... in model and shapes
```

### Types that are not Kotlin classes

Objects whose type is not their Kotlin class, for example instances of types defined at run time that all share one
class, are stored by an `ObjectType`. It has a `name`, and `isInstance(value)`, which tests for the type or a subtype.
Two `ObjectType`s for the same type must be equal.

```kotlin
data class EntityType(val definition: Definition) : ObjectType<Entity> {
    override val name get() = definition.name
    override fun isInstance(value: Any) = value is Entity && value.definition.conformsTo(definition)
}

store.setByType(EntityType(car), "c1", c1)
store.getByType(EntityType(car), "c1")                // c1
model.findInTreeByType(EntityType(vehicle), "c1")     // c1, if car conforms to vehicle
```

Every store function that takes a `KClass` has one that takes an `ObjectType`: `getByType`, `setByType`, `removeByType`
and `valuesByType`, and in a hierarchical store `findInTreeByType`, `findAllInTreeByType`, `getOwnerByType` and
`setOwnerByType`. The `KClass` functions do the same with `ObjectTypeKClass(clazz)`, so one store can hold both kinds.

- `getByType` looks up exactly the type given and does not test the object. If an object is stored under a supertype of
  its own type, look it up by that supertype and test the result with `isInstance`.
- `resolve` takes no `ObjectType`: it looks up the declared Kotlin class. For objects that share a Kotlin class, find the
  object with the functions above and pass it to the reference's `resolveWith`.

`setIfAbsentByType` reports a duplicate, which `set` and `setByType` silently replace. It returns null if it stored the
object. If the type and key are already taken in this store, it changes nothing and returns the object that is there:

```kotlin
val existing = store.setIfAbsentByType(type, key, entity)
if (null != existing && existing !== entity) reportDuplicate(existing, entity)
```

The functions have names of their own, rather than being overloads of the `KClass` ones, because overloads cannot be
exported to JavaScript without annotations.

## Unique identities

`UniqueIdentityGenerator` makes identities of the form `<commonPrefix><prefix>_<number>`, numbered
separately for each prefix and starting at 0. It is safe to use from several threads.

```kotlin
val ids = UniqueIdentityGenerator("doc.")
ids.generate()          // "doc.id_0"
ids.generate()          // "doc.id_1"
ids.generate("node")    // "doc.node_0"
```

`UniqueIdentityGenerator.GLOBAL` is a shared generator with no common prefix.

## Async lazy values

`asyncLazy` is like `lazy`, but the value is computed by a `suspend` function. Get the value by
calling the property, or with `await()`. The first call computes it; calls made at the same time wait
for that result rather than computing it again.

```kotlin
class Repository {
    val index by asyncLazy { buildIndex() }   // buildIndex() is a suspend function

    suspend fun find(name: String) = index()[name]
}
```

If the function throws, nothing is cached, and the next call tries again. `isInitialized()` says
whether the value has been computed. `AsyncLazy(initializer)` can also be used without delegation.

## Serializing `Any` to JSON

`AnySerializer` is a kotlinx-serialization `KSerializer<Any>` for JSON. Register it as the contextual
serializer for `Any`:

```kotlin
val json = Json {
    serializersModule = SerializersModule {
        contextual(Any::class, AnySerializer())
    }
}
```

It writes `null`, `String`, `Boolean`, `Int`, `Long`, `Float`, `Double`, `List`, `Set` and `Map` as
plain JSON. Map keys are written with `toString()`. Any other object is passed to `customSerialize`, which
returns a class name and a `JsonObject`; the class name is written under the key `#class`. When
reading, an object with a `#class` key is passed to `customDeserialize`.

```kotlin
AnySerializer(
    customSerialize = { obj -> when (obj) {
        is Point -> "Point" to buildJsonObject { put("x", obj.x); put("y", obj.y) }
        else -> error("Can't serialize ${obj::class}")
    } },
    customDeserialize = { className, obj -> when (className) {
        "Point" -> Point(obj["x"]!!.jsonPrimitive.int, obj["y"]!!.jsonPrimitive.int)
        else -> error("Unknown class $className")
    } },
)
```

Plain JSON doesn't record which number or collection type a value had, so values don't always come
back with the same type:

| Written | Read back as |
|---|---|
| `Int`, `Long` | `Long` (whole numbers) |
| `Float`, `Double` | `Double` (numbers with a `.` or an exponent, e.g. `1.5`, `1e-7`). On JS a whole `Double` such as `2.0` is written as `2`, so it is read as a `Long` |
| `Set` | `List` |
| `Map` with non-`String` keys | `Map` with `String` keys |

Reading `null` as `Any` throws a `SerializationException`; read it as `Any?` (e.g. with
`AnySerializer().nullable`) to allow `null`. `null` inside a list or map is read as `null`.

## Other helpers

| Declaration | Purpose |
|---|---|
| `PublicValueType` | An interface for value classes, with `value: Any`. Serialisers and other code that walks over objects can read the value of any value class that implements it, without reflection, in the same way on JVM, JS and Wasm. `ReferenceKey` implements it |
| `Any.cast<T>()` | `this as T`, written as a call |
| `Indent(value, increment)` | Indentation for generated text: `indent.inc` is one level deeper, `toString()` gives the spaces |
| `Builder<T>` | An object with `build(): T`. `Builder.buildAction(ctor, init, action)` creates the builder, runs `init` on it, builds, and passes the result to `action` |
| `Identifiable<I>`, `NestedIdentifiable<I>` | Interfaces for objects with an `identity`, and for those nested in a parent with a `qualifiedIdentity` |
| `Factory`, `HierarchicalFactory` | Interfaces for factories with an identity, optionally nested in a parent factory |
| `Resolver`, `HierarchicalResolver` | Interfaces for resolvers with an identity, optionally nested in a parent resolver |

## JS only

These are in the JS source set, and are not available on Wasm.

| Declaration | Purpose |
|---|---|
| `objectJS { ... }` | Creates a plain JS object and fills it in with dynamic code: `objectJS { this.name = "x" }` |
| `objectJSTyped<T> { ... }` | The same, typed as an external interface `T` |
| `obj.setJsAny(key, value)` | Sets a property by name; returns `obj` |
| `obj.getJsAny<V>(key)` | Gets a property by name, typed as `V`. There is no check that the value is a `V` |
| `document.adoptCss(css)` | Adds a style sheet with the given CSS to the document. Throws if the CSS can't be parsed; `@import` rules are ignored |

## API

Package `net.akehurst.kotlinx.utils`, except `toRegexFromGlob`, which is in `net.akehurst.kotlinx.text`.

| File | Declarations |
|---|---|
| `RegexExtension.kt` | `String.toRegexFromGlob` |
| `Value.kt` | `Value`, `MutableValue`, `ValueImmutable`, `MutableValueAbstract`, `MutableValueDefault`, `ManagedValue`, `ValueExt` |
| `Derived.kt` | `Derived`, `MutableDerived`, `DerivedDefault`, `ManagedDerived`, `ManagedMutableDerived`, `DerivedExt` |
| `Reference.kt` | `Reference`, `ResolvableReference`, `ReferenceHolder`, `MutableReference`, `ReferenceImmutable`, `ResolvableReferenceDefault`, `ManagedResolvableReference`, `ReferenceHolderComputed`, `ReferenceHolderImmutable`, `MutableReferenceDefault`, `ManagedReference`, `ReferenceExt` |
| `ReferenceKey.kt` | `ReferenceKey` |
| `ReferenceStore.kt` | `ReferenceStore`, `ReferenceStoreByHashMap`, `HierarchicalReferenceStore`, `HierarchicalReferenceStoreByHashMap`, `ReferenceStoreExt`, `HierarchicalReferenceStoreExt` |
| `UniqueIdentityGenerator.kt` | `UniqueIdentityGenerator` |
| `asynclazy.kt` | `asyncLazy`, `AsyncLazy` |
| `AnySerialiser.kt` | `AnySerializer` |
| `cast.kt`, `Indent.kt`, `Builder.kt`, `PublicValueType.kt` | `cast`, `Indent`, `Builder`, `PublicValueType` |
| `identifiable.kt`, `factory.kt`, `resolver.kt` | `Identifiable`, `NestedIdentifiable`, `Factory`, `HierarchicalFactory`, `Resolver`, `HierarchicalResolver` |
| `utilsJs.kt` (JS) | `objectJS`, `objectJSTyped`, `setJsAny`, `getJsAny`, `adoptCss` |
