package com.example.chachix;

import android.Manifest;
import android.app.Activity;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.net.Uri;
import android.os.Build;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * PHASE5H_PHONE_NOTIFICATIONS: local Android notifications, no push backend.
 * Works only when the Dashboard/Admin real-time Firestore listeners are running.
 * No remote notification writes, stock updates, new dependencies, or payments.
 */
final class ChachixPhase5HLocalNotifications {
    private static final String PREF_NAME = "chachix_phase5h_local_notifications";
    private static final String STOCK_CHANNEL = "chachix_admin_stock_ring_v2";
    private static final String ORDER_CHANNEL = "chachix_customer_orders_5h";
    private static final int PERMISSION_REQUEST_CODE = 5108;
    private static final int STOCK_NOTIFICATION_ID = 51081;
    private static final int ORDER_NOTIFICATION_ID = 51082;
    private static final long MAX_ORDER_AGE_MS = 48L * 60L * 60L * 1000L;

    private ChachixPhase5HLocalNotifications() { }

    static void requestIfNeeded(Activity activity) {
        ensureChannels(activity);
        if (Build.VERSION.SDK_INT < 33) return;
        if (activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) return;
        SharedPreferences prefs = prefs(activity);
        if (prefs.getBoolean("permission_requested", false)) return;
        // One Android system prompt on first authenticated Dashboard/Admin entry.
        // If declined, the user can enable notifications later in Android Settings.
        prefs.edit().putBoolean("permission_requested", true).apply();
        activity.requestPermissions(
                new String[]{Manifest.permission.POST_NOTIFICATIONS}, PERMISSION_REQUEST_CODE);
    }

    /** Use the already loaded live products snapshot. Cached data never triggers phone alerts. */
    static void onAdminProducts(Activity activity, List<DocumentSnapshot> products,
                                boolean fromCache) {
        if (fromCache || products == null) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String prefKey = "stock_active_" + user.getUid();
        SharedPreferences prefs = prefs(activity);
        Set<String> previous = new HashSet<>(prefs.getStringSet(prefKey,
                Collections.<String>emptySet()));
        Set<String> current = new HashSet<>();
        List<String> triggeredItems = new ArrayList<>();
        int newLow = 0;
        int newOut = 0;
        String firstItem = null;
        for (DocumentSnapshot product : products) {
            Object variantsRaw = product.get("variants");
            if (!(variantsRaw instanceof Map)) continue;
            String productName = product.getString("name");
            if (productName == null || productName.trim().isEmpty()) productName = product.getId();
            for (Map.Entry<?, ?> variant : ((Map<?, ?>) variantsRaw).entrySet()) {
                if (!(variant.getValue() instanceof Map)) continue;
                Object value = ((Map<?, ?>) variant.getValue()).get("stock");
                // Missing or malformed counts are UNKNOWN, never assumed out of stock.
                if (!(value instanceof Number)) continue;
                long stock = ((Number) value).longValue();
                int level = ChachixPhase5HPolicy.stockLevel(stock);
                if (level == 0) continue;
                String size = String.valueOf(variant.getKey());
                String fingerprint = product.getId() + "/" + size + "/" + level;
                current.add(fingerprint);
                if (previous.contains(fingerprint)) continue;
                if (level == 2) newOut++; else newLow++;
                triggeredItems.add(ChachixLowStockRing.formatAlertItem(productName, size, stock));
                if (firstItem == null) firstItem = productName + " / " + size;
            }
        }
        if (newLow + newOut == 0) {
            // Clearing resolved variants makes future threshold crossings notify again.
            prefs.edit().putStringSet(prefKey, current).apply();
            return;
        }
        String title = newOut > 0 ? "Chachix: out-of-stock alert" : "Chachix: low-stock alert";
        String body = newOut + " out of stock, " + newLow + " low stock. "
                + (firstItem == null ? "Open inventory to review." : "Check " + firstItem + ".");
        String ringMessage = ChachixLowStockRing.buildAlertMessage(triggeredItems, newOut, newLow);
        ChachixLowStockRing.trigger(activity, title, ringMessage);
        if (canPost(activity)) {
            Intent destination = new Intent(activity, Admin_dashboard.class);
            destination.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            post(activity, STOCK_CHANNEL, "phase5h_stock_" + user.getUid(),
                    STOCK_NOTIFICATION_ID, title, body, destination);
        }
        prefs.edit().putStringSet(prefKey, current).apply();
    }

