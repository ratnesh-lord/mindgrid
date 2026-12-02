package com.mindgrid.app.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import com.mindgrid.app.data.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * [Store] backed by the Google Play Billing Library. Nothing connects to Google Play until the first
 * [refresh] (when Settings opens), so app start-up never waits on billing.
 */
class PlayStore(
    context: Context,
    private val scope: CoroutineScope,
    private val settings: SettingsRepository,
) : Store {
    private val _price = MutableStateFlow<String?>(null)
    override val price: StateFlow<String?> = _price

    @Volatile private var details: ProductDetails? = null

    private val appContext = context.applicationContext

    private val client: BillingClient by lazy {
        BillingClient.newBuilder(appContext)
            .setListener { result, purchases ->
                if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases.orEmpty(), complete = false)
            }
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .enableAutoServiceReconnection()
            .build()
    }

    @Volatile private var connecting = false

    private fun connect() {
        if (connecting) return
        connecting = true
        client.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result: BillingResult) {
                connecting = false
                if (result.responseCode == BillingClient.BillingResponseCode.OK) refresh()
                else Log.i(TAG, "billing unavailable: ${result.responseCode}")
            }

            // Later calls reconnect by themselves (auto service reconnection).
            override fun onBillingServiceDisconnected() {
                connecting = false
            }
        })
    }

    override fun refresh() {
        if (!client.isReady) {
            connect()
            return
        }
        val product = QueryProductDetailsParams.Product.newBuilder()
            .setProductId(PLUS_PRODUCT_ID)
            .setProductType(BillingClient.ProductType.INAPP)
            .build()
        client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(listOf(product)).build()) { result, found ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) {
                val plus = found.productDetailsList.firstOrNull { it.productId == PLUS_PRODUCT_ID }
                details = plus
                _price.value = plus?.oneTimePurchaseOfferDetails?.formattedPrice
            }
        }
        val owned = QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build()
        client.queryPurchasesAsync(owned) { result, purchases ->
            if (result.responseCode == BillingClient.BillingResponseCode.OK) handle(purchases, complete = true)
        }
    }

    override fun buy(activity: Activity) {
        val plus = details ?: return
        val params = BillingFlowParams.newBuilder()
            .setProductDetailsParamsList(listOf(BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(plus).build()))
            .build()
        client.launchBillingFlow(activity, params)
    }

    /**
     * [complete] is true for a full query from Google Play, which is the truth (a refunded purchase is no
     * longer listed). Purchase updates only ever add, so they never remove ownership.
     */
    private fun handle(purchases: List<Purchase>, complete: Boolean) {
        val plus = purchases.filter { PLUS_PRODUCT_ID in it.products }
        val bought = plus.filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
        // Google refunds purchases that aren't acknowledged within three days.
        bought.filterNot { it.isAcknowledged }.forEach { p ->
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.purchaseToken).build()) { r ->
                Log.i(TAG, "acknowledge: ${r.responseCode}")
            }
        }
        val owned = bought.isNotEmpty()
        if (owned || complete) scope.launch { settings.setPlusOwned(owned) }
    }

    private companion object {
        const val TAG = "GridGymStore"
    }
}
