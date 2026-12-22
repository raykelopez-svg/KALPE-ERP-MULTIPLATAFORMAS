package com.kalpe.app.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.kalpe.app.data.importer.SpreadsheetParser
import com.kalpe.app.data.market.MarketAvailability
import com.kalpe.app.data.market.MarketConnection
import com.kalpe.app.data.market.MarketConnectionStatus
import com.kalpe.app.data.market.MarketItemType
import com.kalpe.app.data.market.MarketListing
import com.kalpe.app.data.market.MarketListingImportRow
import com.kalpe.app.data.market.MarketLogisticsMode
import com.kalpe.app.data.market.MarketOrder
import com.kalpe.app.data.market.MarketOrderStatus
import com.kalpe.app.data.market.MarketPriceMode
import com.kalpe.app.data.market.MarketQuote
import com.kalpe.app.data.market.MarketQuoteItem
import com.kalpe.app.data.market.MarketRepository
import com.kalpe.app.data.market.MarketRfq
import com.kalpe.app.data.market.MarketRfqItem
import com.kalpe.app.data.market.MarketSearchTokens
import com.kalpe.app.data.market.MarketTierPrice
import com.kalpe.app.data.market.MarketTradeRepository
import com.kalpe.app.data.market.MarketVendor
import com.kalpe.app.data.market.MarketVendorType
import com.kalpe.app.data.model.Company
import com.kalpe.app.data.model.Product
import com.kalpe.app.data.model.PurchaseRequest
import com.kalpe.app.data.model.Supplier
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer
import java.util.Locale

private const val MARKET_VM_TAG = "MarketViewModel"

enum class MarketExplorerSort(val label: String) {
    RELEVANCE("Relevancia"),
    LOWEST_PRICE("Menor Precio"),
    NEAREST_KM("Más Cercano (km)")
}

data class MarketExplorerState(
    val items: List<MarketListing> = emptyList(),
    val vendorsById: Map<String, MarketVendor> = emptyMap(),
    val isLoading: Boolean = false,
    val isLoadingMore: Boolean = false,
    val hasMore: Boolean = false,
    val errorMessage: String? = null,
    val query: String = "",
    val selectedItemType: MarketItemType? = null,
    val selectedCategory: String? = null,
    val onlyFixedPrice: Boolean = false,
    val onlyVerified: Boolean = false,
    val onlyFreeDelivery: Boolean = false,
    val sortMode: MarketExplorerSort = MarketExplorerSort.RELEVANCE,
    val hasLoadedOnce: Boolean = false
)

