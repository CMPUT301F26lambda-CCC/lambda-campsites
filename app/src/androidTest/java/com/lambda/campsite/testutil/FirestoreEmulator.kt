/*
 * Purpose: writes test data straight into the Firestore emulator, skipping the
 * security rules.
 *
 * Outstanding issues: None known.
 *
 * AI use: Claude Opus 5.5 (Anthropic), used through Claude Code, helped write
 * this file in October 2026. It helped with the Kotlin code, the emulator's
 * REST calls, syntax and KDoc. It also helped add decimal numbers for the
 * campsite tests. Sashreek Addanki reviewed it and committed it.
 *
 * The timestampValue encoding was added by Aarush Bhat with the assistance
 * of Claude Sonnet 5 (Anthropic), through Claude Code, in November 2026, for
 * the notification tests. Aarush Bhat reviewed and committed it.
 *
 * GPT-6 (OpenAI), through Codex, assisted Sreeman Reddy with the document
 * deletion helper for the Flow 17 review rule regression test in November 2026.
 */
package com.lambda.campsite.testutil

import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.app
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

/**
 * Talks to the Firestore emulator directly, for setting up tests.
 *
 * These calls skip the security rules, the way an admin's or a Cloud
 * Function's writes do. Use them to set up data a user isn't allowed to write
 * themselves, then test what the user can do with it.
 */
object FirestoreEmulator {

    private val projectId: String
        get() = requireNotNull(Firebase.app.options.projectId)

    private val baseUrl = "http://${LambdaTestRunner.HOST}:${LambdaTestRunner.FIRESTORE_PORT}"

    /** Deletes every document, so each test starts with an empty database. */
    fun clear() {
        send("DELETE", "$baseUrl/emulator/v1/projects/$projectId/databases/(default)/documents")
    }

    /**
     * Replaces the document at [path], like `profiles/abc`, with [fields],
     * skipping the security rules. Values can be strings, booleans, numbers,
     * timestamps, lists or maps of those, or `null`.
     */
    fun setIgnoringRules(path: String, fields: Map<String, Any?>) {
        val name = "projects/$projectId/databases/(default)/documents/$path"
        val write = JSONObject().put("update", JSONObject().put("name", name).put("fields", encodeFields(fields)))
        val body = JSONObject().put("writes", JSONArray().put(write))
        send("POST", "$baseUrl/v1/projects/$projectId/databases/(default)/documents:commit", body.toString())
    }

    /** Deletes one document at [path] without applying its security rules. */
    fun deleteIgnoringRules(path: String) {
        send("DELETE", "$baseUrl/v1/projects/$projectId/databases/(default)/documents/$path")
    }

    /** Returns whether a document exists, bypassing rules for test assertions. */
    fun existsIgnoringRules(path: String): Boolean {
        val url = "$baseUrl/v1/projects/$projectId/databases/(default)/documents/$path"
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.setRequestProperty("Authorization", "Bearer owner")
            return when (connection.responseCode) {
                200 -> true
                404 -> false
                else -> error("The Firestore emulator refused GET $url: ${connection.responseCode}")
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun encodeFields(fields: Map<String, Any?>): JSONObject =
        JSONObject().apply { fields.forEach { (key, value) -> put(key, encode(value)) } }

    // Firestore's REST API wraps every value in an object that names its type.
    private fun encode(value: Any?): JSONObject = when (value) {
        null -> JSONObject().put("nullValue", JSONObject.NULL)
        is String -> JSONObject().put("stringValue", value)
        is Boolean -> JSONObject().put("booleanValue", value)
        is Int, is Long -> JSONObject().put("integerValue", value.toString())
        is Double -> JSONObject().put("doubleValue", value)
        is Timestamp -> JSONObject().put(
            "timestampValue",
            Instant.ofEpochSecond(value.seconds, value.nanoseconds.toLong()).toString(),
        )
        is List<*> -> JSONObject().put(
            "arrayValue",
            JSONObject().put("values", JSONArray().apply { value.forEach { put(encode(it)) } }),
        )
        is Map<*, *> -> JSONObject().put(
            "mapValue",
            JSONObject().put("fields", JSONObject().apply {
                value.forEach { (key, item) ->
                    require(key is String) { "Firestore field names must be strings." }
                    put(key, encode(item))
                }
            }),
        )
        else -> throw IllegalArgumentException("Can't send a ${value::class.simpleName} to the emulator.")
    }

    private fun send(method: String, url: String, body: String? = null) {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = method
            // "owner" is the emulator's admin token. It skips the security rules.
            connection.setRequestProperty("Authorization", "Bearer owner")
            if (body != null) {
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = connection.responseCode
            check(code in 200..299) { "The Firestore emulator answered $code to $method $url." }
        } finally {
            connection.disconnect()
        }
    }
}
