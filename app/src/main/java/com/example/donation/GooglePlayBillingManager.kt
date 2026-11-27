package com.example.donation

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.ConsumeParams
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.acknowledgePurchase
import com.android.billingclient.api.consumePurchase
import com.android.billingclient.api.queryProductDetails
import com.android.billingclient.api.queryPurchasesAsync
import com.example.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

sealed class BillingUiStatus {
    data object Idle : BillingUiStatus()
    data class Processing(val message: String) : BillingUiStatus()
    data class Success(val message: String) : BillingUiStatus()
    data class Info(val message: String) : BillingUiStatus()
    data class Error(val message: String) : BillingUiStatus()
}

class GooglePlayBillingManager(
    context: Context,
    private val onVerifiedSupporterPurchase: () -> Unit,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
) : PurchasesUpdatedListener {

    private val appContext = context.applicationContext
    private val connectMutex = Mutex()

    private val billingClient: BillingClient = BillingClient.newBuilder(appContext)
        .setListener(this)
        .enableAutoServiceReconnection()
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder()
                .enableOneTimeProducts()
                .build()
        )
        .build()

    private val _productDetailsMap = MutableStateFlow<Map<String, ProductDetails>>(emptyMap())
    val productDetailsMap: StateFlow<Map<String, ProductDetails>> = _productDetailsMap.asStateFlow()

    private val _billingStatus = MutableStateFlow<BillingUiStatus>(BillingUiStatus.Idle)
    val billingStatus: StateFlow<BillingUiStatus> = _billingStatus.asStateFlow()

    private val _isStoreConnected = MutableStateFlow(false)
    val isStoreConnected: StateFlow<Boolean> = _isStoreConnected.asStateFlow()

    init {
        refreshStore()
    }

    fun resetStatus() {
        _billingStatus.value = BillingUiStatus.Idle
    }

    fun refreshStore() {
        scope.launch {
            if (ensureConnected()) {
                queryDonationProducts()
                restoreExistingPurchases()
            }
        }
    }

    private suspend fun ensureConnected(): Boolean = connectMutex.withLock {
        if (billingClient.isReady) {
            _isStoreConnected.value = true
            return@withLock true
        }
        val connected = withTimeoutOrNull(6_000L) {
            suspendCancellableCoroutine<Boolean> { cont ->
                try {
                    billingClient.startConnection(object : BillingClientStateListener {
                        override fun onBillingSetupFinished(billingResult: BillingResult) {
                            val ok = billingResult.responseCode == BillingClient.BillingResponseCode.OK
                            _isStoreConnected.value = ok
                            if (cont.isActive) cont.resume(ok)
                        }

                        override fun onBillingServiceDisconnected() {
                            _isStoreConnected.value = false
                            if (cont.isActive) cont.resume(false)
                        }
                    })
                } catch (e: Exception) {
                    Log.w(TAG, "BillingClient startConnection failed: ${e.message}")
                    _isStoreConnected.value = false
                    if (cont.isActive) cont.resume(false)
                }
            }
        } ?: false

        _isStoreConnected.value = connected && billingClient.isReady
        connected && billingClient.isReady
    }

    suspend fun queryDonationProducts() {
        if (!ensureConnected()) return
        try {
            val productList = DonationTier.entries.map { tier ->
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(tier.productId)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()
            }
            val params = QueryProductDetailsParams.newBuilder()
                .setProductList(productList)
                .build()

            val result = billingClient.queryProductDetails(params)
            if (result.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                val map = result.productDetailsList.orEmpty().associateBy { it.productId }
                _productDetailsMap.value = map
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed querying Play Billing products: ${e.message}")
        }
    }

    private suspend fun restoreExistingPurchases() {
        if (!billingClient.isReady) return
        try {
            val params = QueryPurchasesParams.newBuilder()
                .setProductType(BillingClient.ProductType.INAPP)
                .build()
            val purchasesResult = billingClient.queryPurchasesAsync(params)
            if (purchasesResult.billingResult.responseCode == BillingClient.BillingResponseCode.OK) {
                purchasesResult.purchasesList.forEach { purchase ->
                    if (purchase.purchaseState == Purchase.PurchaseState.PURCHASED) {
                        handleVerifiedPurchase(purchase, silentRestore = true)
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Failed checking existing purchases: ${e.message}")
        }
    }

    fun launchDonationFlow(hostActivity: Activity?, tier: DonationTier) {
        if (hostActivity == null || hostActivity.isFinishing || hostActivity.isDestroyed) {
            _billingStatus.value = BillingUiStatus.Error(
                appContext.getString(R.string.billing_need_window)
            )
            return
        }

        scope.launch {
            _billingStatus.value = BillingUiStatus.Processing(appContext.getString(R.string.billing_connecting))
            val connected = ensureConnected()
            if (!connected) {
                _billingStatus.value = BillingUiStatus.Info(
                    appContext.getString(R.string.billing_unavailable)
                )
                return@launch
            }

            if (!_productDetailsMap.value.containsKey(tier.productId)) {
                queryDonationProducts()
            }

            val productDetails = _productDetailsMap.value[tier.productId]
            if (productDetails == null) {
                _billingStatus.value = BillingUiStatus.Info(
                    appContext.getString(R.string.billing_inactive_sku)
                )
                return@launch
            }

            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(productDetails)
                            .build()
                    )
                )
                .build()

            val launchResult = withContext(Dispatchers.Main) {
                if (hostActivity.isFinishing || hostActivity.isDestroyed) {
                    null
                } else {
                    billingClient.launchBillingFlow(hostActivity, flowParams)
                }
            }

            if (launchResult == null) {
                _billingStatus.value = BillingUiStatus.Error(appContext.getString(R.string.billing_window_closed))
                return@launch
            }

            when (launchResult.responseCode) {
                BillingClient.BillingResponseCode.OK -> {
                    _billingStatus.value = BillingUiStatus.Processing(appContext.getString(R.string.billing_completing))
                }
                BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                    restoreExistingPurchases()
                    onVerifiedSupporterPurchase()
                    _billingStatus.value = BillingUiStatus.Success(
                        appContext.getString(R.string.billing_restored)
                    )
                }
                BillingClient.BillingResponseCode.USER_CANCELED -> {
                    _billingStatus.value = BillingUiStatus.Idle
                }
                else -> {
                    _billingStatus.value = BillingUiStatus.Error(
                        appContext.getString(
                            R.string.billing_err_fmt,
                            launchResult.debugMessage.ifBlank { "${launchResult.responseCode}" }
                        )
                    )
                }
            }
        }
    }

    override fun onPurchasesUpdated(
        billingResult: BillingResult,
        purchases: MutableList<Purchase>?
    ) {
        when (billingResult.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val list = purchases.orEmpty()
                if (list.isEmpty()) {
                    _billingStatus.value = BillingUiStatus.Idle
                    return
                }
                scope.launch {
                    list.forEach { purchase ->
                        when (purchase.purchaseState) {
                            Purchase.PurchaseState.PURCHASED -> {
                                handleVerifiedPurchase(purchase, silentRestore = false)
                            }
                            Purchase.PurchaseState.PENDING -> {
                                _billingStatus.value = BillingUiStatus.Info(
                                    appContext.getString(R.string.billing_pending)
                                )
                            }
                            else -> {
                                _billingStatus.value = BillingUiStatus.Idle
                            }
                        }
                    }
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> {
                _billingStatus.value = BillingUiStatus.Idle
            }
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                scope.launch { restoreExistingPurchases() }
                onVerifiedSupporterPurchase()
                _billingStatus.value = BillingUiStatus.Success(
                    appContext.getString(R.string.billing_restored)
                )
            }
            else -> {
                _billingStatus.value = BillingUiStatus.Error(
                    appContext.getString(
                        R.string.billing_err_fmt,
                        billingResult.debugMessage.ifBlank { "${billingResult.responseCode}" }
                    )
                )
            }
        }
    }

    private suspend fun handleVerifiedPurchase(purchase: Purchase, silentRestore: Boolean) {
        try {
            // Consuming a one-time donation both acknowledges it and allows future repeat donations.
            val consumeParams = ConsumeParams.newBuilder()
                .setPurchaseToken(purchase.purchaseToken)
                .build()
            val consumeResult = billingClient.consumePurchase(consumeParams)
            if (consumeResult.billingResult.responseCode != BillingClient.BillingResponseCode.OK &&
                !purchase.isAcknowledged
            ) {
                // Fallback to acknowledge so Google Play does not auto-refund after 3 days.
                val ackParams = AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build()
                billingClient.acknowledgePurchase(ackParams)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Non-fatal acknowledge/consume warning: ${e.message}")
        }

        onVerifiedSupporterPurchase()
        if (!silentRestore) {
            _billingStatus.value = BillingUiStatus.Success(
                appContext.getString(R.string.billing_thank_you)
            )
        }
    }

    fun endConnection() {
        try {
            if (billingClient.isReady) {
                billingClient.endConnection()
            }
        } catch (_: Exception) {
        }
    }

    companion object {
        private const val TAG = "GooglePlayBillingMgr"
    }
}
