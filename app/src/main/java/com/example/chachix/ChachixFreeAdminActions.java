package com.example.chachix;

import android.app.Activity;
import android.widget.Toast;

import com.google.android.gms.tasks.Task;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * School demonstration only: Firestore Spark alternative to callable Cloud Functions.
 * Every write requires Firebase Auth custom claim admin=true in Firestore Security Rules.
 * No secrets/service account are embedded in this Android class.
 */
public final class ChachixFreeAdminActions {
    private static final String[] IDS = {
            "richy", "scentricity", "luminous", "kelsey", "candice"
    };
    private static final String[] NAMES = {
            "Richy Scent", "Scentricity", "Luminous", "Kelsey", "Candice"
    };
    private static final String[] STANDARD_SIZES = {"100ML", "50ML", "30ML", "15ML"};
    private static final String[] RICHY_SIZES = {"100ML", "50ML", "30ML", "10ML"};
    private static final String[] SCENTRICITY_SIZES = {"100ML", "15ML", "30ML", "10ML"};
    private static final long[] PRICE_CENTS = {39900L, 25200L, 20000L, 13600L};
    private static final long MAX_STOCK = 100000L;

    private ChachixFreeAdminActions() { }

    public static void call(Activity activity, FirebaseFirestore db, FirebaseAuth auth,
                            String functionName, Map<String, Object> payload, String message) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            toast(activity, "Sign in as administrator again.");
            return;
        }
        final String uid = user.getUid();
        try {
            Task<?> task;
            switch (functionName) {
                case "initializeChachixCatalog":
                    task = initializeCatalog(db);
                    break;
                case "updateProductStock":
                    task = updateStock(db, uid,
                            (String) payload.get("productId"),
                            (String) payload.get("size"),
                            longValue(payload.get("stock")));
                    break;
                case "updateCodOrderStatus":
                    task = updateOrder(db, uid,
                            (String) payload.get("orderId"),
                            (String) payload.get("status"));
                    break;
                default:
                    throw new IllegalArgumentException("Unknown administration operation.");
            }
            task.addOnSuccessListener(activity, result -> toast(activity, message))
                    .addOnFailureListener(activity, error -> {
                        toast(activity, ChachixPhase3FOrderGuard.friendlyError(error));
                    });
        } catch (Exception error) {
            toast(activity, "Update failed: " + error.getMessage());
        }
    }

    /** Create absent catalog documents only. Never overwrite existing stock. */
    private static Task<Integer> initializeCatalog(FirebaseFirestore db) {
        return db.runTransaction(tx -> {
            List<DocumentReference> refs = new ArrayList<>();
            List<DocumentSnapshot> docs = new ArrayList<>();
            for (String id : IDS) {
                DocumentReference ref = db.collection("products").document(id);
                refs.add(ref);
                docs.add(tx.get(ref));
            }
            int count = 0;
            for (int i = 0; i < refs.size(); i++) {
                if (docs.get(i).exists()) continue;
                String[] sizes = sizesFor(IDS[i]);
                Map<String, Object> variants = new HashMap<>();
                for (int j = 0; j < sizes.length; j++) {
                    Map<String, Object> option = new HashMap<>();
                    option.put("priceCents", PRICE_CENTS[j]);
                    option.put("stock", 0L);
                    variants.put(sizes[j], option);
                }
                Map<String, Object> product = new HashMap<>();
                product.put("name", NAMES[i]);
                product.put("active", true);
                product.put("variants", variants);
                product.put("createdAt", FieldValue.serverTimestamp());
                product.put("updatedAt", FieldValue.serverTimestamp());
                tx.set(refs.get(i), product);
                count++;
            }
            return count;
        });
    }

    /** Admin stock edit. The rules also protect fixed prices and quantities. */
    private static Task<Void> updateStock(FirebaseFirestore db, String uid,
                                          String productId, String size, long stock) {
        if (!validProductId(productId) || !Arrays.asList(sizesFor(productId)).contains(size)
                || stock < 0 || stock > MAX_STOCK) {
            throw new IllegalArgumentException("Invalid product, size or stock.");
        }
        DocumentReference ref = db.collection("products").document(productId);
        return db.runTransaction(tx -> {
            DocumentSnapshot snap = tx.get(ref);
            if (!snap.exists()) throw new IllegalStateException("Catalog product not found.");
            Map<String, Object> variants = mapCopy(snap.get("variants"));
            if (!variants.containsKey(size)) throw new IllegalStateException("Variant not found.");
            Map<String, Object> option = mapCopy(variants.get(size));
            option.put("stock", stock);
            variants.put(size, option);
            tx.update(ref, "variants", variants, "updatedAt", FieldValue.serverTimestamp(),
                    "lastUpdatedBy", uid);
            return null;
        });
    }

    /** Atomic order transition and stock adjustment (all reads precede writes). */
    private static Task<Void> updateOrder(FirebaseFirestore db, String uid,
                                          String orderId, String next) {
        if (orderId == null || orderId.trim().isEmpty() || orderId.contains("/")
                || next == null) throw new IllegalArgumentException("Invalid order request.");
        DocumentReference orderRef = db.collection("orders").document(orderId);
        return db.runTransaction(tx -> {
            DocumentSnapshot order = tx.get(orderRef);
            if (!order.exists()) throw new IllegalStateException("Order not found.");
            String old = order.getString("status");
            if (!canTransition(old, next)) {
                throw new IllegalStateException("Cannot move " + old + " to " + next + ".");
            }

            boolean adjust = ("pending".equals(old) && "confirmed".equals(next))
                    || ("confirmed".equals(old) && "cancelled".equals(next));
            if (adjust) {
                Object rawItems = order.get("items");
                if (!(rawItems instanceof List) || ((List<?>) rawItems).isEmpty()) {
                    throw new IllegalStateException("Order has no valid items.");
                }
                List<OrderLine> lines = readLines((List<?>) rawItems);

                // Read each product document before performing any transaction writes.
                Map<String, DocumentReference> productRefs = new LinkedHashMap<>();
                Map<String, DocumentSnapshot> productDocs = new LinkedHashMap<>();
                for (OrderLine line : lines) {
                    if (!productRefs.containsKey(line.productId)) {
                        DocumentReference ref = db.collection("products").document(line.productId);
                        productRefs.put(line.productId, ref);
                    }
                }
                for (String id : new TreeSet<>(productRefs.keySet())) {
                    DocumentSnapshot product = tx.get(productRefs.get(id));
                    if (!product.exists()) throw new IllegalStateException("Missing inventory: " + id);
                    productDocs.put(id, product);
                }
                Map<String, Map<String, Object>> changed = new LinkedHashMap<>();
                long subtotal = 0;
                for (OrderLine line : lines) {
                    DocumentSnapshot product = productDocs.get(line.productId);
                    if (!Boolean.TRUE.equals(product.getBoolean("active"))) {
                        throw new IllegalStateException("Product inactive: " + line.productId);
                    }
                    Map<String, Object> variants = changed.get(line.productId);
                    if (variants == null) {
                        variants = mapCopy(product.get("variants"));
                        changed.put(line.productId, variants);
                    }
                    Map<String, Object> option = mapCopy(variants.get(line.size));
                    if (option.isEmpty()) throw new IllegalStateException("Unknown variant: " + line.size);
                    long price = longValue(option.get("priceCents"));
                    if (price <= 0 || price != line.unitPriceCents) {
                        throw new IllegalStateException("Order prices do not match the catalog.");
                    }
                    subtotal = Math.addExact(subtotal, Math.multiplyExact(price, line.quantity));
                    long existing = longValue(option.get("stock"));
                    long updated = ChachixPhase3FOrderGuard.nextStock(
                            existing, line.quantity, "cancelled".equals(next));
                    if (updated < 0 || updated > MAX_STOCK) {
                        throw new IllegalStateException("Insufficient/invalid stock: " + line.productId + " " + line.size);
                    }
                    option.put("stock", updated);
                    variants.put(line.size, option);
                }
                if ("confirmed".equals(next)) {
                    long recorded = longValue(order.get("subtotalCents"));
                    if (subtotal != recorded) {
                        throw new IllegalStateException("Order subtotal does not match the catalog.");
                    }
                }
                for (String id : changed.keySet()) {
                    tx.update(productRefs.get(id), "variants", changed.get(id),
                            "updatedAt", FieldValue.serverTimestamp(), "lastUpdatedBy", uid);
                }
            }
            tx.update(orderRef, "status", next,
                    "updatedAt", FieldValue.serverTimestamp(), "lastUpdatedBy", uid);
            // PHASE3C: an immutable status-history event written ATOMICALLY with this update.
            // Deterministic document ID makes retries safe; no duplicates from replayed UI taps.
            DocumentReference historyRef = orderRef.collection("history").document(next);
            Map<String, Object> historyEntry = new HashMap<>();
            historyEntry.put("status", next);
            historyEntry.put("changedAt", FieldValue.serverTimestamp());
            historyEntry.put("changedBy", uid);
            tx.set(historyRef, historyEntry);
            return null;
        });
    }

    private static boolean canTransition(String old, String next) {
        // PHASE3F_ORDER_GUARD: verified state machine; retrying the same status is rejected.
        return ChachixPhase3FOrderGuard.canTransition(old, next);
    }

    private static final class OrderLine {
        final String productId;
        final String size;
        final long quantity;
        final long unitPriceCents;
        OrderLine(String productId, String size, long quantity, long unitPriceCents) {
            this.productId = productId;
            this.size = size;
            this.quantity = quantity;
            this.unitPriceCents = unitPriceCents;
        }
    }

    private static List<OrderLine> readLines(List<?> rawItems) {
        if (rawItems.size() > 30) throw new IllegalStateException("Too many order items.");
        List<OrderLine> items = new ArrayList<>();
        for (Object raw : rawItems) {
            if (!(raw instanceof Map)) throw new IllegalStateException("Invalid order row.");
            Map<?, ?> data = (Map<?, ?>) raw;
            Object keyValue = data.get("key");
            Object sizeValue = data.get("size");
            if (!(keyValue instanceof String) || !(sizeValue instanceof String)) {
                throw new IllegalStateException("Invalid order variant.");
            }
            String key = (String) keyValue;
            String size = (String) sizeValue;
            int separator = key.lastIndexOf('_');
            if (separator < 1 || !key.substring(separator + 1).equals(size)) {
                throw new IllegalStateException("Invalid product key.");
            }
            String productId = key.substring(0, separator);
            if (!validProductId(productId) || !Arrays.asList(sizesFor(productId)).contains(size)) {
                throw new IllegalStateException("Unknown product variant.");
            }
            long quantity = longValue(data.get("quantity"));
            long cents = longValue(data.get("unitPriceCents"));
            if (quantity < 1 || quantity > 99 || cents <= 0) {
                throw new IllegalStateException("Invalid quantity or price.");
            }
            items.add(new OrderLine(productId, size, quantity, cents));
        }
        return items;
    }

    private static String[] sizesFor(String id) {
        if ("scentricity".equals(id)) return SCENTRICITY_SIZES;
        if ("richy".equals(id)) return RICHY_SIZES;
        return STANDARD_SIZES;
    }
    private static boolean validProductId(String id) {
        if (id == null) return false;
        for (String candidate : IDS) if (candidate.equals(id)) return true;
        return false;
    }
    private static long longValue(Object value) {
        if (!(value instanceof Number)) throw new IllegalArgumentException("Invalid numeric field.");
        return ((Number) value).longValue();
    }
    @SuppressWarnings("unchecked")
    private static Map<String, Object> mapCopy(Object value) {
        if (!(value instanceof Map)) throw new IllegalArgumentException("Invalid inventory document.");
        return new HashMap<>((Map<String, Object>) value);
    }
    private static void toast(Activity activity, String message) {
        Toast.makeText(activity, message, Toast.LENGTH_LONG).show();
    }
}
