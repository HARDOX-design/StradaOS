package com.stradaos.launcher;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import android.util.Base64;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.AcknowledgePurchaseResponseListener;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.ProductDetailsResponseListener;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesResponseListener;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryProductDetailsResult;
import com.android.billingclient.api.QueryPurchasesParams;
import com.android.billingclient.api.UnfetchedProduct;

import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

/**
 * Cobro de Google Play para los temas de pago (P4). Solo existe en la versión de Play (src/play); la de GitHub usa
 * src/github/java/…/Pay.java, que no hace nada, y sigue con Ko-fi y los códigos STRD.
 *
 * Cada tema de pago es un producto de compra única en Play Console con el ID «tema_<id del tema>» (tema_faro,
 * tema_carbono, tema_cards, tema_cockpit, tema_mirage), 5 USD cada uno. La compra queda en la cuenta de Google:
 * sirve en todas las pantallas y celulares con esa cuenta y vuelve sola al reinstalar («Restaurar compras»).
 *
 * Los temas comprados se guardan en las preferencias («play_owned») para que funcionen sin internet; cada vez que Play
 * responde se reemplazan por lo que Play dice (un reembolso quita el tema). Las compras se confirman (acknowledge)
 * apenas llegan: si no, Google las reembolsa a los 3 días. Pagos pendientes (efectivo, por ejemplo): el tema se
 * desbloquea solo cuando Google confirma el pago. Todas las respuestas de la librería llegan en el hilo principal.
 */
final class Pay {
    private Pay() { }

    static final int OK = 0, CANCEL = 1, PENDING = 2, UNAVAILABLE = 3, ERROR = 4, NOT_FOR_SALE = 5, NET = 6;

    interface Cb { void done(int code); }

    /** Llave pública de licencias de la app en Play Console (Monetizar → Configuración de monetización). Es pública:
     *  con ella se revisa la firma de cada compra (copiada de Play Console el 7 dic. 2026). */
    private static final String PLAY_KEY =
            "MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8AMIIBCgKCAQEAuG+z2wudJPLJS87L7mAIXFXSokI7S4Fg"
            + "2biFHK76//1cqK1GaNIY0MVU8ZmdqTMrUmCPcBOXhQmS3YAQQjE1Nrw3O45nC9wyxqkGmT8tLlcL"
            + "nn5A23KOsERLvzRIADiAugqkq4AMCvw4yfL6KJzVu0vXCPmyM+kqIzAOUTdcNjIEFCslb0G2s5nK"
            + "2RcZVNPr60Y5BdkL2vUh5GROCKfWsfKWMuIr0/avlijWrGKdZJiprDBNVRZQXjBls1fME180netM"
            + "/OLjksGLYzEpJ9yvhCWPlcF1RjWPTVt9njE43LGTM6jNqIaAplKBgrucY/i9Ukckw3s3wBFJG4hix6hqBwIDAQAB";

    private static final String PREF_OWNED = "play_owned", PREF_PENDING = "play_pending";
    private static final Handler H = new Handler(Looper.getMainLooper());

    private static BillingClient client;
    private static boolean ready, connecting;
    private static final List<Runnable> waiting = new ArrayList<>();
    private static final List<Cb> failWaiting = new ArrayList<>();
    private static final HashMap<String, ProductDetails> details = new HashMap<>();
    private static final HashSet<String> notForSale = new HashSet<>();
    private static SharedPreferences prefs;
    private static String buying;
    private static Cb buyCb;
    private static Runnable onChange;
    static String lastDebug = "";

    static String product(String theme) { return "tema_" + theme; }

    private static String theme(String product) {
        if (product == null || !product.startsWith("tema_")) return null;
        String t = product.substring(5);
        return Prem.known(t) && !Prem.free(t) ? t : null;
    }

    private static List<String> paid() {
        List<String> l = new ArrayList<>();
        for (String id : Prem.IDS) if (!Prem.free(id)) l.add(id);
        return l;
    }

    // ── Lo guardado (funciona sin internet) ──

    private static SharedPreferences p(Context c) {
        if (prefs == null) prefs = c.getApplicationContext().getSharedPreferences("launcher", Context.MODE_PRIVATE);
        return prefs;
    }