    /** Uses Phase 3E's authenticated, verified Phase 3C order history feed. */
    static void onCustomerNotices(Activity activity, List<ChachixPhase3EFeed.Notice> notices,
                                  Set<String> readIds, boolean fromCache, String error) {
        if (fromCache || error != null || notices == null || !canPost(activity)) return;
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) return;
        String prefKey = "customer_seen_" + user.getUid();
        SharedPreferences prefs = prefs(activity);
        LinkedHashSet<String> seen = new LinkedHashSet<>(prefs.getStringSet(prefKey,
                Collections.<String>emptySet()));
        long now = System.currentTimeMillis();
        List<ChachixPhase3EFeed.Notice> fresh = new ArrayList<>();
        for (ChachixPhase3EFeed.Notice notice : notices) {
            if (notice == null || notice.at == null) continue;
            long eventMs = notice.at.toDate().getTime();
            if (!ChachixPhase5HPolicy.isRecent(eventMs, now, MAX_ORDER_AGE_MS)) continue;
            if (readIds != null && readIds.contains(notice.id())) {
                seen.add(notice.id());
                continue;
            }
            if (!seen.contains(notice.id())) fresh.add(notice);
        }
        if (fresh.isEmpty()) {
            trimAndStore(prefs, prefKey, seen);
            return;
        }
        // The Phase 3E feed sorts newest first. Coalesce simultaneous updates to one banner.
        ChachixPhase3EFeed.Notice newest = fresh.get(0);
        String body = newest.summary();
        if (fresh.size() > 1) body += " (" + fresh.size() + " recent updates)";
        Intent destination = new Intent(activity, ChachixPhase3ENotificationsActivity.class);
        destination.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (post(activity, ORDER_CHANNEL, "phase5h_orders_" + user.getUid(),
                ORDER_NOTIFICATION_ID, newest.title(), body, destination)) {
            for (ChachixPhase3EFeed.Notice notice : fresh) seen.add(notice.id());
            trimAndStore(prefs, prefKey, seen);
        }
    }

    private static void trimAndStore(SharedPreferences prefs, String key, Set<String> ids) {
        // Bounded preference size, avoids retaining unlimited historical order IDs.
        List<String> items = new ArrayList<>(ids);
        if (items.size() > 300) items = items.subList(items.size() - 300, items.size());
        prefs.edit().putStringSet(key, new HashSet<>(items)).apply();
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }

    private static boolean canPost(Context context) {
        return Build.VERSION.SDK_INT < 33 ||
                context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                        == PackageManager.PERMISSION_GRANTED;
    }

    private static void ensureChannels(Context context) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager manager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;
        NotificationChannel stock = new NotificationChannel(STOCK_CHANNEL,
                "Admin inventory ring alerts", NotificationManager.IMPORTANCE_HIGH);
        stock.setDescription("Rings when a Chachix perfume size reaches 5 or fewer units");
        stock.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        stock.enableVibration(true);
        Uri ringtoneUri = ChachixLowStockRing.resolveRingtoneUri();
        if (ringtoneUri != null) {
            stock.setSound(ringtoneUri, new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build());
        }
        manager.createNotificationChannel(stock);
        NotificationChannel orders = new NotificationChannel(ORDER_CHANNEL,
                "Customer order updates", NotificationManager.IMPORTANCE_DEFAULT);
        orders.setDescription("Confirmed, shipped and delivered order updates");
        orders.setLockscreenVisibility(Notification.VISIBILITY_PRIVATE);
        manager.createNotificationChannel(orders);
    }

    private static boolean post(Context context, String channel, String tag, int id,
                                String title, String body, Intent destination) {
        if (!canPost(context)) return false;
        ensureChannels(context);
        NotificationManager manager = (NotificationManager)
                context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return false;
        int flags = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        PendingIntent action = PendingIntent.getActivity(context,
                id, destination, flags);
        Notification notification = new Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_bell)
                .setColor(Color.rgb(178, 69, 108))
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new Notification.BigTextStyle().bigText(body))
                .setContentIntent(action)
                .setAutoCancel(true)
                .setCategory(Notification.CATEGORY_STATUS)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .build();
        try {
            manager.notify(tag, id, notification);
            return true;
        } catch (SecurityException denied) {
            return false;
        }
    }
}
