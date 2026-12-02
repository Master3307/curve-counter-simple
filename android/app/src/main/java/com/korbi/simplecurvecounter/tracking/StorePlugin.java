package com.korbi.simplecurvecounter.tracking;

import android.util.Log;

import androidx.annotation.NonNull;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryPurchasesParams;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.korbi.simplecurvecounter.BuildConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * The one-time "unlock" purchase through Google Play Billing (store edition only).
 * The dev edition (GitHub Releases) never talks to Google Play: info() says "dev" and the web
 * layer skips the paywall.
 *
 * shortcut: the purchase is checked on the device only (no server verification); fine for a
 * 2 € unlock, upgrade to server-side verification if the app ever sells more.
 */
@CapacitorPlugin(name = "Store")
public class StorePlugin extends Plugin implements PurchasesUpdatedListener {
    private static final String TAG = "Store";
    static final String PRODUCT = "unlock";

    private BillingClient client;
    private ProductDetails details;
    private PluginCall buying;

    private static boolean isStore() {
        return "store".equals(BuildConfig.FLAVOR);
    }

    @Override
    public void load() {
        if (!isStore()) return;
        client = BillingClient.newBuilder(getContext())
            .setListener(this)
            .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
            .build();
    }

    /** Runs `then` once Google Play is connected, rejects the call otherwise. */
    private void connected(PluginCall call, Runnable then) {
        if (client == null) {
            call.reject("Purchases are not available in this edition", "UNAVAILABLE");
            return;
        }
        if (client.isReady()) {
            then.run();
            return;
        }
        client.startConnection(new BillingClientStateListener() {
            @Override
            public void onBillingSetupFinished(@NonNull BillingResult r) {
                if (r.getResponseCode() == BillingClient.BillingResponseCode.OK) then.run();
                else call.reject("Google Play is not available: " + r.getDebugMessage(), "UNAVAILABLE");
            }

            @Override
            public void onBillingServiceDisconnected() {
                // the next call connects again
            }
        });
    }

    private void loadDetails(PluginCall call, Runnable then) {
        if (details != null) {
            then.run();
            return;
        }
        QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
            .setProductList(Collections.singletonList(
                QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(PRODUCT)
                    .setProductType(BillingClient.ProductType.INAPP)
                    .build()))
            .build();
        client.queryProductDetailsAsync(params, (r, result) -> {
            List<ProductDetails> list = result.getProductDetailsList();
            if (r.getResponseCode() != BillingClient.BillingResponseCode.OK || list.isEmpty()) {
                call.reject("The unlock is not available: " + r.getDebugMessage(), "UNAVAILABLE");
                return;
            }
            details = list.get(0);
            then.run();
        });
    }

    @PluginMethod
    public void info(PluginCall call) {
        JSObject r = new JSObject();
        r.put("edition", BuildConfig.FLAVOR);
        call.resolve(r);
    }

    /** Localized price from Google Play, e.g. "1,99 €". */
    @PluginMethod
    public void product(PluginCall call) {
        connected(call, () -> loadDetails(call, () -> {
            ProductDetails.OneTimePurchaseOfferDetails offer = details.getOneTimePurchaseOfferDetails();
            JSObject r = new JSObject();
            r.put("price", offer != null ? offer.getFormattedPrice() : null);
            call.resolve(r);
        }));
    }

    @PluginMethod
    public void buy(PluginCall call) {
        connected(call, () -> loadDetails(call, () -> {
            if (buying != null) buying.reject("Replaced by a new purchase", "CANCELLED");
            buying = call;
            BillingFlowParams params = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(Collections.singletonList(
                    BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(details).build()))
                .build();
            BillingResult r = client.launchBillingFlow(getActivity(), params);
            if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) {
                buying = null;
                call.reject("Could not open Google Play: " + r.getDebugMessage(), "UNAVAILABLE");
            }
        }));
    }

    /** Whether the unlock is owned (also used for "Restore purchase"). */
    @PluginMethod
    public void owned(PluginCall call) {
        connected(call, () -> client.queryPurchasesAsync(
            QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
            (r, purchases) -> {
                if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) {
                    call.reject("Could not check the purchase: " + r.getDebugMessage(), "UNAVAILABLE");
                    return;
                }
                JSObject res = new JSObject();
                res.put("owned", handle(purchases));
                call.resolve(res);
            }));
    }

    /** "Restore purchase": Google Play already returns the account's purchases, so it's the same check. */
    @PluginMethod
    public void restore(PluginCall call) {
        owned(call);
    }

    @Override
    public void onPurchasesUpdated(@NonNull BillingResult r, List<Purchase> purchases) {
        PluginCall call = buying;
        buying = null;
        int code = r.getResponseCode();
        boolean owned = code == BillingClient.BillingResponseCode.OK && handle(purchases);
        if (code == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) owned = true;
        JSObject res = new JSObject();
        res.put("owned", owned);
        res.put("cancelled", code == BillingClient.BillingResponseCode.USER_CANCELED);
        res.put("pending", !owned && hasPending(purchases));
        if (call != null) call.resolve(res);
        // also tell the web layer when a pending purchase completes later
        if (owned) notifyListeners("owned", res);
    }

    /** True if the unlock is bought; acknowledges it (Google refunds unacknowledged ones). */
    private boolean handle(List<Purchase> purchases) {
        boolean owned = false;
        for (Purchase p : purchases != null ? purchases : new ArrayList<Purchase>()) {
            if (!p.getProducts().contains(PRODUCT) || p.getPurchaseState() != Purchase.PurchaseState.PURCHASED) continue;
            owned = true;
            if (!p.isAcknowledged()) {
                client.acknowledgePurchase(
                    AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.getPurchaseToken()).build(),
                    ack -> {
                        if (ack.getResponseCode() != BillingClient.BillingResponseCode.OK) Log.w(TAG, "acknowledge failed: " + ack.getDebugMessage());
                    });
            }
        }
        return owned;
    }

    private static boolean hasPending(List<Purchase> purchases) {
        if (purchases == null) return false;
        for (Purchase p : purchases) {
            if (p.getProducts().contains(PRODUCT) && p.getPurchaseState() == Purchase.PurchaseState.PENDING) return true;
        }
        return false;
    }
}