class MarketViewModel(
    private val appContext: Context,
    private val repository: MarketRepository = MarketRepository(appContext),
    private val tradeRepository: MarketTradeRepository = MarketTradeRepository(appContext)
) : ViewModel() {

    val currentUserId: String
        get() = runCatching { Firebase.auth.currentUser?.uid }.getOrNull().orEmpty()

    private val _myVendors = MutableStateFlow<List<MarketVendor>>(emptyList())
    val myVendors: StateFlow<List<MarketVendor>> = _myVendors.asStateFlow()

    private val _activeVendorId = MutableStateFlow<String?>(null)
    val activeVendorId: StateFlow<String?> = _activeVendorId.asStateFlow()

    private val _myListings = MutableStateFlow<List<MarketListing>>(emptyList())
    val myListings: StateFlow<List<MarketListing>> = _myListings.asStateFlow()

    private val _buyerConnections = MutableStateFlow<List<MarketConnection>>(emptyList())
    val buyerConnections: StateFlow<List<MarketConnection>> = _buyerConnections.asStateFlow()

    private val _vendorConnections = MutableStateFlow<List<MarketConnection>>(emptyList())
    val vendorConnections: StateFlow<List<MarketConnection>> = _vendorConnections.asStateFlow()

    private val _buyerRfqs = MutableStateFlow<List<MarketRfq>>(emptyList())
    val buyerRfqs: StateFlow<List<MarketRfq>> = _buyerRfqs.asStateFlow()

    private val _vendorRfqs = MutableStateFlow<List<MarketRfq>>(emptyList())
    val vendorRfqs: StateFlow<List<MarketRfq>> = _vendorRfqs.asStateFlow()

    private val _observedRfqId = MutableStateFlow<String?>(null)
    val observedRfqId: StateFlow<String?> = _observedRfqId.asStateFlow()

    private val _activeRfqQuotes = MutableStateFlow<List<MarketQuote>>(emptyList())
    val activeRfqQuotes: StateFlow<List<MarketQuote>> = _activeRfqQuotes.asStateFlow()

    private val _buyerOrders = MutableStateFlow<List<MarketOrder>>(emptyList())
    val buyerOrders: StateFlow<List<MarketOrder>> = _buyerOrders.asStateFlow()

    private val _vendorOrders = MutableStateFlow<List<MarketOrder>>(emptyList())
    val vendorOrders: StateFlow<List<MarketOrder>> = _vendorOrders.asStateFlow()

    private val _vendorLatestListingMillis = MutableStateFlow<Map<String, Long>>(emptyMap())
    val vendorLatestListingMillis: StateFlow<Map<String, Long>> = _vendorLatestListingMillis.asStateFlow()

    private val _explorerState = MutableStateFlow(MarketExplorerState())
    val explorerState: StateFlow<MarketExplorerState> = _explorerState.asStateFlow()

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private var myVendorsJob: Job? = null
    private var myListingsJob: Job? = null
    private var buyerConnectionsJob: Job? = null
    private var vendorConnectionsJob: Job? = null
    private var buyerRfqsJob: Job? = null
    private var vendorRfqsJob: Job? = null
    private var activeRfqQuotesJob: Job? = null
    private var buyerOrdersJob: Job? = null
    private var vendorOrdersJob: Job? = null
    private var boundBuyerWorkspaceId: String? = null
    private var boundIsPersonalWorkspace: Boolean = false
    private var lastExplorerSnapshot: DocumentSnapshot? = null

    init {
        startMyVendorObserver()
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun notifyMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun activeVendor(): MarketVendor? {
        val list = _myVendors.value
        val id = _activeVendorId.value
        return list.firstOrNull { it.id == id } ?: list.firstOrNull()
    }

    fun vendorLinkedToWorkspace(workspaceId: String?): MarketVendor? {
        val list = _myVendors.value
        if (list.isEmpty()) return null
        if (!workspaceId.isNullOrBlank()) {
            list.firstOrNull { it.linkedWorkspaceId == workspaceId }?.let { return it }
        }
        return activeVendor()
    }

    fun startMyVendorObserver() {
        val uid = currentUserId
        if (uid.isBlank()) return
        myVendorsJob?.cancel()
        myVendorsJob = viewModelScope.launch {
            repository.observeMyVendorProfiles(uid)
                .catch { e ->
                    Log.w(MARKET_VM_TAG, "observeMyVendorProfiles error: ${e.message}")
                }
                .collect { vendors ->
                    _myVendors.value = vendors
                    val currentId = _activeVendorId.value
                    val resolvedId = if (currentId != null && vendors.any { it.id == currentId }) {
                        currentId
                    } else {
                        vendors.firstOrNull()?.id
                    }
                    if (resolvedId != _activeVendorId.value || (resolvedId != null && myListingsJob == null)) {
                        _activeVendorId.value = resolvedId
                        observeListingsForVendor(resolvedId)
                    }
                    if (resolvedId == null) {
                        myListingsJob?.cancel()
                        myListingsJob = null
                        _myListings.value = emptyList()
                    }
                }
        }
        vendorConnectionsJob?.cancel()
        vendorConnectionsJob = viewModelScope.launch {
            tradeRepository.observeVendorConnections(uid)
                .catch { e -> Log.w(MARKET_VM_TAG, "observeVendorConnections error: ${e.message}") }
                .collect { _vendorConnections.value = it }
        }
        vendorRfqsJob?.cancel()
        vendorRfqsJob = viewModelScope.launch {
            combine(
                tradeRepository.observeVendorInvitedRfqs(uid).catch { emit(emptyList()) },
                tradeRepository.observeOpenMarketRfqs().catch { emit(emptyList()) }
            ) { invited, open ->
                val byId = LinkedHashMap<String, MarketRfq>()
                invited.forEach { byId[it.id] = it }
                open.forEach { if (it.id !in byId) byId[it.id] = it }
                byId.values.sortedByDescending { it.updatedAtMillis }
            }.collect { _vendorRfqs.value = it }
        }
        vendorOrdersJob?.cancel()
        vendorOrdersJob = viewModelScope.launch {
            tradeRepository.observeVendorOrders(uid)
                .catch { e -> Log.w(MARKET_VM_TAG, "observeVendorOrders error: ${e.message}") }
                .collect { _vendorOrders.value = it }
        }
    }

    fun selectActiveVendor(vendorId: String) {
        if (_activeVendorId.value == vendorId) return
        _activeVendorId.value = vendorId
        observeListingsForVendor(vendorId)
    }

    private fun observeListingsForVendor(vendorId: String?) {
        myListingsJob?.cancel()
        if (vendorId.isNullOrBlank()) {
            _myListings.value = emptyList()
            return
        }
        myListingsJob = viewModelScope.launch {
            repository.observeMyListings(vendorId)
                .catch { e ->
                    Log.w(MARKET_VM_TAG, "observeMyListings error: ${e.message}")
                }
                .collect { listings ->
                    _myListings.value = listings
                }
        }
    }

    fun bindBuyerWorkspace(buyerWorkspaceId: String, isPersonalWorkspace: Boolean) {
        if (buyerWorkspaceId.isBlank()) return
        if (boundBuyerWorkspaceId == buyerWorkspaceId && buyerConnectionsJob?.isActive == true) {
            boundIsPersonalWorkspace = isPersonalWorkspace
            return
        }
        boundBuyerWorkspaceId = buyerWorkspaceId
        boundIsPersonalWorkspace = isPersonalWorkspace
        buyerConnectionsJob?.cancel()
        buyerConnectionsJob = viewModelScope.launch {
            repository.observeBuyerConnections(buyerWorkspaceId)
                .catch { e ->
                    Log.w(MARKET_VM_TAG, "observeBuyerConnections error: ${e.message}")
                }
                .collect { conns ->
                    _buyerConnections.value = conns
                    refreshLatestVendorTimestamps(conns.map { it.vendorId })
                }
        }
        buyerRfqsJob?.cancel()
        buyerRfqsJob = viewModelScope.launch {
            tradeRepository.observeBuyerRfqs(buyerWorkspaceId)
                .catch { e -> Log.w(MARKET_VM_TAG, "observeBuyerRfqs error: ${e.message}") }
                .collect { _buyerRfqs.value = it }
        }
        buyerOrdersJob?.cancel()
        buyerOrdersJob = viewModelScope.launch {
            tradeRepository.observeBuyerOrders(buyerWorkspaceId)
                .catch { e -> Log.w(MARKET_VM_TAG, "observeBuyerOrders error: ${e.message}") }
                .collect { _buyerOrders.value = it }
        }
    }

    private fun refreshLatestVendorTimestamps(vendorIds: List<String>) {
        if (vendorIds.isEmpty()) {
            _vendorLatestListingMillis.value = emptyMap()
            return
        }
        viewModelScope.launch {
            repository.fetchLatestListingTimestampsForVendors(vendorIds).onSuccess { map ->
                _vendorLatestListingMillis.value = map
            }
        }
    }

    fun saveVendorProfile(
        existing: MarketVendor?,
        companyName: String,
        rif: String,
        vendorType: MarketVendorType,
        categories: List<String>,
        description: String,
        phone: String,
        emails: List<String>,
        address: String,
        mapsUrl: String,
        latitude: Double,
        longitude: Double,
        coverageZones: List<String>,
        logisticsMode: MarketLogisticsMode,
        minOrderUsd: Double,
        fixedFreightUsd: Double,
        paymentTerms: String,
        linkedWorkspaceId: String,
        active: Boolean,
        termsAccepted: Boolean,
        onSaved: (MarketVendor) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveVendorProfile(
                existing = existing,
                companyName = companyName,
                rif = rif,
                vendorType = vendorType,
                categories = categories,
                description = description,
                phone = phone,
                emails = emails,
                address = address,
                mapsUrl = mapsUrl,
                latitude = latitude,
                longitude = longitude,
                coverageZones = coverageZones,
                logisticsMode = logisticsMode,
                minOrderUsd = minOrderUsd,
                fixedFreightUsd = fixedFreightUsd,
                paymentTerms = paymentTerms,
                linkedWorkspaceId = linkedWorkspaceId,
                active = active,
                termsAccepted = termsAccepted
            )
            _isBusy.value = false
            res.onSuccess { saved ->
                _activeVendorId.value = saved.id
                observeListingsForVendor(saved.id)
                _snackbarMessage.value = if (existing == null) {
                    "Perfil de proveedor '${saved.companyName}' activado en Kálpe Market."
                } else {
                    "Perfil comercial actualizado en Kálpe Market."
                }
                onSaved(saved)
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "No se pudo guardar el perfil de proveedor."
            }
        }
    }

    fun saveListing(
        vendor: MarketVendor,
        existing: MarketListing?,
        itemType: MarketItemType,
        sku: String,
        title: String,
        description: String,
        category: String,
        uom: String,
        priceMode: MarketPriceMode,
        publicPriceUsd: Double,
        includesIva: Boolean,
        minQty: Double,
        availability: MarketAvailability,
        coverageZones: List<String>,
        priceValidUntil: String,
        active: Boolean,
        salesUom: String = existing?.salesUom.orEmpty(),
        tierPricing: List<MarketTierPrice> = existing?.tierPricing.orEmpty(),
        requiresReturnableContainer: Boolean = existing?.requiresReturnableContainer ?: false,
        returnableContainerSku: String = existing?.returnableContainerSku.orEmpty(),
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.saveListing(
                vendor = vendor,
                existing = existing,
                itemType = itemType,
                sku = sku,
                title = title,
                description = description,
                category = category,
                uom = uom,
                priceMode = priceMode,
                publicPriceUsd = publicPriceUsd,
                includesIva = includesIva,
                minQty = minQty,
                availability = availability,
                coverageZones = coverageZones,
                priceValidUntil = priceValidUntil,
                active = active,
                salesUom = salesUom,
                tierPricing = tierPricing,
                requiresReturnableContainer = requiresReturnableContainer,
                returnableContainerSku = returnableContainerSku
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = if (existing == null) {
                    "Publicación '$title' activa en Kálpe Market."
                } else {
                    "Publicación '$title' actualizada."
                }
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "No se pudo guardar la publicación."
            }
        }
    }

    fun deleteListing(listing: MarketListing) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.deleteListing(listing.id)
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Publicación '${listing.title}' eliminada de Kálpe Market."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "No se pudo eliminar la publicación."
            }
        }
    }

    fun publishErpProductToMarket(
        vendor: MarketVendor,
        sourceWorkspaceId: String,
        product: Product,
        publicPriceUsd: Double,
        includesIva: Boolean,
        priceMode: MarketPriceMode,
        availability: MarketAvailability,
        priceValidUntil: String,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.publishErpProductToMarket(
                vendor = vendor,
                sourceWorkspaceId = sourceWorkspaceId,
                product = product,
                publicPriceUsd = publicPriceUsd,
                includesIva = includesIva,
                priceMode = priceMode,
                availability = availability,
                priceValidUntil = priceValidUntil
            )
            _isBusy.value = false
            res.onSuccess {
                val msg = "Producto '${product.description}' publicado en Kálpe Market (sin exponer costos ni stock interno)."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "Error al publicar el producto en Kálpe Market."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun importListingsFromSpreadsheetUri(vendor: MarketVendor, uri: Uri) {
        viewModelScope.launch {
            _isBusy.value = true
            val parseResult = withContext(Dispatchers.IO) {
                runCatching {
                    val sheet = SpreadsheetParser.readFromUri(appContext, uri)
                    val firstSheetRows = sheet.sheets.values.firstOrNull { it.isNotEmpty() }.orEmpty()
                    parseMarketImportRows(firstSheetRows)
                }
            }
            parseResult.onFailure { err ->
                _isBusy.value = false
                _snackbarMessage.value = err.message ?: "No se pudo leer el archivo Excel/CSV."
                return@launch
            }
            val rows = parseResult.getOrDefault(emptyList())
            if (rows.isEmpty()) {
                _isBusy.value = false
                _snackbarMessage.value = "No se detectaron filas válidas (requiere columnas SKU/Código y Título/Descripción)."
                return@launch
            }
            val res = repository.bulkImportListings(vendor, rows)
            _isBusy.value = false
            res.onSuccess { count ->
                _snackbarMessage.value = "Se publicaron/actualizaron $count ítem(s) en tu catálogo de Kálpe Market."
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "Error al importar lista a Kálpe Market."
            }
        }
    }

    fun updateExplorerQuery(query: String) {
        _explorerState.update { it.copy(query = query) }
    }

    fun setExplorerFilters(
        itemType: MarketItemType? = _explorerState.value.selectedItemType,
        category: String? = _explorerState.value.selectedCategory,
        onlyFixedPrice: Boolean = _explorerState.value.onlyFixedPrice,
        onlyVerified: Boolean = _explorerState.value.onlyVerified,
        onlyFreeDelivery: Boolean = _explorerState.value.onlyFreeDelivery,
        sortMode: MarketExplorerSort = _explorerState.value.sortMode,
        triggerReload: Boolean = true
    ) {
        _explorerState.update {
            it.copy(
                selectedItemType = itemType,
                selectedCategory = category,
                onlyFixedPrice = onlyFixedPrice,
                onlyVerified = onlyVerified,
                onlyFreeDelivery = onlyFreeDelivery,
                sortMode = sortMode
            )
        }
        if (triggerReload) {
            searchExplorer(reset = true)
        }
    }

    fun ensureExplorerLoaded() {
        if (!_explorerState.value.hasLoadedOnce && !_explorerState.value.isLoading) {
            searchExplorer(reset = true)
        }
    }

    fun searchExplorer(reset: Boolean = true) {
        viewModelScope.launch {
            val st = _explorerState.value
            if (reset) {
                lastExplorerSnapshot = null
                _explorerState.update { it.copy(isLoading = true, errorMessage = null) }
            } else {
                if (!st.hasMore || st.isLoadingMore) return@launch
                _explorerState.update { it.copy(isLoadingMore = true, errorMessage = null) }
            }

            val token = MarketSearchTokens.firstSearchToken(st.query)
            val pageRes = repository.queryPublicListings(
                searchToken = token,
                itemType = st.selectedItemType,
                category = st.selectedCategory,
                onlyFixedPrice = st.onlyFixedPrice,
                onlyVerified = st.onlyVerified,
                lastDocument = if (reset) null else lastExplorerSnapshot,
                pageSize = 30
            )
            pageRes.onFailure { err ->
                _explorerState.update {
                    it.copy(
                        isLoading = false,
                        isLoadingMore = false,
                        hasLoadedOnce = true,
                        errorMessage = err.message ?: "No se pudo consultar el catálogo público."
                    )
                }
                return@launch
            }

            val page = pageRes.getOrThrow()
            lastExplorerSnapshot = page.lastSnapshot

            val queryWords = MarketSearchTokens.buildTokens(st.query)
            val clientMatched = if (queryWords.size <= 1) {
                page.items
            } else {
                page.items.filter { item ->
                    queryWords.all { w ->
                        item.searchTokens.any { it.contains(w) } ||
                            MarketSearchTokens.normalizeWord(item.title).contains(w) ||
                            MarketSearchTokens.normalizeWord(item.sku).contains(w) ||
                            MarketSearchTokens.normalizeWord(item.vendorName).contains(w)
                    }
                }
            }

            val mergedItems = if (reset) {
                clientMatched
            } else {
                (st.items + clientMatched).distinctBy { it.id }
            }

            val missingVendorIds = mergedItems.map { it.vendorId }.distinct()
                .filter { it.isNotBlank() && it !in _explorerState.value.vendorsById }
            val fetchedVendors = if (missingVendorIds.isNotEmpty()) {
                repository.fetchVendorsByIds(missingVendorIds).getOrDefault(emptyMap())
            } else {
                emptyMap()
            }

            _explorerState.update { current ->
                current.copy(
                    items = mergedItems,
                    vendorsById = current.vendorsById + fetchedVendors,
                    isLoading = false,
                    isLoadingMore = false,
                    hasMore = page.hasMore,
                    hasLoadedOnce = true,
                    errorMessage = null
                )
            }
        }
    }

    fun fetchVendorListingsForImport(
        vendorId: String,
        onResult: (Result<List<MarketListing>>) -> Unit
    ) {
        viewModelScope.launch {
            onResult(repository.fetchListingsForVendor(vendorId))
        }
    }

    fun connectVendorAndImportToErp(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        buyerName: String,
        vendor: MarketVendor,
        selectedListings: List<MarketListing>,
        existingSuppliers: List<Supplier>,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val existingConn = _buyerConnections.value.firstOrNull { it.vendorId == vendor.id }
            val res = repository.connectVendorAndImportToErp(
                buyerWorkspaceId = buyerWorkspaceId,
                isPersonalWorkspace = isPersonalWorkspace,
                buyerName = buyerName,
                vendor = vendor,
                selectedListings = selectedListings,
                existingSuppliers = existingSuppliers,
                existingConnection = existingConn
            )
            _isBusy.value = false
            res.onSuccess { syncRes ->
                val msg = "Proveedor '${vendor.companyName}' vinculado a tu ERP con ${syncRes.importedPricesCount} precio(s) sincronizado(s) [Market Sync]."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo conectar el proveedor en tu ERP."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun syncConnectionPricesToErp(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        connection: MarketConnection,
        localSupplier: Supplier,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.syncConnectionPricesToErp(
                buyerWorkspaceId = buyerWorkspaceId,
                isPersonalWorkspace = isPersonalWorkspace,
                connection = connection,
                localSupplier = localSupplier
            )
            _isBusy.value = false
            res.onSuccess { count ->
                val msg = "Sincronizados $count precio(s) actualizados de '${localSupplier.name}' desde Kálpe Market."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudieron sincronizar los precios desde Kálpe Market."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    // -------------------------------------------------------------------------
    // M2: VIP CONNECTIONS & BLIND COMPETITIVE RFQs
    // -------------------------------------------------------------------------

    fun requestVipForConnection(connectionId: String, onComplete: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.requestVipConnection(connectionId)
            _isBusy.value = false
            res.onSuccess {
                val msg = "Solicitud de tarifa VIP enviada al proveedor."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo solicitar tarifa VIP."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun updateConnectionByVendor(
        connectionId: String,
        vendorName: String,
        status: MarketConnectionStatus,
        vipDiscountPercent: Double,
        customPrices: Map<String, Double>,
        approvedCreditDays: Int,
        onComplete: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.updateConnectionByVendor(
                connectionId = connectionId,
                vendorName = vendorName,
                status = status,
                vipDiscountPercent = vipDiscountPercent,
                customPrices = customPrices,
                approvedCreditDays = approvedCreditDays
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Condiciones comerciales (${status.label}) actualizadas para el cliente."
                onComplete()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "No se pudo actualizar la conexión VIP."
            }
        }
    }

    fun createMarketRfq(
        buyerWorkspaceId: String,
        buyerName: String,
        sourceModule: String,
        linkedSalesOpportunityId: String = "",
        title: String,
        category: String,
        deliveryZone: String,
        requiredDate: String,
        notes: String,
        items: List<MarketRfqItem>,
        invitedConnections: List<MarketConnection>,
        isOpenMarket: Boolean,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.createRfq(
                buyerWorkspaceId = buyerWorkspaceId,
                buyerName = buyerName,
                sourceModule = sourceModule,
                linkedSalesOpportunityId = linkedSalesOpportunityId,
                title = title,
                category = category,
                deliveryZone = deliveryZone,
                requiredDate = requiredDate,
                notes = notes,
                items = items,
                invitedConnections = invitedConnections,
                isOpenMarket = isOpenMarket
            )
            _isBusy.value = false
            res.onSuccess { rfqCode ->
                val msg = "Licitación $rfqCode publicada en Kálpe Market."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo crear la licitación RFQ."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun cancelMarketRfq(rfqId: String, onComplete: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.cancelRfq(rfqId)
            _isBusy.value = false
            res.onSuccess {
                val msg = "Licitación cancelada."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo cancelar la licitación."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun observeQuotesForBuyerRfq(rfqId: String) {
        if (_observedRfqId.value == rfqId && activeRfqQuotesJob?.isActive == true) return
        _observedRfqId.value = rfqId
        activeRfqQuotesJob?.cancel()
        activeRfqQuotesJob = viewModelScope.launch {
            tradeRepository.observeRfqQuotesForBuyer(rfqId)
                .catch { e -> Log.w(MARKET_VM_TAG, "observeRfqQuotesForBuyer error: ${e.message}") }
                .collect { _activeRfqQuotes.value = it }
        }
    }

    fun clearObservedRfqQuotes() {
        activeRfqQuotesJob?.cancel()
        activeRfqQuotesJob = null
        _observedRfqId.value = null
        _activeRfqQuotes.value = emptyList()
    }

    fun fetchMyVendorQuoteForRfq(
        rfqId: String,
        vendorId: String,
        onResult: (Result<MarketQuote?>) -> Unit
    ) {
        viewModelScope.launch {
            onResult(tradeRepository.fetchMyVendorQuoteForRfq(rfqId, vendorId))
        }
    }

    fun submitVendorQuote(
        rfq: MarketRfq,
        vendor: MarketVendor,
        items: List<MarketQuoteItem>,
        freightUsd: Double,
        deliveryDays: Int,
        paymentTerms: String,
        validUntil: String,
        notes: String,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.submitVendorQuote(
                rfq = rfq,
                vendor = vendor,
                items = items,
                freightUsd = freightUsd,
                deliveryDays = deliveryDays,
                paymentTerms = paymentTerms,
                validUntil = validUntil,
                notes = notes
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Cotización a ciegas enviada para ${rfq.rfqCode}."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "No se pudo enviar la cotización."
            }
        }
    }

    fun awardMarketRfq(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        company: Company?,
        requesterName: String,
        rfq: MarketRfq,
        winningQuote: MarketQuote,
        allQuotes: List<MarketQuote>,
        sendDirectMarketOrder: Boolean,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.awardRfqAndCreateOrder(
                buyerWorkspaceId = buyerWorkspaceId,
                isPersonalWorkspace = isPersonalWorkspace,
                company = company,
                requesterName = requesterName,
                rfq = rfq,
                winningQuote = winningQuote,
                allQuotes = allQuotes,
                sendDirectMarketOrder = sendDirectMarketOrder
            )
            _isBusy.value = false
            res.onSuccess { msg ->
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo adjudicar la licitación."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    // -------------------------------------------------------------------------
    // M3: ERP-TO-ERP ORDERS, FULFILLMENT, KARDEX & CxP
    // -------------------------------------------------------------------------

    fun sendPurchaseRequestToMarket(
        buyerWorkspaceId: String,
        company: Company,
        request: PurchaseRequest,
        connection: MarketConnection,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.createMarketOrderFromPurchaseRequest(
                buyerWorkspaceId = buyerWorkspaceId,
                company = company,
                request = request,
                connection = connection
            )
            _isBusy.value = false
            res.onSuccess { orderCode ->
                val msg = "Orden $orderCode enviada al portal de '${connection.vendorName}'."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo enviar la orden a Kálpe Market."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun vendorTransitionOrderStatus(
        orderId: String,
        newStatus: MarketOrderStatus,
        vendorInvoiceNumber: String = "",
        vendorControlNumber: String = "",
        notes: String? = null,
        onSuccess: () -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.vendorTransitionOrderStatus(
                orderId = orderId,
                newStatus = newStatus,
                vendorInvoiceNumber = vendorInvoiceNumber,
                vendorControlNumber = vendorControlNumber,
                notes = notes
            )
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = "Pedido actualizado a '${newStatus.label}'."
                onSuccess()
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "No se pudo actualizar el pedido."
            }
        }
    }

    fun convertOrderToDsd(
        order: MarketOrder,
        workspaceId: String,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val actor = Firebase.auth.currentUser?.displayName?.takeIf { it.isNotBlank() }
                ?: Firebase.auth.currentUser?.email
                ?: "Portal Proveedor"
            val res = repository.convertMarketOrderToDsdSalesOrder(
                order = order,
                workspaceId = workspaceId,
                actorName = actor
            )
            _isBusy.value = false
            res.onSuccess { orderCode ->
                val msg = "Pedido B2B convertido en Preventa DSD $orderCode en tu ERP."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo convertir el pedido a Preventa DSD."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun vendorRateBuyerPayment(orderId: String, paidOnTime: Boolean) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.vendorRateBuyerPayment(orderId, paidOnTime)
            _isBusy.value = false
            res.onSuccess {
                _snackbarMessage.value = if (paidOnTime) {
                    "Calificación registrada: Comprador pagó a tiempo."
                } else {
                    "Calificación registrada: Pago con retraso."
                }
            }.onFailure { err ->
                _snackbarMessage.value = err.message ?: "No se pudo calificar el pago."
            }
        }
    }

    fun buyerCancelOrder(orderId: String, reason: String, onComplete: (String) -> Unit = {}) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.buyerCancelOrder(orderId, reason)
            _isBusy.value = false
            res.onSuccess {
                val msg = "Orden cancelada en Kálpe Market."
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo cancelar la orden."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun buyerConfirmOrderDelivery(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        company: Company?,
        actorName: String,
        actorRoleCode: String,
        order: MarketOrder,
        deliveredOnTime: Boolean,
        existingProducts: List<Product>,
        existingSuppliers: List<Supplier>,
        bcvRate: Double,
        postToInventory: Boolean,
        postToCxP: Boolean,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.buyerConfirmDeliveryAndPostToErp(
                buyerWorkspaceId = buyerWorkspaceId,
                isPersonalWorkspace = isPersonalWorkspace,
                company = company,
                actorName = actorName,
                actorRoleCode = actorRoleCode,
                order = order,
                deliveredOnTime = deliveredOnTime,
                existingProducts = existingProducts,
                existingSuppliers = existingSuppliers,
                bcvRate = bcvRate,
                postToInventory = postToInventory,
                postToCxP = postToCxP
            )
            _isBusy.value = false
            res.onSuccess { msg ->
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo confirmar la recepción."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun buyerCreateCxPInvoiceFromOrder(
        buyerWorkspaceId: String,
        isPersonalWorkspace: Boolean,
        company: Company,
        order: MarketOrder,
        existingSuppliers: List<Supplier>,
        bcvRate: Double,
        onComplete: (String) -> Unit = {}
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = tradeRepository.buyerCreateCxPInvoiceFromOrder(
                buyerWorkspaceId = buyerWorkspaceId,
                isPersonalWorkspace = isPersonalWorkspace,
                company = company,
                order = order,
                existingSuppliers = existingSuppliers,
                bcvRate = bcvRate
            )
            _isBusy.value = false
            res.onSuccess { msg ->
                _snackbarMessage.value = msg
                onComplete(msg)
            }.onFailure { err ->
                val msg = err.message ?: "No se pudo cargar la factura en Cuentas por Pagar."
                _snackbarMessage.value = msg
                onComplete(msg)
            }
        }
    }

    fun prepareForSignOut() {
        myVendorsJob?.cancel()
        myListingsJob?.cancel()
        buyerConnectionsJob?.cancel()
        vendorConnectionsJob?.cancel()
        buyerRfqsJob?.cancel()
        vendorRfqsJob?.cancel()
        activeRfqQuotesJob?.cancel()
        buyerOrdersJob?.cancel()
        vendorOrdersJob?.cancel()
        myVendorsJob = null
        myListingsJob = null
        buyerConnectionsJob = null
        vendorConnectionsJob = null
        buyerRfqsJob = null
        vendorRfqsJob = null
        activeRfqQuotesJob = null
        buyerOrdersJob = null
        vendorOrdersJob = null
        boundBuyerWorkspaceId = null
        lastExplorerSnapshot = null
        _myVendors.value = emptyList()
        _activeVendorId.value = null
        _myListings.value = emptyList()
        _buyerConnections.value = emptyList()
        _vendorConnections.value = emptyList()
        _buyerRfqs.value = emptyList()
        _vendorRfqs.value = emptyList()
        _observedRfqId.value = null
        _activeRfqQuotes.value = emptyList()
        _buyerOrders.value = emptyList()
        _vendorOrders.value = emptyList()
        _vendorLatestListingMillis.value = emptyMap()
        _explorerState.value = MarketExplorerState()
    }

    override fun onCleared() {
        prepareForSignOut()
        super.onCleared()
    }

    private fun parseMarketImportRows(rows: List<List<String>>): List<MarketListingImportRow> {
        if (rows.size < 2) return emptyList()
        val headerIdx = rows.indexOfFirst { r ->
            val joined = r.joinToString(" ") { normalizeHeader(it) }
            joined.contains("sku") || joined.contains("codigo") || joined.contains("titulo") || joined.contains("descripcion") || joined.contains("producto")
        }.takeIf { it >= 0 } ?: 0

        val normHeaders = rows[headerIdx].map { normalizeHeader(it) }
        fun colOf(vararg aliases: String): Int? =
            normHeaders.indexOfFirst { h -> aliases.any { h == it || h.contains(it) } }.takeIf { it >= 0 }

        val idxSku = colOf("codigo_sku", "sku", "codigo", "cod") ?: 0
        val idxTitle = colOf("titulo", "descripcion", "producto", "nombre", "articulo", "servicio") ?: 1
        val idxCat = colOf("categoria", "rubro", "linea", "familia")
        val idxUom = colOf("udm", "unidad", "um", "presentacion")
        val idxPrice = colOf("precio_usd", "precio_publico", "precio", "tarifa", "valor")
        val idxIva = colOf("incluye_iva", "inc_iva", "con_iva", "iva")
        val idxMode = colOf("modo_precio", "tipo_precio", "cotizar")
        val idxType = colOf("tipo_item", "tipo", "modalidad")
        val idxMinQty = colOf("cantidad_min", "min_qty", "minimo")
        val idxAvail = colOf("disponibilidad", "estado", "stock")
        val idxDesc = colOf("detalle", "especificaciones", "observaciones", "notas")
        val idxValid = colOf("vigencia", "valido_hasta", "vence")

        val out = mutableListOf<MarketListingImportRow>()
        for (i in (headerIdx + 1) until rows.size) {
            val r = rows[i]
            if (r.all { it.isBlank() }) continue
            val rawSku = r.getOrNull(idxSku).orEmpty().trim().uppercase(Locale.ROOT)
            val title = r.getOrNull(idxTitle).orEmpty().trim()
            if (rawSku.isBlank() || title.length < 2 || rawSku.startsWith("TOTAL")) continue

            val rawPrice = idxPrice?.let { parseNum(r.getOrNull(it)) } ?: 0.0
            val modeText = idxMode?.let { r.getOrNull(it).orEmpty() }.orEmpty().uppercase(Locale.ROOT)
            val priceMode = when {
                modeText.contains("COTIZ") -> MarketPriceMode.SOLO_COTIZAR
                rawPrice <= 0.0 -> MarketPriceMode.SOLO_COTIZAR
                else -> MarketPriceMode.PRECIO_FIJO
            }
            val ivaText = idxIva?.let { r.getOrNull(it).orEmpty() }.orEmpty().trim().lowercase(Locale.ROOT)
            val includesIva = ivaText in setOf("si", "sí", "yes", "true", "1", "inc", "incluido")
            val typeText = idxType?.let { r.getOrNull(it).orEmpty() }.orEmpty().uppercase(Locale.ROOT)
            val itemType = when {
                typeText.contains("MAQUIN") || typeText.contains("ALQUIL") -> MarketItemType.ALQUILER_MAQUINARIA
                typeText.contains("SERV") -> MarketItemType.SERVICIO
                else -> MarketItemType.PRODUCTO
            }
            val availText = idxAvail?.let { r.getOrNull(it).orEmpty() }.orEmpty().uppercase(Locale.ROOT)
            val availability = when {
                availText.contains("AGOT") -> MarketAvailability.AGOTADO
                availText.contains("PEDID") -> MarketAvailability.BAJO_PEDIDO
                else -> MarketAvailability.EN_STOCK
            }
            out.add(
                MarketListingImportRow(
                    sku = rawSku.take(40),
                    title = title.take(140),
                    category = idxCat?.let { r.getOrNull(it).orEmpty().trim() }.orEmpty().ifBlank { "Materiales e Insumos" }.take(60),
                    uom = idxUom?.let { r.getOrNull(it).orEmpty().trim() }.orEmpty().ifBlank { "UND" }.uppercase(Locale.ROOT).take(20),
                    publicPriceUsd = rawPrice.coerceAtLeast(0.0),
                    includesIva = includesIva,
                    priceMode = priceMode,
                    itemType = itemType,
                    minQty = idxMinQty?.let { parseNum(r.getOrNull(it)) }?.coerceAtLeast(1.0) ?: 1.0,
                    availability = availability,
                    description = idxDesc?.let { r.getOrNull(it).orEmpty().trim() }.orEmpty().take(400),
                    priceValidUntil = idxValid?.let { r.getOrNull(it).orEmpty().trim() }.orEmpty().take(30)
                )
            )
        }
        return out
    }

    private fun normalizeHeader(raw: String): String {
        val decomposed = Normalizer.normalize(raw.trim().lowercase(Locale.ROOT), Normalizer.Form.NFD)
        return decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace(Regex("[^a-z0-9]+"), "_")
            .trim('_')
    }

    private fun parseNum(raw: String?): Double? {
        if (raw.isNullOrBlank()) return null
        val cleaned = raw.trim().replace("$", "").replace("USD", "", ignoreCase = true)
            .replace(" ", "")
            .let { s ->
                if (s.contains(",") && !s.contains(".")) s.replace(",", ".")
                else s.replace(",", "")
            }
        return cleaned.toDoubleOrNull()
    }
}
