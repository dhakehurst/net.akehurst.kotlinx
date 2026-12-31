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

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class test_ObjectType {

    // objects whose type is a definition made at run time: they all have the same Kotlin class
    private class Definition(val name: String, val superType: Definition? = null) {
        fun conformsTo(other: Definition): Boolean = this === other || true == superType?.conformsTo(other)
    }

    private class Entity(val definition: Definition)

    private data class EntityType(val definition: Definition) : ObjectType<Entity> {
        override val name: String get() = definition.name
        override fun isInstance(value: Any): Boolean = value is Entity && value.definition.conformsTo(definition)
    }

    // a store as generated code can have it: an interface of its own, realised by delegation
    private interface Factory : HierarchicalReferenceStore<String>

    private class FactoryDefault(parent: HierarchicalReferenceStore<String>?, identity: String) :
        Factory,
        HierarchicalReferenceStore<String> by HierarchicalReferenceStoreByHashMap(parent, identity)

    private interface Shape
    private class Circle : Shape

    private val vehicle = Definition("Vehicle")
    private val car = Definition("Car", vehicle)
    private val bike = Definition("Bike", vehicle)

    private val root = HierarchicalReferenceStoreByHashMap<String>(null, "root")
    private val child = HierarchicalReferenceStoreByHashMap(root, "child")

    private fun stores() = listOf(ReferenceStoreByHashMap<String>(), HierarchicalReferenceStoreByHashMap<String>(null, "r"), FactoryDefault(null, "f"))

    // --- ObjectTypeKClass ---

    @Test
    fun kclass_type_equality_name_and_instances() {
        assertEquals(ObjectTypeKClass(String::class), ObjectTypeKClass(String::class))
        assertEquals(ObjectTypeKClass(String::class).hashCode(), ObjectTypeKClass(String::class).hashCode())
        assertNotEquals<ObjectType<*>>(ObjectTypeKClass(String::class), ObjectTypeKClass(Int::class))
        assertEquals("String", ObjectTypeKClass(String::class).name)
        assertTrue(ObjectTypeKClass(Shape::class).isInstance(Circle()))
        assertFalse(ObjectTypeKClass(Shape::class).isInstance("a"))
    }

    @Test
    fun kclass_functions_and_byType_functions_use_the_same_entries() {
        for (store in stores()) {
            store[String::class, "k"] = "a"
            assertEquals("a", store.getByType(ObjectTypeKClass(String::class), "k"))
            store.setByType(ObjectTypeKClass(String::class), "k", "b")
            assertEquals("b", store[String::class, "k"])
            assertEquals(listOf("b"), store.valuesByType(ObjectTypeKClass(String::class)))
            store.removeByType(ObjectTypeKClass(String::class), "k")
            assertNull(store[String::class, "k"])
        }
    }

    // --- one store ---

    @Test
    fun objects_of_one_class_are_kept_apart_by_type() {
        for (store in stores()) {
            val c = Entity(car)
            val b = Entity(bike)
            store.setByType(EntityType(car), "x", c)
            store.setByType(EntityType(bike), "x", b)

            assertSame(c, store.getByType(EntityType(car), "x"))
            assertSame(b, store.getByType(EntityType(bike), "x"))
            assertNull(store.getByType(EntityType(vehicle), "x")) // exactly the type given
            assertNull(store[Entity::class, "x"])
            assertEquals(listOf(c), store.valuesByType(EntityType(car)))
            assertEquals(emptyList(), store.valuesByType(EntityType(vehicle)))
        }
    }

    @Test
    fun set_replaces_and_null_or_remove_removes() {
        for (store in stores()) {
            val c1 = Entity(car)
            val c2 = Entity(car)
            store.setByType(EntityType(car), "x", c1)
            store.setByType(EntityType(car), "x", c2)
            assertSame(c2, store.getByType(EntityType(car), "x"))
            store.setByType(EntityType(car), "x", null)
            assertNull(store.getByType(EntityType(car), "x"))
            store.setByType(EntityType(car), "x", c1)
            store.removeByType(EntityType(car), "x")
            assertNull(store.getByType(EntityType(car), "x"))
        }
    }

    @Test
    fun setIfAbsent_stores_or_returns_the_object_there() {
        for (store in stores()) {
            val c1 = Entity(car)
            val c2 = Entity(car)

            assertNull(store.setIfAbsentByType(EntityType(car), "x", c1))
            assertSame(c1, store.setIfAbsentByType(EntityType(car), "x", c2))
            assertSame(c1, store.getByType(EntityType(car), "x")) // not replaced
            assertSame(c1, store.setIfAbsentByType(EntityType(car), "x", c1))
            assertNull(store.setIfAbsentByType(EntityType(car), "y", c2))

            store.removeByType(EntityType(car), "x")
            assertNull(store.setIfAbsentByType(EntityType(car), "x", c2))
            assertSame(c2, store.getByType(EntityType(car), "x"))
        }
    }

    // --- a tree of stores ---

    @Test
    fun findInTree_finds_objects_of_subtypes_only() {
        val c = Entity(car)
        child.setByType(EntityType(car), "x", c)

        assertSame(c, root.findInTreeByType(EntityType(car), "x"))
        assertSame(c, child.findInTreeByType(EntityType(vehicle), "x"))
        assertNull(root.findInTreeByType(EntityType(bike), "x"))
        assertNull(root.findInTreeByType(EntityType(vehicle), "other"))
    }

    @Test
    fun findInTree_tests_the_object_not_the_type_it_is_stored_under() {
        val c = Entity(car)
        child.setByType(EntityType(vehicle), "x", c)

        assertSame(c, root.findInTreeByType(EntityType(car), "x"))
        assertNull(root.findInTreeByType(EntityType(bike), "x"))
    }

    @Test
    fun findInTree_matching_several_objects_throws_naming_the_type() {
        child.setByType(EntityType(car), "x", Entity(car))
        child.setByType(EntityType(bike), "x", Entity(bike))

        val e = assertFailsWith<IllegalStateException> { root.findInTreeByType(EntityType(vehicle), "x") }
        assertTrue(true == e.message?.contains("'Vehicle'"), e.message)
    }

    @Test
    fun findAllInTree_gives_each_object_of_the_type_once_in_order() {
        val other = HierarchicalReferenceStoreByHashMap(root, "other")
        val c1 = Entity(car)
        val c2 = Entity(car)
        val b = Entity(bike)
        child.setByType(EntityType(car), "c2", c2)
        other.setByType(EntityType(bike), "b", b)
        child.setByType(EntityType(car), "c1", c1)
        other.setByType(EntityType(vehicle), "again", c1)
        other[String::class, "s"] = "not an entity"

        assertEquals(listOf(c2, c1, b), child.findAllInTreeByType(EntityType(vehicle)))
        assertEquals(listOf(b), root.findAllInTreeByType(EntityType(bike)))
        assertEquals(listOf(c2, c1, b), root.findAllInTree(Entity::class))
    }

    @Test
    fun each_type_belongs_to_one_store() {
        val other = HierarchicalReferenceStoreByHashMap(root, "other")
        child.setByType(EntityType(car), "x", Entity(car))

        assertSame<Any?>(child, root.getOwnerByType(EntityType(car)))
        assertNull(root.getOwnerByType(EntityType(bike)))
        val e = assertFailsWith<IllegalStateException> { other.setIfAbsentByType(EntityType(car), "y", Entity(car)) }
        assertTrue(true == e.message?.contains("'Car'"), e.message)
        assertNull(other.getByType(EntityType(car), "y")) // nothing stored when it fails
        other.setByType(EntityType(bike), "y", Entity(bike)) // another type of the same class
    }

    @Test
    fun delegating_stores_form_a_tree() {
        val f: Factory = FactoryDefault(null, "f")
        val g: Factory = FactoryDefault(f, "g")
        val c = Entity(car)
        g.setByType(EntityType(car), "x", c)
        val circle = Circle()
        g[Circle::class, "s"] = circle

        assertSame(c, f.findInTreeByType(EntityType(vehicle), "x"))
        assertSame<Shape?>(circle, f.findInTree(Shape::class, "s"))
        assertSame<Any?>(f, g.parentReferenceStore)
        assertEquals("g", g.identity)
    }
}