    private static HashSet<String> read(Context c, String key) {
        HashSet<String> s = new HashSet<>();
        for (String t : p(c).getString(key, "").split(",")) if (t.length() > 0) s.add(t);
        return s;
    }

    private static void write(Context c, String key, HashSet<String> s) {
        StringBuilder b = new StringBuilder();
        for (String t : s) { if (b.length() > 0) b.append(','); b.append(t); }
        p(c).edit().putString(key, b.toString()).apply();
    }

    static boolean owns(Context c, String theme) { return read(c, PREF_OWNED).contains(theme); }

    static boolean pending(Context c, String theme) { return read(c, PREF_PENDING).contains(theme); }

    static int ownedCount(Context c) { return read(c, PREF_OWNED).size(); }

    // ── Conexión ──

    /** Al abrir StradaOS: conecta con Play y repasa las compras. onChange corre si cambió algún tema comprado. */
    static void init(Context c, Runnable changed) {
        onChange = changed;
        p(c);
        connect(c, new Runnable() { public void run() { refresh(c, null); } }, null);
    }

    static void end() {
        onChange = null;
        // el cliente se deja vivo: es de la aplicación (contexto de la app), no de la actividad
    }

    private static void connect(Context c, Runnable then, Cb fail) {
        if (client == null) {
            client = BillingClient.newBuilder(c.getApplicationContext())
                .setListener(new PurchasesUpdatedListener() {
                    public void onPurchasesUpdated(BillingResult r, List<Purchase> list) { updated(r, list); } })
                .enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
                .enableAutoServiceReconnection()
                .build();
        }
        if (ready && client.isReady()) { if (then != null) then.run(); return; }
        if (then != null) waiting.add(then);
        if (fail != null) failWaiting.add(fail);
        if (connecting) return;
        connecting = true;
        try {
            client.startConnection(new BillingClientStateListener() {
                public void onBillingSetupFinished(BillingResult r) {
                    connecting = false;
                    ready = r.getResponseCode() == BillingClient.BillingResponseCode.OK;
                    lastDebug = r.getResponseCode() + " " + r.getDebugMessage();
                    List<Runnable> ok = new ArrayList<>(waiting);
                    List<Cb> ko = new ArrayList<>(failWaiting);
                    waiting.clear();
                    failWaiting.clear();
                    if (ready) for (Runnable x : ok) safe(x);
                    else for (Cb x : ko) done(x, code(r));
                }
                public void onBillingServiceDisconnected() {
                    connecting = false;
                    ready = false;
                }
            });
        } catch (Throwable t) {
            connecting = false;
            List<Cb> ko = new ArrayList<>(failWaiting);
            waiting.clear();
            failWaiting.clear();
            for (Cb x : ko) done(x, UNAVAILABLE);
        }
    }

    private static void safe(Runnable r) { try { r.run(); } catch (Throwable ignored) { } }

    private static void done(Cb cb, int code) { if (cb != null) try { cb.done(code); } catch (Throwable ignored) { } }

    private static int code(BillingResult r) {
        switch (r.getResponseCode()) {
            case BillingClient.BillingResponseCode.OK: return OK;
            case BillingClient.BillingResponseCode.USER_CANCELED: return CANCEL;
            case BillingClient.BillingResponseCode.ITEM_UNAVAILABLE: return NOT_FOR_SALE;
            case BillingClient.BillingResponseCode.NETWORK_ERROR:
            case BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE: return NET;
            case BillingClient.BillingResponseCode.BILLING_UNAVAILABLE:
            case BillingClient.BillingResponseCode.FEATURE_NOT_SUPPORTED: return UNAVAILABLE;
            default: return ERROR;
        }
    }

    // ── Precios ──

