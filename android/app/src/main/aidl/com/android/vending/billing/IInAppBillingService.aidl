package com.android.vending.billing;

import android.os.Bundle;

/**
 * The in-app billing interface (version 3) that Cafe Bazaar and Myket both implement.
 * The order of the methods decides the binder transaction numbers, so it must not change:
 * only the first five are used here, and they keep the same numbers as in the original interface.
 */
interface IInAppBillingService {
    int isBillingSupported(int apiVersion, String packageName, String type);
    Bundle getSkuDetails(int apiVersion, String packageName, String type, in Bundle skusBundle);
    Bundle getBuyIntent(int apiVersion, String packageName, String sku, String type, String developerPayload);
    Bundle getPurchases(int apiVersion, String packageName, String type, String continuationToken);
    int consumePurchase(int apiVersion, String packageName, String purchaseToken);
}
