package com.example.chachix;

import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.text.TextUtils;
import android.view.Gravity;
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
 * Compact, single-row real-time admin stock alert strip based on the existing products listener.
 */
public final class ChachixAdminLowStockAlerts {
    private static final int PLUM = Color.rgb(66, 30, 50);
    private static final int MUTED = Color.rgb(122, 98, 108);
    private static final int ROSE = Color.rgb(184, 50, 94);

    private final Admin_dashboard activity;
    private final Runnable openLowStock;
    private final Runnable openOutOfStock;
    private final TextView alertsTab;
    private final LinearLayout banner;
    private final TextView symbol;
    private final TextView summaryLine;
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
        banner.setGravity(Gravity.CENTER_VERTICAL);
        banner.setPadding(dp(12), dp(10), dp(12), dp(10));
        banner.setMinimumHeight(dp(46));
        banner.setClickable(true);
        banner.setFocusable(true);
        banner.setOnClickListener(view -> showAlerts());

        symbol = new TextView(activity);
        symbol.setText("!");
        symbol.setGravity(Gravity.CENTER);
        symbol.setTextSize(12);
        symbol.setTypeface(null, Typeface.BOLD);
        LinearLayout.LayoutParams symbolParams = new LinearLayout.LayoutParams(dp(24), dp(24));
        symbolParams.rightMargin = dp(10);
        banner.addView(symbol, symbolParams);

        summaryLine = new TextView(activity);
        summaryLine.setTextSize(12);
        summaryLine.setTextColor(PLUM);
        summaryLine.setMaxLines(2);
        summaryLine.setEllipsize(TextUtils.TruncateAt.END);
        banner.addView(summaryLine, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        review = new TextView(activity);
        review.setText("View ›");
        review.setTextSize(12);
        review.setTextColor(ROSE);
        review.setGravity(Gravity.CENTER);
        review.setTypeface(null, Typeface.BOLD);
        review.setPadding(dp(10), dp(4), dp(2), dp(4));
        banner.addView(review, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams bannerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bannerParams.bottomMargin = dp(10);
        scrollBody.addView(banner, 0, bannerParams);
        paint(0);
        refresh();
    }

    public void setVisible(boolean visible) {
        banner.setVisibility(visible ? View.VISIBLE : View.GONE);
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
            summaryLine.setText("Inventory alerts unavailable · Check connection");
            review.setText("Info ›");
            alertsTab.setText("Alerts");
            paint(1);
        } else if (!loaded) {
            summaryLine.setText("Checking live inventory levels…");
            review.setText("Info");
            alertsTab.setText("Alerts");
            paint(0);
        } else if (productCount == 0 || checkedCount == 0) {
            summaryLine.setText(productCount == 0
                    ? "No fragrances yet · Initialize catalog in Inventory"
                    : "Stock counts not available yet");
            review.setText("View ›");
            alertsTab.setText("Alerts");
            paint(0);
        } else if (total == 0) {
            summaryLine.setText("All perfume sizes are well stocked");
            review.setText("View ›");
            alertsTab.setText("Alerts");
            paint(2);
        } else {
            summaryLine.setText(total + (total == 1 ? " size needs attention · " : " sizes need attention · ")
                    + lowCount + " low, " + outCount + " out");
            review.setText("View ›");
            alertsTab.setText("Alerts (" + (total > 9 ? "9+" : String.valueOf(total)) + ")");
            paint(outCount > 0 ? 3 : 1);
        }
        banner.setContentDescription(summaryLine.getText() + ". Double tap to review stock alerts.");
        alertsTab.setContentDescription(total > 0 && loaded
                ? "Inventory alerts, " + total + " affected perfume sizes"
                : "Inventory alerts");
    }

    private void paint(int mode) {
        int background = Color.rgb(253, 241, 245);
        int stroke = Color.rgb(239, 207, 218);
        int accent = ROSE;
        int bubble = Color.rgb(249, 223, 232);
        if (mode == 0) {
            background = Color.rgb(250, 246, 247);
            stroke = Color.rgb(234, 222, 226);
            accent = MUTED;
            bubble = Color.rgb(240, 232, 235);
        } else if (mode == 2) {
            background = Color.rgb(238, 248, 242);
            stroke = Color.rgb(198, 228, 211);
            accent = Color.rgb(42, 122, 86);
            bubble = Color.rgb(216, 240, 226);
        } else if (mode == 3) {
            background = Color.rgb(254, 241, 243);
            stroke = Color.rgb(241, 203, 212);
            accent = Color.rgb(184, 50, 94);
            bubble = Color.rgb(252, 220, 228);
        }
        banner.setBackground(new RippleDrawable(
                ColorStateList.valueOf(0x229F254E), shape(background, stroke, 14), null));
        symbol.setBackground(shape(bubble, bubble, 50));
        symbol.setTextColor(accent);
        symbol.setText(mode == 2 ? "\u2713" : mode == 0 ? "…" : "!");
        review.setTextColor(accent);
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
