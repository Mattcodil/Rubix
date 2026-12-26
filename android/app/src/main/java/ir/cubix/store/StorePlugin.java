package ir.cubix.store;

import android.app.Activity;
import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.IBinder;
import android.util.Base64;
import android.util.Log;

import com.android.vending.billing.IInAppBillingService;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.annotation.CapacitorPlugin;
import com.getcapacitor.PluginMethod;

import org.json.JSONArray;
import org.json.JSONObject;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * In-app purchases through Cafe Bazaar or Myket.
 * Both stores speak the same in-app billing protocol (version 3) and differ only in the app they talk to,
 * so one class serves both. Which store this build is for comes from four manifest meta-data values that
 * each Gradle flavor fills in: package, bind action, and the store's public key (used to check the signature
 * of every purchase before it is trusted).
 *
 * JavaScript name: StorePay. The methods mirror what the game's shop code expects.
 */
@CapacitorPlugin(name = "StorePay")
public class StorePlugin extends Plugin {
    private static final String TAG = "StorePay";
    private static final int API = 3;
    private static final int BUY_REQUEST = 9421;
    private static StorePlugin active;

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final List<Waiting> waiting = new ArrayList<>();
    private IInAppBillingService service;
    private boolean binding;
    private PluginCall pendingPurchase;

    private static class Waiting {
        final PluginCall call;
        final Runnable job;
        Waiting(PluginCall call, Runnable job) { this.call = call; this.job = job; }
    }

    @Override
    public void load() {
        active = this;
    }

    /** MainActivity forwards onActivityResult here: the purchase screen is started with an IntentSender. */
    public static void onHostActivityResult(int requestCode, int resultCode, Intent data) {
        if (active != null) active.handleResult(requestCode, resultCode, data);
    }

    // ---- configuration written into the manifest by the Gradle flavor ----
    private String meta(String key) {
        try {
            ApplicationInfo ai = getContext().getPackageManager()
                    .getApplicationInfo(getContext().getPackageName(), PackageManager.GET_META_DATA);
            Object v = ai.metaData == null ? null : ai.metaData.get(key);
            return v == null ? "" : String.valueOf(v);
        } catch (Exception e) {
            return "";
        }
    }

    private boolean storeInstalled() {
        try {
            getContext().getPackageManager().getPackageInfo(meta("ir.cubix.store.PACKAGE"), 0);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    // ---- connecting to the store app ----
    private final ServiceConnection connection = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            List<Waiting> run;
            synchronized (StorePlugin.this) {
                service = IInAppBillingService.Stub.asInterface(binder);
                binding = false;
                run = new ArrayList<>(waiting);
                waiting.clear();
            }
            for (Waiting w : run) io.execute(w.job);
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            synchronized (StorePlugin.this) {
                service = null;
                binding = false;
            }
        }
    };

    private void failWaiting(String message, String code) {
        List<Waiting> run;
        synchronized (this) {
            binding = false;
            run = new ArrayList<>(waiting);
            waiting.clear();
        }
        for (Waiting w : run) w.call.reject(message, code);
    }

    /** Runs the job once the store app is connected (on a background thread, because binder calls block). */
    private void whenConnected(PluginCall call, Runnable job) {
        boolean start;
        synchronized (this) {
            if (service != null) {
                io.execute(job);
                return;
            }
            waiting.add(new Waiting(call, job));
            start = !binding;
            if (start) binding = true;
        }
        if (!start) return;
        if (!storeInstalled()) {
            failWaiting("STORE_NOT_INSTALLED", "STORE_NOT_INSTALLED");
            return;
        }
        boolean ok = false;
        try {
            Intent intent = new Intent(meta("ir.cubix.store.BIND"));
            intent.setPackage(meta("ir.cubix.store.PACKAGE"));
            ok = getContext().bindService(intent, connection, Context.BIND_AUTO_CREATE);
        } catch (SecurityException e) {
            Log.w(TAG, "bindService refused", e);
        }
        if (!ok) failWaiting("STORE_CONNECT_FAILED", "STORE_CONNECT_FAILED");
    }

    @Override
    protected void handleOnDestroy() {
        try {
            if (service != null) getContext().unbindService(connection);
        } catch (Exception ignored) {
        }
        service = null;
        io.shutdown();
        if (active == this) active = null;
    }

    // ---- JavaScript API ----

