package com.example.chachix;

import com.google.android.gms.tasks.Task;
import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * PHASE3E: A read-only projection of Phase 3C order/history data.
 * Only read receipts are written to users/{uid}/notificationReads.
 * There is NO new write to orders, order history, stock, or product records.
 */
final class ChachixPhase3EFeed {
    interface Observer {
        void onChanged(List<Notice> notices, Set<String> readIds,
                       boolean cache, String error);
    }

    static final class Notice {
        final String orderId;
        final String status;
        final Timestamp at;
        Notice(String orderId, String status, Timestamp at) {
            this.orderId = orderId;
            this.status = status;
            this.at = at;
        }
        String id() { return orderId + "__" + status; }
        String title() {
            switch (status) {
                case "confirmed": return "Order confirmed";
                case "shipped": return "Order shipped";
                case "delivered": return "Order delivered";
                default: return "Order updated";
            }
        }
        String summary() {
            switch (status) {
                case "confirmed": return "Your order has been accepted and is being prepared.";
                case "shipped": return "Your order has been dispatched.";
                case "delivered": return "Your order arrived. You can now leave a review.";
                default: return "Your order status has changed.";
            }
        }
    }

    private final FirebaseFirestore db = FirebaseFirestore.getInstance();
    private ListenerRegistration ordersListener;
    private ListenerRegistration readsListener;
    private final Map<String, String> versions = new HashMap<>();
    private final Map<String, List<Notice>> noticesByOrder = new HashMap<>();
    private final Set<String> readIds = new HashSet<>();
    private final Set<String> writingIds = new HashSet<>();
    private Observer observer;
    private String uid;
    private String warning;
    private boolean cached;
    private boolean running;
    private int generation;

    void start(FirebaseUser user, Observer callback) {
        stop();
        if (user == null) return;
        running = true;
        generation++;
        final int current = generation;
        uid = user.getUid();
        observer = callback;
        warning = null;
        cached = false;
        emit();

        readsListener = db.collection("users").document(uid)
                .collection("notificationReads")
                .addSnapshotListener((snap, error) -> {
                    if (!isCurrent(current)) return;
                    if (error != null) {
                        warning = "Read status unavailable. Check Phase 3E Firestore rules.";
                        emit();
                        return;
                    }
                    if (snap == null) return;
                    readIds.clear();
                    for (DocumentSnapshot doc : snap.getDocuments()) readIds.add(doc.getId());
                    cached = cached || snap.getMetadata().isFromCache();
                    emit();
                });

        ordersListener = db.collection("orders")
                .whereEqualTo("userId", uid)
                .limit(100)
                .addSnapshotListener((snap, error) -> {
                    if (!isCurrent(current)) return;
                    if (error != null) {
                        warning = "Orders unavailable. Check your connection and Firestore rules.";
                        emit();
                        return;
                    }
                    if (snap == null) return;
                    cached = snap.getMetadata().isFromCache();
                    final Set<String> visible = new HashSet<>();
                    for (DocumentSnapshot doc : snap.getDocuments()) {
                        if (!uid.equals(doc.getString("userId"))) continue;
                        final String orderId = doc.getId();
                        visible.add(orderId);
                        final String status = doc.getString("status");
                        final Timestamp updated = doc.getTimestamp("updatedAt");
                        final String version = String.valueOf(status) + "/" +
                                (updated == null ? "?" : updated.getSeconds() + "." + updated.getNanoseconds());
                        if (!"confirmed".equals(status) && !"shipped".equals(status)
                                && !"delivered".equals(status) && !"cancelled".equals(status)) {
                            // Pending orders have no Phase 3C administrator history yet.
                            continue;
                        }
                        if (version.equals(versions.get(orderId))) continue;
                        versions.put(orderId, version);
                        db.collection("orders").document(orderId).collection("history")
                                .get()
                                .addOnSuccessListener(history -> {
                                    if (!isCurrent(current) || !version.equals(versions.get(orderId))) return;
                                    List<Notice> notices = new ArrayList<>();
                                    for (DocumentSnapshot event : history.getDocuments()) {
                                        String stage = event.getString("status");
                                        Timestamp at = event.getTimestamp("changedAt");
                                        if (at != null && event.getId().equals(stage)
                                                && ("confirmed".equals(stage)
                                                || "shipped".equals(stage)
                                                || "delivered".equals(stage))) {
                                            notices.add(new Notice(orderId, stage, at));
                                        }
                                    }
                                    noticesByOrder.put(orderId, notices);
                                    emit();
                                })
                                .addOnFailureListener(problem -> {
                                    if (!isCurrent(current) || !version.equals(versions.get(orderId))) return;
                                    // Permit a refresh if the same status is delivered again.
                                    versions.remove(orderId);
                                    warning = "Could not load order history. Check Phase 3C permissions.";
                                    emit();
                                });
                    }
                    versions.keySet().retainAll(visible);
                    noticesByOrder.keySet().retainAll(visible);
                    emit();
                });
    }

    Task<Void> markRead(Notice notice) {
        if (!running || uid == null || notice == null) {
            throw new IllegalStateException("Sign in and reopen Notifications.");
        }
        if (readIds.contains(notice.id()) || writingIds.contains(notice.id())) return null;
        writingIds.add(notice.id());
        Map<String, Object> data = new HashMap<>();
        data.put("orderId", notice.orderId);
        data.put("status", notice.status);
        data.put("readAt", FieldValue.serverTimestamp());
        final String id = notice.id();
        DocumentReference ref = db.collection("users").document(uid)
                .collection("notificationReads").document(id);
        Task<Void> task = ref.set(data);
        task.addOnSuccessListener(unused -> {
            writingIds.remove(id);
            readIds.add(id);
            emit();
        }).addOnFailureListener(error -> {
            writingIds.remove(id);
            warning = "Could not save read status. Check connection and Firestore rules.";
            emit();
        });
        return task;
    }

    private void emit() {
        if (!running || observer == null) return;
        List<Notice> all = new ArrayList<>();
        for (List<Notice> rows : noticesByOrder.values()) all.addAll(rows);
        Collections.sort(all, (a, b) -> b.at.compareTo(a.at));
        observer.onChanged(all, new HashSet<>(readIds), cached, warning);
    }

    private boolean isCurrent(int token) { return running && token == generation; }

    void stop() {
        running = false;
        generation++;
        if (ordersListener != null) { ordersListener.remove(); ordersListener = null; }
        if (readsListener != null) { readsListener.remove(); readsListener = null; }
        versions.clear();
        noticesByOrder.clear();
        readIds.clear();
        writingIds.clear();
        uid = null;
        observer = null;
        warning = null;
        cached = false;
    }
}
