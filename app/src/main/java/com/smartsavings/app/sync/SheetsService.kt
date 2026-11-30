package com.smartsavings.app.sync

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class SheetsException(message: String) : Exception(message)

/** Minimal REST client for the Google Sheets v4 API. */
class SheetsService(private val apiKey: String? = null) {

    suspend fun sheetTitles(token: String, spreadsheetId: String): List<String> = withContext(Dispatchers.IO) {
        val json = JSONObject(request("GET", url("$SHEETS_BASE/$spreadsheetId"), token))
        val sheets = json.optJSONArray("sheets") ?: JSONArray()
        (0 until sheets.length()).mapNotNull { i ->
            sheets.getJSONObject(i).optJSONObject("properties")?.optString("title")?.takeIf { it.isNotBlank() }
        }
    }

    suspend fun readValues(token: String, spreadsheetId: String, range: String): List<List<String>> = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(range, "UTF-8")
        val json = JSONObject(request("GET", url("$SHEETS_BASE/$spreadsheetId/values/$encoded"), token))
        val values = json.optJSONArray("values") ?: JSONArray()
        (0 until values.length()).map { i ->
            val row = values.getJSONArray(i)
            (0 until row.length()).map { j -> row.optString(j) }
        }
    }

    suspend fun appendRows(token: String, spreadsheetId: String, range: String, rows: List<List<String>>): Boolean = withContext(Dispatchers.IO) {
        if (rows.isEmpty()) return@withContext true
        val encoded = URLEncoder.encode(range, "UTF-8")
        val body = JSONObject().apply {
            put("majorDimension", "ROWS")
            put("values", JSONArray().apply { rows.forEach { r -> put(JSONArray(r)) } })
        }.toString()
        request(
            "POST",
            url("$SHEETS_BASE/$spreadsheetId/values/$encoded:append", "valueInputOption=USER_ENTERED&insertDataOption=INSERT_ROWS"),
            token,
            body.toByteArray(Charsets.UTF_8)
        )
        true
    }

    suspend fun updateRows(token: String, spreadsheetId: String, range: String, rows: List<List<String>>): Boolean = withContext(Dispatchers.IO) {
        if (rows.isEmpty()) return@withContext true
        val encoded = URLEncoder.encode(range, "UTF-8")
        val body = JSONObject().apply {
            put("majorDimension", "ROWS")
            put("values", JSONArray().apply { rows.forEach { r -> put(JSONArray(r)) } })
        }.toString()
        request("PUT", url("$SHEETS_BASE/$spreadsheetId/values/$encoded", "valueInputOption=USER_ENTERED"), token, body.toByteArray(Charsets.UTF_8))
        true
    }

    suspend fun clearRange(token: String, spreadsheetId: String, range: String): Boolean = withContext(Dispatchers.IO) {
        val encoded = URLEncoder.encode(range, "UTF-8")
        request("POST", url("$SHEETS_BASE/$spreadsheetId/values/$encoded:clear"), token, "{}".toByteArray(Charsets.UTF_8))
        true
    }

    private fun url(base: String, query: String? = null): String {
        val hasQuery = !query.isNullOrBlank()
        val sb = StringBuilder(base)
        if (hasQuery) sb.append('?').append(query)
        val key = apiKey?.takeIf { it.isNotBlank() }
        if (key != null) {
            sb.append(if (hasQuery) '&' else '?')
            sb.append("key=").append(URLEncoder.encode(key, "UTF-8"))
        }
        return sb.toString()
    }

    private fun request(method: String, url: String, token: String, body: ByteArray? = null): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = method
        connection.connectTimeout = 20_000
        connection.readTimeout = 30_000
        connection.setRequestProperty("Authorization", "Bearer $token")
        connection.setRequestProperty("Accept", "application/json")
        if (body != null) {
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            connection.outputStream.use { it.write(body) }
        }
        val code = connection.responseCode
        val stream = if (code in 200..299) connection.inputStream else connection.errorStream
        val text = stream?.bufferedReader()?.use(BufferedReader::readText).orEmpty()
        connection.disconnect()
        if (code !in 200..299) throw SheetsException(friendlyError(code, text))
        return text
    }

    private fun friendlyError(code: Int, body: String): String {
        val message = runCatching { JSONObject(body).getJSONObject("error").optString("message") }.getOrNull()
        return when {
            code == 401 -> "Session Google expirée. Reconnectez-vous."
            code == 403 -> "Accès Sheets refusé ou quota dépassé. ${message.orEmpty()}"
            !message.isNullOrBlank() -> "Sheets (HTTP $code) : $message"
            else -> "Sheets (HTTP $code)"
        }
    }

    private companion object {
        const val SHEETS_BASE = "https://sheets.googleapis.com/v4/spreadsheets"
    }
}