    /** Which store this build is made for, and whether its app is on the phone. */
    @PluginMethod
    public void getStore(PluginCall call) {
        JSObject r = new JSObject();
        r.put("id", meta("ir.cubix.store.ID"));
        r.put("installed", storeInstalled());
        r.put("keyConfigured", !meta("ir.cubix.store.KEY").isEmpty());
        call.resolve(r);
    }

    @PluginMethod
    public void isBillingSupported(final PluginCall call) {
        if (!storeInstalled()) {
            JSObject r = new JSObject();
            r.put("isBillingSupported", false);
            call.resolve(r);
            return;
        }
        whenConnected(call, new Runnable() {
            @Override
            public void run() {
                try {
                    int code = service.isBillingSupported(API, getContext().getPackageName(), "inapp");
                    JSObject r = new JSObject();
                    r.put("isBillingSupported", code == 0);
                    call.resolve(r);
                } catch (Exception e) {
                    call.reject("BILLING_ERROR", "BILLING_ERROR", e);
                }
            }
        });
    }

    @PluginMethod
    public void getProducts(final PluginCall call) {
        final List<String> ids = new ArrayList<>();
        JSArray arr = call.getArray("productIdentifiers");
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) ids.add(arr.optString(i));
        }
        whenConnected(call, new Runnable() {
            @Override
            public void run() {
                try {
                    Bundle query = new Bundle();
                    query.putStringArrayList("ITEM_ID_LIST", new ArrayList<>(ids));
                    Bundle reply = service.getSkuDetails(API, getContext().getPackageName(), "inapp", query);
                    int code = reply.getInt("RESPONSE_CODE", 6);
                    if (code != 0) {
                        call.reject("BILLING_ERROR_" + code, "BILLING_ERROR");
                        return;
                    }
                    JSArray out = new JSArray();
                    ArrayList<String> details = reply.getStringArrayList("DETAILS_LIST");
                    if (details != null) {
                        for (String s : details) {
                            JSONObject j = new JSONObject(s);
                            JSObject o = new JSObject();
                            o.put("identifier", j.optString("productId"));
                            o.put("title", j.optString("title"));
                            o.put("priceString", j.optString("price"));
                            out.put(o);
                        }
                    }
                    JSObject r = new JSObject();
                    r.put("products", out);
                    call.resolve(r);
                } catch (Exception e) {
                    call.reject("BILLING_ERROR", "BILLING_ERROR", e);
                }
            }
        });
    }

    @PluginMethod
    public void purchaseProduct(final PluginCall call) {
        final String sku = call.getString("productIdentifier");
        if (sku == null || sku.isEmpty()) {
            call.reject("MISSING_PRODUCT", "MISSING_PRODUCT");
            return;
        }
        whenConnected(call, new Runnable() {
            @Override
            public void run() {
                try {
                    Bundle reply = service.getBuyIntent(API, getContext().getPackageName(), sku, "inapp",
                            UUID.randomUUID().toString());
                    int code = reply.getInt("RESPONSE_CODE", 6);
                    if (code == 7) {
                        call.reject("ITEM_ALREADY_OWNED", "ALREADY_OWNED");
                        return;
                    }
                    if (code != 0) {
                        call.reject("BILLING_ERROR_" + code, "BILLING_ERROR");
                        return;
                    }
                    final PendingIntent pi = reply.getParcelable("BUY_INTENT");
                    if (pi == null) {
                        call.reject("NO_BUY_INTENT", "BILLING_ERROR");
                        return;
                    }
                    synchronized (StorePlugin.this) {
                        pendingPurchase = call;
                    }
                    getActivity().runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                getActivity().startIntentSenderForResult(pi.getIntentSender(), BUY_REQUEST,
                                        new Intent(), 0, 0, 0);
                            } catch (Exception e) {
                                PluginCall c = takePending();
                                if (c != null) c.reject("BILLING_ERROR", "BILLING_ERROR", e);
                            }
                        }
                    });
                } catch (Exception e) {
                    call.reject("BILLING_ERROR", "BILLING_ERROR", e);
                }
            }
        });
    }

    private synchronized PluginCall takePending() {
        PluginCall c = pendingPurchase;
        pendingPurchase = null;
        return c;
    }

    private void handleResult(int requestCode, int resultCode, Intent data) {
        if (requestCode != BUY_REQUEST) return;
        PluginCall call = takePending();
        if (call == null) return;
        int code = data == null ? -1 : data.getIntExtra("RESPONSE_CODE", 0);
        if (resultCode == Activity.RESULT_OK && code == 0 && data != null) {
            String json = data.getStringExtra("INAPP_PURCHASE_DATA");
            String sig = data.getStringExtra("INAPP_DATA_SIGNATURE");
            if (json == null || !verify(json, sig)) {
                call.reject("SIGNATURE_INVALID", "SIGNATURE_INVALID");
                return;
            }
            try {
                call.resolve(toTransaction(json));
            } catch (Exception e) {
                call.reject("BAD_PURCHASE_DATA", "BAD_PURCHASE_DATA", e);
            }
        } else if (resultCode == Activity.RESULT_CANCELED || code == 1) {
            call.reject("User cancelled", "CANCELLED");
        } else {
            call.reject("BILLING_ERROR_" + code, "BILLING_ERROR");
        }
    }

    @PluginMethod
    public void consumePurchase(final PluginCall call) {
        final String token = call.getString("purchaseToken");
        if (token == null || token.isEmpty()) {
            call.reject("MISSING_TOKEN", "MISSING_TOKEN");
            return;
        }
        whenConnected(call, new Runnable() {
            @Override
            public void run() {
                try {
                    int code = service.consumePurchase(API, getContext().getPackageName(), token);
                    if (code == 0) call.resolve();
                    else call.reject("BILLING_ERROR_" + code, "BILLING_ERROR");
                } catch (Exception e) {
                    call.reject("BILLING_ERROR", "BILLING_ERROR", e);
                }
            }
        });
    }

    /** Everything the player owns and has not consumed yet (unconsumed coin packs, and the unlock-all pack). */
    @PluginMethod
    public void getPurchases(final PluginCall call) {
        whenConnected(call, new Runnable() {
            @Override
            public void run() {
                try {
                    JSArray out = new JSArray();
                    String continuation = null;
                    do {
                        Bundle reply = service.getPurchases(API, getContext().getPackageName(), "inapp", continuation);
                        int code = reply.getInt("RESPONSE_CODE", 6);
                        if (code != 0) {
                            call.reject("BILLING_ERROR_" + code, "BILLING_ERROR");
                            return;
                        }
                        ArrayList<String> datas = reply.getStringArrayList("INAPP_PURCHASE_DATA_LIST");
                        ArrayList<String> sigs = reply.getStringArrayList("INAPP_DATA_SIGNATURE_LIST");
                        if (datas != null) {
                            for (int i = 0; i < datas.size(); i++) {
                                String sig = sigs != null && i < sigs.size() ? sigs.get(i) : null;
                                if (verify(datas.get(i), sig)) out.put(toTransaction(datas.get(i)));
                                else Log.w(TAG, "ignored a purchase with a bad signature");
                            }
                        }
                        continuation = reply.getString("INAPP_CONTINUATION_TOKEN");
                    } while (continuation != null);
                    JSObject r = new JSObject();
                    r.put("purchases", out);
                    call.resolve(r);
                } catch (Exception e) {
                    call.reject("BILLING_ERROR", "BILLING_ERROR", e);
                }
            }
        });
    }

    // ---- purchase data ----
    private static JSObject toTransaction(String json) throws Exception {
        JSONObject j = new JSONObject(json);
        String token = j.optString("purchaseToken");
        String order = j.optString("orderId");
        JSObject o = new JSObject();
        o.put("productIdentifier", j.optString("productId"));
        o.put("orderId", order.isEmpty() ? token : order);
        o.put("purchaseToken", token);
        o.put("purchaseState", j.optInt("purchaseState", 0) == 0 ? "PURCHASED" : "NOT_PURCHASED");
        return o;
    }

    /** Checks the store's RSA signature of a purchase. With no key configured the check is skipped (set the key before release). */
    private boolean verify(String data, String signatureB64) {
        String key = meta("ir.cubix.store.KEY");
        if (key.isEmpty()) {
            Log.w(TAG, "no store public key configured: purchases are not signature-checked");
            return true;
        }
        if (data == null || signatureB64 == null || signatureB64.isEmpty()) return false;
        try {
            PublicKey pk = KeyFactory.getInstance("RSA")
                    .generatePublic(new X509EncodedKeySpec(Base64.decode(key, Base64.DEFAULT)));
            Signature s = Signature.getInstance("SHA1withRSA");
            s.initVerify(pk);
            s.update(data.getBytes("UTF-8"));
            return s.verify(Base64.decode(signatureB64, Base64.DEFAULT));
        } catch (Exception e) {
            Log.w(TAG, "signature check failed", e);
            return false;
        }
    }
}
