package com.example.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BcvRateQuote(
    val rate: Double,
    val syncDateIso: String,
    val sourceLabel: String,
    val updatedAtRaw: String
)

object BcvRateService {

    private val endpoints = listOf(
        "https://ve.dolarapi.com/v1/dolares/oficial",
        "https://ve.dolarapi.com/v1/dolares/oficial/ultimo"
    )

    fun todayIso(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    suspend fun fetchOfficialRate(): Result<BcvRateQuote> = withContext(Dispatchers.IO) {
        var lastError: Throwable? = null
        for (endpoint in endpoints) {
            try {
                val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = 6000
                    readTimeout = 6000
                    setRequestProperty("Accept", "application/json")
                    setRequestProperty("User-Agent", "NexusERP-Android/2.0")
                }
                val code = conn.responseCode
                if (code in 200..299) {
                    val body = conn.inputStream.bufferedReader().use { it.readText() }
                    conn.disconnect()
                    val json = JSONObject(body)
                    val promedio = json.optDouble("promedio", 0.0)
                    val venta = json.optDouble("venta", 0.0)
                    val compra = json.optDouble("compra", 0.0)
                    val chosen = when {
                        promedio > 0.0 -> promedio
                        venta > 0.0 -> venta
                        compra > 0.0 -> compra
                        else -> 0.0
                    }
                    if (chosen > 0.0 && chosen < 1_000_000.0) {
                        val updatedRaw = json.optString("fechaActualizacion", "")
                        return@withContext Result.success(
                            BcvRateQuote(
                                rate = chosen,
                                syncDateIso = todayIso(),
                                sourceLabel = "BCV Oficial (Auto)",
                                updatedAtRaw = updatedRaw
                            )
                        )
                    }
                } else {
                    conn.disconnect()
                }
            } catch (e: Throwable) {
                lastError = e
            }
        }
        Result.failure(lastError ?: IllegalStateException("No se pudo consultar la tasa oficial del BCV."))
    }
}
