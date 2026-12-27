package com.littleredbigstudio.data

import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType {
    CREATE,
    UPDATE,
    DELETE,
    LIST,
    GET,
    WRITE,
}

/**
 * Structured Firestore error reporter logging operation, path, and safe auth metadata
 * (never logs tokens, credentials, or secrets).
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?,
): String {
    val user = runCatching { FirebaseAuth.getInstance().currentUser }.getOrNull()
    val payload = JSONObject().apply {
        put("error", exception.message ?: exception.javaClass.simpleName)
        put("operationType", operationType.name)
        put("path", path ?: JSONObject.NULL)
        put(
            "authInfo",
            JSONObject().apply {
                put("userId", user?.uid ?: JSONObject.NULL)
                put("emailVerified", user?.isEmailVerified ?: false)
                put(
                    "providerIds",
                    JSONArray(user?.providerData?.map { it.providerId }.orEmpty()),
                )
            },
        )
    }
    val json = payload.toString()
    Log.e("FirestoreError", json, exception)
    return exception.localizedMessage?.takeIf { it.isNotBlank() }
        ?: "Cloud sync operation failed (${operationType.name})."
}
