package com.example.chachix;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.List;
import java.util.Locale;

/**
 * Phase 5E: presentation only. Never writes stock, orders, or payment data.
 * Existing Admin_dashboard Java retains its Firebase listeners and button callbacks.
 */
public final class ChachixPhase5EAdminUi {
    private static final int PLUM = Color.rgb(70, 39, 56);
    private static final int MUTED = Color.rgb(133, 102, 116);
    private static final int ROSE = Color.rgb(171, 59, 96);

    private ChachixPhase5EAdminUi() { }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static TextView label(Activity activity, String text, float sp, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, android.graphics.Typeface.BOLD);
        return view;
    }

    private static void cardBase(Activity activity, LinearLayout card) {
        card.setBackgroundResource(R.drawable.p5e_card);
        card.setPadding(dp(activity, 16), dp(activity, 15), dp(activity, 16), dp(activity, 16));
        card.setElevation(dp(activity, 2));
    }

    private static int imageFor(String productId) {
        if ("scentricity".equals(productId)) return R.drawable.product1;
        if ("richy".equals(productId)) return R.drawable.product2;
        if ("luminous".equals(productId)) return R.drawable.product3;
        if ("kelsey".equals(productId)) return R.drawable.product4;
        if ("candice".equals(productId)) return R.drawable.product5;
        return R.drawable.product1;
    }

    private static String productLabel(String productId) {
        if ("richy".equals(productId)) return "Richy Scent";
        if ("scentricity".equals(productId)) return "Scentricity";
        if ("luminous".equals(productId)) return "Luminous";
        if ("kelsey".equals(productId)) return "Kelsey";
        if ("candice".equals(productId)) return "Candice";
        return "Chachix perfume";
    }

    private static String statusName(String status) {
        if ("pending".equals(status)) return "PENDING";
        if ("confirmed".equals(status)) return "CONFIRMED";
        if ("shipped".equals(status)) return "SHIPPED";
        if ("delivered".equals(status)) return "DELIVERED";
        if ("cancelled".equals(status)) return "CANCELLED";
        return "ORDER";
    }

    private static int orderChipBackground(String status) {
        if ("pending".equals(status)) return R.drawable.p5e_chip_pending;
        if ("confirmed".equals(status) || "shipped".equals(status)) return R.drawable.p5e_chip_progress;
        if ("delivered".equals(status)) return R.drawable.p5e_chip_ok;
        if ("cancelled".equals(status)) return R.drawable.p5e_chip_cancelled;
        return R.drawable.p5e_chip_neutral;
    }

    private static int orderChipText(String status) {
        if ("pending".equals(status)) return Color.rgb(158, 106, 34);
        if ("confirmed".equals(status) || "shipped".equals(status)) return Color.rgb(85, 79, 153);
        if ("delivered".equals(status)) return Color.rgb(42, 113, 80);
        if ("cancelled".equals(status)) return Color.rgb(154, 65, 83);
        return MUTED;
    }

    public static void decorateInventory(Activity activity, LinearLayout card, String productId, long stock) {
        cardBase(activity, card);
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, 0, 0, dp(activity, 12));

        ImageView photo = new ImageView(activity);
        photo.setImageResource(imageFor(productId));
        photo.setBackgroundResource(R.drawable.p5e_photo);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photo.setContentDescription(productLabel(productId) + " product photo");
        photo.setPadding(dp(activity, 7), dp(activity, 7), dp(activity, 7), dp(activity, 7));
        LinearLayout.LayoutParams imageParams = new LinearLayout.LayoutParams(dp(activity, 70), dp(activity, 82));
        imageParams.rightMargin = dp(activity, 13);
        row.addView(photo, imageParams);

        LinearLayout titleArea = new LinearLayout(activity);
        titleArea.setOrientation(LinearLayout.VERTICAL);
        titleArea.setGravity(Gravity.CENTER_VERTICAL);
        row.addView(titleArea, new LinearLayout.LayoutParams(0, dp(activity, 82), 1f));
        titleArea.addView(label(activity, "CHACHIX ORIGINAL", 10, ROSE, true));
        TextView name = label(activity, productLabel(productId), 17, PLUM, true);
        name.setPadding(0, dp(activity, 5), 0, dp(activity, 6));
        titleArea.addView(name);
        String stockText = stock == 0 ? "OUT OF STOCK" : (stock <= 5 ? "LOW STOCK" : "AVAILABLE");
        int bg = stock == 0 ? R.drawable.p5e_chip_cancelled : (stock <= 5 ? R.drawable.p5e_chip_pending : R.drawable.p5e_chip_ok);
        int textColor = stock == 0 ? orderChipText("cancelled") : (stock <= 5 ? orderChipText("pending") : orderChipText("delivered"));
        TextView pill = label(activity, stockText, 10, textColor, true);
        pill.setBackgroundResource(bg);
        pill.setPadding(dp(activity, 10), dp(activity, 5), dp(activity, 10), dp(activity, 5));
        titleArea.addView(pill, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT));
        card.addView(row, 0);
    }

    public static void decorateOrder(Activity activity, LinearLayout card, String status) {
        cardBase(activity, card);
        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, 0, 0, dp(activity, 12));
        ImageView receipt = new ImageView(activity);
        receipt.setImageResource(R.drawable.ic_receipt);
        receipt.setColorFilter(ROSE);
        receipt.setContentDescription("Order details");
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(dp(activity, 20), dp(activity, 20));
        iconParams.rightMargin = dp(activity, 8);
        top.addView(receipt, iconParams);
        top.addView(label(activity, "CASH ON DELIVERY", 11, MUTED, true), new LinearLayout.LayoutParams(0,
                LinearLayout.LayoutParams.WRAP_CONTENT, 1f));
        TextView pill = label(activity, statusName(status), 10, orderChipText(status), true);
        pill.setBackgroundResource(orderChipBackground(status));
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(activity, 12), dp(activity, 7), dp(activity, 12), dp(activity, 7));
        top.addView(pill);
        card.addView(top, 0);
    }

    public static void styleAction(Activity activity, Button button, String actionText) {
        String lower = actionText == null ? "" : actionText.toLowerCase(Locale.ROOT);
        boolean destructive = lower.contains("cancel") || lower.contains("reject");
        button.setAllCaps(false);
        button.setTextSize(13);
        button.setMinHeight(dp(activity, 48));
        button.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 8));
        button.setBackgroundTintList((ColorStateList) null);
        button.setBackgroundResource(destructive ? R.drawable.p5e_action_secondary : R.drawable.p5e_action_primary);
        button.setTextColor(destructive ? ROSE : Color.WHITE);
    }

    public static void updateOrderSummary(Activity activity, List<DocumentSnapshot> orders, boolean inventoryMode) {
        View section = activity.findViewById(R.id.p5e_order_overview);
        if (section == null) return;
        section.setVisibility(inventoryMode ? View.GONE : View.VISIBLE);
        if (inventoryMode) return;
        int pending = 0;
        int active = 0;
        int delivered = 0;
        for (DocumentSnapshot order : orders) {
            String state = order.getString("status");
            if ("pending".equals(state)) pending++;
            else if ("confirmed".equals(state) || "shipped".equals(state)) active++;
            else if ("delivered".equals(state)) delivered++;
        }
        setCount(activity, R.id.p5e_orders_pending, pending);
        setCount(activity, R.id.p5e_orders_active, active);
        setCount(activity, R.id.p5e_orders_delivered, delivered);
    }

    private static void setCount(Activity activity, int id, int value) {
        TextView label = activity.findViewById(id);
        if (label != null) label.setText(String.valueOf(value));
    }
}
