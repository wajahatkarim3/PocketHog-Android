package com.wajahatkarim.pockethog.net

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.doubleOrNull

// PostHog results change shape with the query kind, so the app reads them as JSON and skips what it does not know.

fun JsonElement?.obj(): JsonObject? = this as? JsonObject
fun JsonElement?.arr(): JsonArray = this as? JsonArray ?: JsonArray(emptyList())
fun JsonElement?.text(): String? = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content
fun JsonElement?.number(): Double? = (this as? JsonPrimitive)?.takeUnless { it is JsonNull }?.doubleOrNull

operator fun JsonElement?.get(key: String): JsonElement? = (this as? JsonObject)?.get(key)?.takeUnless { it is JsonNull }

fun JsonElement?.str(key: String): String? = this[key].text()
fun JsonElement?.num(key: String): Double? = this[key].number()
fun JsonElement?.long(key: String): Long = this[key].number()?.toLong() ?: 0L
fun JsonElement?.bool(key: String): Boolean = (this[key] as? JsonPrimitive)?.booleanOrNull ?: false
fun JsonElement?.list(key: String): JsonArray = this[key].arr()
