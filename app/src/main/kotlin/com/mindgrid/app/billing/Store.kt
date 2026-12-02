package com.mindgrid.app.billing

import android.app.Activity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Product ID of the one-time upgrade. Create an in-app product with exactly this ID in Play Console. */
const val PLUS_PRODUCT_ID = "grid_gym_plus"

/**
 * The one-time "Grid Gym Plus" upgrade. It is cosmetic only (every colour theme now, plus exclusive
 * themes); gameplay, hints and levels are the same for everyone.
 *
 * Ownership is cached in settings so it works offline; [refresh] re-checks it with Google Play.
 */
interface Store {
    /** The upgrade's localised price, or null while unknown or when Google Play billing isn't available. */
    val price: StateFlow<String?>

    /** Opens Google Play's purchase sheet. Does nothing until [price] is known. */
    fun buy(activity: Activity)

    /** Re-checks the product and past purchases with Google Play. */
    fun refresh()
}

/** No billing: used by tests and wherever Google Play isn't available. */
object NoStore : Store {
    override val price: StateFlow<String?> = MutableStateFlow(null)
    override fun buy(activity: Activity) = Unit
    override fun refresh() = Unit
}