    /** Pide a Play los precios de los temas (en la moneda de la persona). cb: OK si llegó al menos uno. */
    static void prices(final Context c, final Cb cb) {
        connect(c, new Runnable() { public void run() {
            List<QueryProductDetailsParams.Product> list = new ArrayList<>();
            for (String id : paid())
                list.add(QueryProductDetailsParams.Product.newBuilder()
                    .setProductId(product(id)).setProductType(BillingClient.ProductType.INAPP).build());
            client.queryProductDetailsAsync(QueryProductDetailsParams.newBuilder().setProductList(list).build(),
                new ProductDetailsResponseListener() {
                    public void onProductDetailsResponse(final BillingResult r, final QueryProductDetailsResult res) {
                        H.post(new Runnable() { public void run() {
                            lastDebug = r.getResponseCode() + " " + r.getDebugMessage();
                            if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) { done(cb, code(r)); return; }
                            List<ProductDetails> got = res.getProductDetailsList();
                            notForSale.clear();
                            for (String id : paid()) notForSale.add(id);
                            if (got != null) for (ProductDetails d : got) {
                                String t = theme(d.getProductId());
                                if (t == null) continue;
                                details.put(t, d);
                                notForSale.remove(t);
                            }
                            if (details.isEmpty()) {
                                // Por qué no llegaron (Billing 8+): 3 = no existe para este paquete/cuenta, 4 = sin opción de compra válida, 2 = ID inválido.
                                StringBuilder sb = new StringBuilder("0 · ").append(c.getPackageName());
                                try {
                                    List<UnfetchedProduct> miss = res.getUnfetchedProductList();
                                    if (miss != null) for (UnfetchedProduct u : miss)
                                        sb.append(" · ").append(u.getProductId()).append('=').append(u.getStatusCode());
                                } catch (Throwable ignored) { }
                                lastDebug = sb.toString();
                            }
                            done(cb, details.isEmpty() ? NOT_FOR_SALE : OK);
                        }});
                    }
                });
        }}, cb);
    }

    /** Precio del tema como lo muestra Play («US$ 4.99», «$ 19.900»), o null si todavía no llegó. */
    static String price(String theme) {
        ProductDetails d = details.get(theme);
        if (d == null) return null;
        ProductDetails.OneTimePurchaseOfferDetails o = d.getOneTimePurchaseOfferDetails();
        return o == null ? null : o.getFormattedPrice();
    }

    static boolean forSale(String theme) { return details.containsKey(theme) && !notForSale.contains(theme); }

    // ── Comprar ──

    static void buy(final Activity a, final String theme, final Cb cb) {
        connect(a, new Runnable() { public void run() {
            ProductDetails d = details.get(theme);
            if (d == null) {
                prices(a, new Cb() { public void done(int code) {
                    if (details.containsKey(theme)) launch(a, theme, cb);
                    else Pay.done(cb, code == OK ? NOT_FOR_SALE : code);
                }});
                return;
            }
            launch(a, theme, cb);
        }}, cb);
    }

    private static void launch(Activity a, String theme, Cb cb) {
        ProductDetails d = details.get(theme);
        BillingFlowParams.ProductDetailsParams.Builder pb = BillingFlowParams.ProductDetailsParams.newBuilder().setProductDetails(d);
        ProductDetails.OneTimePurchaseOfferDetails o = d.getOneTimePurchaseOfferDetails();
        String tok = o == null ? null : o.getOfferToken();
        if (tok != null && tok.length() > 0) pb.setOfferToken(tok);
        List<BillingFlowParams.ProductDetailsParams> list = new ArrayList<>();
        list.add(pb.build());
        buying = theme;
        buyCb = cb;
        BillingResult r;
        try {
            r = client.launchBillingFlow(a, BillingFlowParams.newBuilder().setProductDetailsParamsList(list).build());
        } catch (Throwable t) {
            buying = null;
            buyCb = null;
            done(cb, ERROR);
            return;
        }
        lastDebug = r.getResponseCode() + " " + r.getDebugMessage();
        if (r.getResponseCode() == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            buying = null;
            buyCb = null;
            refresh(a, cb);
        } else if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) {
            buying = null;
            buyCb = null;
            done(cb, code(r));
        }
        // OK: la ventana de Google está abierta; la respuesta llega en updated()
    }

    private static void updated(BillingResult r, List<Purchase> list) {
        final String t = buying;
        final Cb cb = buyCb;
        buying = null;
        buyCb = null;
        lastDebug = r.getResponseCode() + " " + r.getDebugMessage();
        int rc = r.getResponseCode();
        if (rc == BillingClient.BillingResponseCode.OK && list != null) {
            handle(list, false);
            int out = ERROR;
            if (t != null) {
                if (prefs != null && read(null, PREF_OWNED).contains(t)) out = OK;
                else if (prefs != null && read(null, PREF_PENDING).contains(t)) out = PENDING;
            } else out = OK;
            done(cb, out);
        } else if (rc == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
            if (prefs != null) refresh(null, cb); else done(cb, OK);
        } else {
            done(cb, code(r));
        }
    }

    // ── Restaurar / repasar compras ──

    /** Pregunta a Play qué temas tiene esta cuenta. cb: OK (con lo de Play ya guardado) o el error. */
    static void refresh(final Context c, final Cb cb) {
        if (c != null) p(c);
        Context ctx = c;
        if (ctx == null && client == null) { done(cb, UNAVAILABLE); return; }
        Runnable q = new Runnable() { public void run() {
            client.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
                new PurchasesResponseListener() {
                    public void onQueryPurchasesResponse(final BillingResult r, final List<Purchase> list) {
                        H.post(new Runnable() { public void run() {
                            lastDebug = r.getResponseCode() + " " + r.getDebugMessage();
                            if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) { done(cb, code(r)); return; }
                            handle(list == null ? new ArrayList<Purchase>() : list, true);
                            done(cb, OK);
                        }});
                    }
                });
        }};
        if (ctx != null) connect(ctx, q, cb);
        else if (ready && client.isReady()) q.run();
        else done(cb, UNAVAILABLE);
    }

    /** full: la lista es TODO lo que tiene la cuenta (reemplaza lo guardado); si no, solo se suma lo que llegó. */
    private static void handle(List<Purchase> list, boolean full) {
        if (prefs == null) return;
        HashSet<String> before = read(null, PREF_OWNED);
        HashSet<String> owned = full ? new HashSet<String>() : new HashSet<>(before);
        HashSet<String> pend = full ? new HashSet<String>() : read(null, PREF_PENDING);
        for (Purchase pu : list) {
            List<String> prods = pu.getProducts();
            if (prods == null) continue;
            int st = pu.getPurchaseState();
            if (st == Purchase.PurchaseState.PURCHASED) {
                if (!verify(pu.getOriginalJson(), pu.getSignature())) continue;
                for (String pr : prods) { String t = theme(pr); if (t != null) { owned.add(t); pend.remove(t); } }
                if (!pu.isAcknowledged()) ack(pu.getPurchaseToken());
            } else if (st == Purchase.PurchaseState.PENDING) {
                for (String pr : prods) { String t = theme(pr); if (t != null && !owned.contains(t)) pend.add(t); }
            }
        }
        write(null, PREF_OWNED, owned);
        write(null, PREF_PENDING, pend);
        if (!owned.equals(before) && onChange != null) safe(onChange);
    }

    private static void ack(String token) {
        try {
            client.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(token).build(),
                new AcknowledgePurchaseResponseListener() {
                    public void onAcknowledgePurchaseResponse(BillingResult r) {
                        // si falla, el próximo repaso (al abrir StradaOS o al restaurar) lo intenta de nuevo
                        lastDebug = "ack " + r.getResponseCode() + " " + r.getDebugMessage();
                    }
                });
        } catch (Throwable ignored) { }
    }

    /** Firma de Google sobre la compra (SHA1withRSA con la llave de licencias de la app). */
    private static boolean verify(String json, String sig) {
        if (PLAY_KEY.length() == 0) return true;
        if (json == null || sig == null || sig.length() == 0) return false;
        try {
            PublicKey k = KeyFactory.getInstance("RSA").generatePublic(new X509EncodedKeySpec(Base64.decode(PLAY_KEY, Base64.DEFAULT)));
            Signature s = Signature.getInstance("SHA1withRSA");
            s.initVerify(k);
            s.update(json.getBytes("UTF-8"));
            return s.verify(Base64.decode(sig, Base64.DEFAULT));
        } catch (Throwable t) {
            return false;
        }
    }
}
