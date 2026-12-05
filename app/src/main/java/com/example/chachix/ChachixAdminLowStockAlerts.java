package com.example.chachix;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Phase 5G: in-app, real-time admin alerts based on the EXISTING products listener.
 * No extra Firestore listener, push service, permissions, database writes or paid services.
 * Stock counts are per perfume size/variant, not per product.
 */
public final class ChachixAdminLowStockAlerts {
    private static final int PLUM = Color.rgb(71, 44, 59);
    private static final int MUTED = Color.rgb(116, 94, 104);
    private static final int ROSE = Color.rgb(170, 68, 106);

    private final Admin_dashboard activity;
    private final Runnable openLowStock;
    private final Runnable openOutOfStock;
    private final TextView alertsTab;
    private final LinearLayout banner;
    private final TextView symbol;
    private final TextView heading;
    private final TextView description;
    private final TextView review;
    private final int threshold;
    private final List<LowStockItem> issues = new ArrayList<>();
    private int lowCount;
    private int outCount;
    private int productCount;
    private int checkedCount;
    private boolean loaded;
    private boolean unavailable;

    public ChachixAdminLowStockAlerts(Admin_dashboard activity, ScrollView scroll,
                                     TextView alertsTab, int threshold,
                                     Runnable openLowStock, Runnable openOutOfStock) {
        this.activity = activity;
        this.alertsTab = alertsTab;
        this.threshold = threshold;
        this.openLowStock = openLowStock;
        this.openOutOfStock = openOutOfStock;

        View first = scroll.getChildAt(0);
        if (!(first instanceof LinearLayout)) {
            throw new IllegalStateException("Admin scroll body must be a LinearLayout");
        }
        LinearLayout scrollBody = (LinearLayout) first;
        banner = new LinearLayout(activity);
        banner.setOrientation(LinearLayout.HORIZONTAL);
        banner.setGravity(android.view.Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(14), dp(13), dp(14), dp(13));
        banner.setMinimumHeight(dp(76));
        banner.setClickable(true);
        banner.setFocusable(true);
        banner.setOnClickListener(view -> showAlerts());

        symbol = new TextView(activity);
        symbol.setText("!");
        symbol.setGravity(android.view.Gravity.CENTER);
        symbol.setTextSize(17);
        symbol.setTypeface(null, android.graphics.Typeface.BOLD);
        LinearLayout.LayoutParams symbolParams = new LinearLayout.LayoutParams(dp(36), dp(36));
        symbolParams.rightMargin = dp(12);
        banner.addView(symbol, symbolParams);

        LinearLayout textColumn = new LinearLayout(activity);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        textColumn.setGravity(android.view.Gravity.CENTER_VERTICAL);
        heading = new TextView(activity);
        heading.setTextSize(15);
        heading.setTextColor(PLUM);
        heading.setTypeface(null, android.graphics.Typeface.BOLD);
        textColumn.addView(heading);
        description = new TextView(activity);
        description.setTextSize(12);
        description.setTextColor(MUTED);
        description.setPadding(0, dp(3), 0, 0);
        textColumn.addView(description);
        banner.addView(textColumn, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        review = new TextView(activity);
        review.setText("VIEW");
        review.setTextSize(10);
        review.setTextColor(ROSE);
        review.setGravity(android.view.Gravity.CENTER);
        review.setTypeface(null, android.graphics.Typeface.BOLD);
        review.setPadding(dp(9), dp(8), dp(9), dp(8));
        LinearLayout.LayoutParams reviewParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        reviewParams.leftMargin = dp(6);
        banner.addView(review, reviewParams);

        LinearLayout.LayoutParams bannerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerParams.topMargin = dp(14);
        bannerParams.bottomMargin = dp(6);
        // Insert beneath the existing greeting and subtitle without moving their view IDs.
        scrollBody.addView(banner, Math.min(2, scrollBody.getChildCount()), bannerParams);
        paint(0);
        refresh();
    }

    public void onProducts(List<DocumentSnapshot> products) {
        loaded = true;
        unavailable = false;
        issues.clear();
        lowCount = 0;
        outCount = 0;
        productCount = products.size();
        checkedCount = 0;

        for (DocumentSnapshot doc : products) {
            Object rawVariants = doc.get("variants");
            if (!(rawVariants instanceof Map)) continue;
            String name = safe(doc.getString("name"));
            if (name.isEmpty()) name = doc.getId();
            for (Map.Entry<?, ?> variant : ((Map<?, ?>) rawVariants).entrySet()) {
                if (!(variant.getValue() instanceof Map)) continue;
                Object stockRaw = ((Map<?, ?>) variant.getValue()).get("stock");
                // Missing or malformed data is unknown, not falsely reported as 0.
                if (!(stockRaw instanceof Number)) continue;
                long stock = ((Number) stockRaw).longValue();
                checkedCount++;
                if (stock > threshold) continue;
                String size = safe(String.valueOf(variant.getKey()));
                issues.add(new LowStockItem(name, size, stock));
                if (stock <= 0) outCount++; else lowCount++;
            }
        }
        Collections.sort(issues, Comparator.comparingLong((LowStockItem item) -> item.stock)
                .thenComparing(item -> item.name).thenComparing(item -> item.size));
        refresh();
    }

    public void onInventoryError() {
        loaded = false;
        unavailable = true;
        issues.clear();
        lowCount = 0;
        outCount = 0;
        productCount = 0;
        checkedCount = 0;
        refresh();
    }

    private void refresh() {
        int total = lowCount + outCount;
        if (unavailable) {
            heading.setText("Inventory alerts unavailable");
            description.setText("Check your connection and Firestore permissions.");
            review.setText("INFO");
            alertsTab.setText("Alerts");
            paint(1);
        } else if (!loaded) {
            heading.setText("Checking inventory levels...");
            description.setText("Alerts will appear after inventory loads.");
            review.setText("INFO");
            alertsTab.setText("Alerts");
            paint(0);
        } else if (productCount == 0 || checkedCount == 0) {
            heading.setText(productCount == 0 ? "No perfumes in inventory" : "Stock data not available");
            description.setText(productCount == 0
                    ? "Initialize your perfume catalog to monitor stock."
                    : "No numeric stock values were found for the loaded variants.");
            review.setText("INFO");
            alertsTab.setText("Alerts");
            paint(0);
        } else if (total == 0) {
            heading.setText("Inventory looks healthy");
            description.setText("No perfume sizes at or below " + threshold + " units.");
            review.setText("VIEW");
            alertsTab.setText("Alerts");
            paint(2);
        } else {
            heading.setText(total + (total == 1 ? " size needs attention" : " sizes need attention"));
            description.setText(lowCount + " low stock  |  " + outCount + " out of stock");
            review.setText("VIEW");
            alertsTab.setText("Alerts " + (total > 9 ? "9+" : String.valueOf(total)));
            paint(outCount > 0 ? 3 : 1);
        }
        banner.setContentDescription(heading.getText() + ". " + description.getText()
                + ". Double tap to review stock alerts.");
        alertsTab.setContentDescription(total > 0 && loaded
                ? "Inventory alerts, " + total + " affected perfume sizes"
                : "Inventory alerts");
    }

    private void paint(int mode) {
        int background = Color.rgb(252, 241, 245);
        int stroke = Color.rgb(231, 197, 208);
        int accent = ROSE;
        int bubble = Color.rgb(246, 220, 231);
        if (mode == 0) {
            background = Color.rgb(250, 248, 246);
            stroke = Color.rgb(232, 223, 220);
            accent = MUTED;
            bubble = Color.rgb(240, 234, 232);
        } else if (mode == 2) {
            background = Color.rgb(236, 248, 242);
            stroke = Color.rgb(192, 223, 206);
            accent = Color.rgb(41, 116, 83);
            bubble = Color.rgb(215, 238, 225);
        } else if (mode == 3) {
            background = Color.rgb(254, 241, 240);
            stroke = Color.rgb(237, 194, 190);
            accent = Color.rgb(169, 52, 67);
            bubble = Color.rgb(251, 218, 218);
        }
        banner.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x228C506A), shape(background, stroke, 14), null));
        symbol.setBackground(shape(bubble, bubble, 50));
        symbol.setTextColor(accent);
        symbol.setText(mode == 2 ? "\u2713" : mode == 0 ? "..." : "!");
        review.setTextColor(accent);
        review.setBackground(shape(Color.WHITE, stroke, 50));
    }

    public void showAlerts() {
        if (!loaded) {
            new AlertDialog.Builder(activity)
                    .setTitle("Inventory alerts")
                    .setMessage(unavailable
                            ? "Inventory could not be loaded. Check your network and admin permissions."
                            : "Checking the inventory. Alerts will update automatically when data arrives.")
                    .setPositiveButton("Close", null).show();
            return;
        }
        if (productCount == 0 || checkedCount == 0) {
            new AlertDialog.Builder(activity)
                    .setTitle("No stock data yet")
                    .setMessage(productCount == 0
                            ? "The loaded inventory is empty. Initialize your perfume catalog first."
                            : "Loaded variants have no numeric stock values to check.")
                    .setPositiveButton("Close", null).show();
            return;
        }
        if (issues.isEmpty()) {
            new AlertDialog.Builder(activity)
                    .setTitle("Stock is healthy")
                    .setMessage("No low or out-of-stock sizes were found in the loaded inventory.")
                    .setPositiveButton("Close", null).show();
            return;
        }

        StringBuilder details = new StringBuilder();
        details.append(outCount).append(" out of stock, ")
                .append(lowCount).append(" low stock\n\n");
        int shown = Math.min(30, issues.size());
        for (int i = 0; i < shown; i++) {
            LowStockItem item = issues.get(i);
            details.append(item.stock <= 0 ? "OUT" : "LOW")
                    .append("  |  ").append(item.name).append(" / ")
                    .append(item.size).append("\n")
                    .append(item.stock <= 0 ? "0 available" : item.stock + " remaining")
                    .append("\n\n");
        }
        if (issues.size() > shown) {
            details.append("+ ").append(issues.size() - shown)
                    .append(" more sizes. Open inventory to review them.\n");
        }
        AlertDialog.Builder dialog = new AlertDialog.Builder(activity)
                .setTitle("Inventory stock alerts")
                .setMessage(details.toString())
                .setNegativeButton("Close", null);
        if (lowCount > 0) {
            dialog.setPositiveButton("View low stock", (d, which) -> openLowStock.run());
        }
        if (outCount > 0) {
            if (lowCount > 0) {
                dialog.setNeutralButton("View out of stock", (d, which) -> openOutOfStock.run());
            } else {
                dialog.setPositiveButton("View out of stock", (d, which) -> openOutOfStock.run());
            }
        }
        dialog.show();
    }

    private GradientDrawable shape(int fill, int stroke, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radiusDp));
        shape.setStroke(dp(1), stroke);
        return shape;
    }

    private int dp(int n) {
        return Math.round(n * activity.getResources().getDisplayMetrics().density);
    }

    private static String safe(String text) {
        return text == null ? "" : text.trim();
    }

    private static final class LowStockItem {
        final String name;
        final String size;
        final long stock;
        LowStockItem(String name, String size, long stock) {
            this.name = name;
            this.size = size;
            this.stock = stock;
        }
    }
}
