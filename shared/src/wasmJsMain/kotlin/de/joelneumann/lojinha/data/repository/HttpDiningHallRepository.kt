package de.joelneumann.lojinha.data.repository

import de.joelneumann.lojinha.domain.model.DiningHallAddFromMasterRequest
import de.joelneumann.lojinha.domain.model.DiningHallCategory
import de.joelneumann.lojinha.domain.model.DiningHallCsvImportRequest
import de.joelneumann.lojinha.domain.model.DiningHallCsvImportResponse
import de.joelneumann.lojinha.domain.model.DiningHallMasterItem
import de.joelneumann.lojinha.domain.model.DiningHallMasterSelection
import de.joelneumann.lojinha.domain.model.DiningHallStateResponse
import de.joelneumann.lojinha.domain.model.ShoppingListItem
import de.joelneumann.lojinha.util.AppLogger
import io.ktor.client.*
import io.ktor.client.call.*
import io.ktor.client.plugins.*
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.serialization.json.Json

class DiningHallNetworkClient(val baseUrl: String = "") {
    private val _onUnauthorized = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val onUnauthorized: SharedFlow<Unit> = _onUnauthorized.asSharedFlow()

    fun notifyUnauthorized() {
        _onUnauthorized.tryEmit(Unit)
    }

    fun resolveUrl(path: String): String {
        val cleanBase = baseUrl.trimEnd('/')
        val cleanPath = if (path.startsWith("/")) path else "/$path"
        return if (cleanBase.isEmpty()) cleanPath else "$cleanBase$cleanPath"
    }

    val httpClient = HttpClient {
        install(HttpTimeout) {
            requestTimeoutMillis = 20_000L
            connectTimeoutMillis = 10_000L
        }
        install(ContentNegotiation) {
            json(Json {
                prettyPrint = true
                isLenient = true
                ignoreUnknownKeys = true
            })
        }
        HttpResponseValidator {
            validateResponse { response ->
                if (response.status == HttpStatusCode.Unauthorized) {
                    notifyUnauthorized()
                }
            }
        }
    }

    private suspend inline fun <T> performCall(crossinline call: suspend () -> T): T {
        return try {
            call()
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            KioskConnectionMonitor.reportNetworkFailure(baseUrl)
            throw e
        }
    }

    suspend fun fetchState(): DiningHallStateResponse {
        val response = performCall { httpClient.get(resolveUrl("/api/dining-hall/state")) }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
        return response.body()
    }

    suspend fun addOrUpdateShoppingItem(item: ShoppingListItem) {
        val response = performCall {
            httpClient.post(resolveUrl("/api/dining-hall/shopping-list/item")) {
                contentType(ContentType.Application.Json)
                setBody(item)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun updateShoppingItem(item: ShoppingListItem) {
        val response = performCall {
            httpClient.put(resolveUrl("/api/dining-hall/shopping-list/item")) {
                contentType(ContentType.Application.Json)
                setBody(item)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun reorderShoppingItems(items: List<ShoppingListItem>) {
        val response = performCall {
            httpClient.put(resolveUrl("/api/dining-hall/shopping-list/reorder")) {
                contentType(ContentType.Application.Json)
                setBody(items)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun deleteShoppingItem(id: String) {
        val response = performCall { httpClient.delete(resolveUrl("/api/dining-hall/shopping-list/item/$id")) }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun clearShoppingList() {
        val response = performCall { httpClient.delete(resolveUrl("/api/dining-hall/shopping-list")) }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun addOrUpdateMasterItem(item: DiningHallMasterItem) {
        val response = performCall {
            httpClient.post(resolveUrl("/api/dining-hall/master-list/item")) {
                contentType(ContentType.Application.Json)
                setBody(item)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun updateMasterItem(item: DiningHallMasterItem) {
        val response = performCall {
            httpClient.put(resolveUrl("/api/dining-hall/master-list/item")) {
                contentType(ContentType.Application.Json)
                setBody(item)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun reorderMasterItems(items: List<DiningHallMasterItem>) {
        val response = performCall {
            httpClient.put(resolveUrl("/api/dining-hall/master-list/reorder")) {
                contentType(ContentType.Application.Json)
                setBody(items)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun deleteMasterItem(id: String) {
        val response = performCall { httpClient.delete(resolveUrl("/api/dining-hall/master-list/item/$id")) }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun addFromMaster(selections: List<DiningHallMasterSelection>) {
        val response = performCall {
            httpClient.post(resolveUrl("/api/dining-hall/master-list/add-to-shopping-list")) {
                contentType(ContentType.Application.Json)
                setBody(DiningHallAddFromMasterRequest(selections = selections))
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun importMasterCsv(csvContent: String): DiningHallCsvImportResponse {
        val response = performCall {
            httpClient.post(resolveUrl("/api/dining-hall/master-list/import-csv")) {
                contentType(ContentType.Application.Json)
                setBody(DiningHallCsvImportRequest(csvContent = csvContent))
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
        return response.body()
    }

    suspend fun addCategory(category: DiningHallCategory) {
        val response = performCall {
            httpClient.post(resolveUrl("/api/dining-hall/categories")) {
                contentType(ContentType.Application.Json)
                setBody(category)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun renameCategory(category: DiningHallCategory) {
        val response = performCall {
            httpClient.put(resolveUrl("/api/dining-hall/categories")) {
                contentType(ContentType.Application.Json)
                setBody(category)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun reorderCategories(categories: List<DiningHallCategory>) {
        val response = performCall {
            httpClient.put(resolveUrl("/api/dining-hall/categories/reorder")) {
                contentType(ContentType.Application.Json)
                setBody(categories)
            }
        }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun deleteCategory(id: String) {
        val response = performCall { httpClient.delete(resolveUrl("/api/dining-hall/categories/$id")) }
        if (!response.status.isSuccess()) {
            throw IllegalStateException("HTTP ${response.status.value}: ${response.bodyAsText()}")
        }
    }

    suspend fun logout() {
        try {
            httpClient.post(resolveUrl("/api/dining-hall/logout"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.warn("DiningHallNetworkClient", "Logout request failed: ${e.message}")
        }
    }
}
