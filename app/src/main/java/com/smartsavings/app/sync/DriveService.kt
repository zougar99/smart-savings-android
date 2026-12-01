package com.smartsavings.app.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.UUID

class DriveException(message: String) : Exception(message)

data class DriveFile(
    val id: String,
    val name: String,
    val modifiedTime: String? = null,
    val size: Long? = null
)

/** Thin REST client for the Drive v3 API. Uses only the platform HTTP stack. */
class DriveService {

    suspend fun findFile(token: String, name: String): DriveFile? = withContext(Dispatchers.IO) {
        val query = "name = '${name.replace("'", "\\'")}' and trashed = false"
        listFiles(token, query, pageSize = 10).firstOrNull()
    }

    suspend fun listFiles(token: String, query: String, pageSize: Int = 100): List<DriveFile> =
        withContext(Dispatchers.IO) {
            val encoded = URLEncoder.encode(query, "UTF-8")
            val url = "$FILES_ENDPOINT?q=$encoded&spaces=appDataFolder&orderBy=modifiedTime%20desc" +
                "&pageSize=$pageSize&fields=files(id,name,modifiedTime,size)"
            val json = JSONObject(request("GET", url, token))
            val array = json.optJSONArray("files") ?: JSONArray()
            (0 until array.length()).map { i ->
                val o = array.getJSONObject(i)
                DriveFile(
                    id = o.getString("id"),
                    name = o.getString("name"),
                    modifiedTime = o.optString("modifiedTime").takeIf { it.isNotBlank() },
                    size = o.optLong("size", -1L).takeIf { it >= 0 }
                )
            }
        }

    suspend fun download(token: String, fileId: String): String = withContext(Dispatchers.IO) {
        request("GET", "$FILES_ENDPOINT/$fileId?alt=media", token)
    }

    suspend fun createJsonFile(token: String, name: String, content: String): DriveFile =
        withContext(Dispatchers.IO) {
            val boundary = "----SmartSavingsBoundary${UUID.randomUUID()}"
            val metadata = JSONObject().apply {
                put("name", name)
                put("parents", JSONArray().put("appDataFolder"))
            }
            val body = buildMultipart(boundary, metadata.toString(), content)
            try {
                val json = JSONObject(
                    request(
                        "POST",
                        "$UPLOAD_ENDPOINT?uploadType=multipart&fields=id,name,modifiedTime,size",
                        token,
                        body.toByteArray(Charsets.UTF_8),
                        "multipart/related; boundary=$boundary"
                    )
                )
                json.toDriveFile()
            } catch (e: DriveException) {
                if (!isNotFound(e)) throw e
                // Some accounts/devices return 404 from the upload endpoint. Drive also
                // accepts a metadata-only create on the regular endpoint, so retry there
                // and then write the content with a PATCH.
                val created = JSONObject(
                    request(
                        "POST",
                        "$FILES_ENDPOINT?fields=id,name,modifiedTime,size",
                        token,
                        metadata.toString().toByteArray(Charsets.UTF_8),
                        "application/json; charset=UTF-8"
                    )
                ).toDriveFile()
                try {
                    updateJsonFile(token, created.id, content)
                } catch (mediaError: DriveException) {
                    runCatching { deleteFile(token, created.id) }
                    throw mediaError
                }
            }
        }

    suspend fun updateJsonFile(token: String, fileId: String, content: String): DriveFile =
        withContext(Dispatchers.IO) {
            val json = JSONObject(
                request(
                    "PATCH",
                    "$UPLOAD_ENDPOINT/$fileId?uploadType=media&fields=id,name,modifiedTime,size",
                    token,
                    content.toByteArray(Charsets.UTF_8),
                    "application/json; charset=UTF-8"
                )
            )
            json.toDriveFile()
        }

    suspend fun deleteFile(token: String, fileId: String) = withContext(Dispatchers.IO) {
        request("DELETE", "$FILES_ENDPOINT/$fileId", token)
    }

    private fun JSONObject.toDriveFile() = DriveFile(
        id = getString("id"),
        name = optString("name", ""),
        modifiedTime = optString("modifiedTime").takeIf { it.isNotBlank() },
        size = optLong("size", -1L).takeIf { it >= 0 }
    )

    private fun buildMultipart(boundary: String, metadata: String, content: String): String =
        "--$boundary\r\n" +
            "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
            "$metadata\r\n" +
            "--$boundary\r\n" +
            "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
            "$content\r\n" +
            "--$boundary--\r\n"

    private fun request(
        method: String,
        url: String,
        token: String,
        body: ByteArray? = null,
        contentType: String = "application/json; charset=UTF-8"
    ): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("Accept", "application/json")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", contentType)
            connection.outputStream.use { it.write(body) }
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
        connection.disconnect()
        if (code !in 200..299) {
            val endpoint = url.substringBefore("?")
            throw DriveException("${friendlyError(code, text)} [$method $endpoint] (code=$code)")
        }
        return text
    }

    private fun friendlyError(code: Int, body: String): String {
        val parsed = runCatching { JSONObject(body).getJSONObject("error").optString("message") }.getOrNull()
        val detail = parsed?.takeIf { it.isNotBlank() }
            ?: body.trim().take(300).replace(Regex("\\s+"), " ").takeIf { it.isNotBlank() }
        return when {
            code == 401 -> "Session Google expirée. Reconnectez-vous depuis Réglages."
            code == 403 -> "Accès Drive refusé ou quota dépassé. ${detail.orEmpty()}".trim()
            code == 404 -> "Fichier Drive introuvable (404). ${detail.orEmpty()}".trim()
            !detail.isNullOrBlank() -> "Drive (HTTP $code) : $detail"
            else -> "Drive (HTTP $code)"
        }
    }

    private fun isNotFound(e: DriveException): Boolean {
        val msg = e.message.orEmpty()
        return msg.contains("404") ||
            msg.contains("notFound", ignoreCase = true) ||
            msg.contains("introuvable", ignoreCase = true)
    }

    private companion object {
        const val FILES_ENDPOINT = "https://www.googleapis.com/drive/v3/files"
        const val UPLOAD_ENDPOINT = "https://www.googleapis.com/upload/drive/v3/files"
    }
}
