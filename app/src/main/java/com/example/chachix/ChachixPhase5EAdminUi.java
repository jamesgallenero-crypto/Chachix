package com.example.chachix;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.core.widget.TextViewCompat;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.List;
import java.util.Locale;

/**
 * Redesigned Admin Console UI presentation layer (Orders & Inventory cards,
 * active filter chips, and active navigation bar highlighting).
 * Presentation only: never writes stock, orders, or payment data.
 */
public final class ChachixPhase5EAdminUi {
    private static final int PLUM = Color.rgb(66, 30, 50);
    private static final int MUTED = Color.rgb(133, 107, 119);
    private static final int ROSE = Color.rgb(184, 50, 94);
    private static final int NAV_INACTIVE = Color.rgb(139, 122, 131);

    private ChachixPhase5EAdminUi() { }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    private static TextView label(Activity activity, String text, float sp, int color, boolean bold) {
        TextView view = new TextView(activity);
        view.setText(text);
        view.setTextSize(sp);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private static void cardBase(Activity activity, LinearLayout card) {
        card.setBackgroundResource(R.drawable.admin_v2_card);
        card.setPadding(dp(activity, 15), dp(activity, 14), dp(activity, 15), dp(activity, 14));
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
        return "Chachix Perfume";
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
        if ("pending".equals(status)) return Color.rgb(152, 98, 22);
        if ("confirmed".equals(status) || "shipped".equals(status)) return Color.rgb(84, 77, 156);
        if ("delivered".equals(status)) return Color.rgb(37, 114, 78);
        if ("cancelled".equals(status)) return Color.rgb(164, 52, 82);
        return MUTED;
    }

    /** Builds a clean horizontal perfume inventory card matching the approved mockup. */
    public static LinearLayout buildInventoryCard(
            Activity activity,
            String productId,
            String displayName,
            String size,
            String priceText,
            long stock,
            Runnable onEditStock
    ) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.HORIZONTAL);
        card.setGravity(Gravity.CENTER_VERTICAL);
        cardBase(activity, card);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(activity, 12);
        card.setLayoutParams(cardLp);

        ImageView photo = new ImageView(activity);
        photo.setImageResource(imageFor(productId));
        photo.setBackgroundResource(R.drawable.p5e_photo);
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photo.setContentDescription(productLabel(productId) + " product photo");
        photo.setPadding(dp(activity, 8), dp(activity, 8), dp(activity, 8), dp(activity, 8));
        LinearLayout.LayoutParams imgLp = new LinearLayout.LayoutParams(dp(activity, 74), dp(activity, 84));
        imgLp.rightMargin = dp(activity, 14);
        card.addView(photo, imgLp);

        LinearLayout info = new LinearLayout(activity);
        info.setOrientation(LinearLayout.VERTICAL);
        card.addView(info, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        // Title + inline size badge
        LinearLayout titleRow = new LinearLayout(activity);
        titleRow.setOrientation(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        String name = (displayName == null || displayName.trim().isEmpty())
                ? productLabel(productId) : displayName.trim();
        titleRow.addView(label(activity, name, 15, PLUM, true));
        TextView sizePill = label(activity, size, 10, Color.rgb(124, 71, 92), true);
        sizePill.setBackgroundResource(R.drawable.admin_v2_size_pill);
        sizePill.setPadding(dp(activity, 8), dp(activity, 3), dp(activity, 8), dp(activity, 3));
        LinearLayout.LayoutParams sizeLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        sizeLp.leftMargin = dp(activity, 8);
        titleRow.addView(sizePill, sizeLp);
        info.addView(titleRow);

        // Price
        TextView price = label(activity, priceText, 13, PLUM, true);
        price.setPadding(0, dp(activity, 3), 0, dp(activity, 6));
        info.addView(price);

        // Stock pill
        String stockText = stock == 0
                ? "OUT OF STOCK · 0 left"
                : (stock <= 5 ? "LOW STOCK · " + stock + " left" : "IN STOCK · " + stock + " left");
        int bg = stock == 0
                ? R.drawable.p5e_chip_cancelled
                : (stock <= 5 ? R.drawable.p5e_chip_pending : R.drawable.p5e_chip_ok);
        int textColor = stock == 0
                ? orderChipText("cancelled")
                : (stock <= 5 ? orderChipText("pending") : orderChipText("delivered"));
        TextView pill = label(activity, stockText, 10, textColor, true);
        pill.setBackgroundResource(bg);
        pill.setPadding(dp(activity, 10), dp(activity, 4), dp(activity, 10), dp(activity, 4));
        info.addView(pill, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Clean rose text action ("Update Stock" / "Restock")
        TextView action = label(activity, stock == 0 ? "Restock" : "Update Stock", 13, ROSE, true);
        action.setPadding(0, dp(activity, 8), dp(activity, 12), dp(activity, 2));
        action.setClickable(true);
        action.setFocusable(true);
        action.setOnClickListener(v -> onEditStock.run());
        info.addView(action);

        card.setOnClickListener(v -> onEditStock.run());
        return card;
    }

    /** Builds a clean Order card with side-by-side action buttons matching the approved mockup. */
    public static LinearLayout buildOrderCard(
            Activity activity,
            String shortOrderId,
            String status,
            String recipient,
            String address,
            String totalMoney,
            String primaryLabel,
            Runnable primaryAction,
            String secondaryLabel,
            Runnable secondaryAction
    ) {
        LinearLayout card = new LinearLayout(activity);
        card.setOrientation(LinearLayout.VERTICAL);
        cardBase(activity, card);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.bottomMargin = dp(activity, 12);
        card.setLayoutParams(cardLp);

        // Header row: ORDER #ID + Status Pill
        LinearLayout top = new LinearLayout(activity);
        top.setOrientation(LinearLayout.HORIZONTAL);
        top.setGravity(Gravity.CENTER_VERTICAL);
        top.setPadding(0, 0, 0, dp(activity, 8));
        top.addView(
                label(activity, "ORDER #" + shortOrderId.toUpperCase(Locale.ROOT), 13, PLUM, true),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
        );
        TextView pill = label(activity, statusName(status), 10, orderChipText(status), true);
        pill.setBackgroundResource(orderChipBackground(status));
        pill.setGravity(Gravity.CENTER);
        pill.setPadding(dp(activity, 11), dp(activity, 5), dp(activity, 11), dp(activity, 5));
        top.addView(pill);
        card.addView(top);

        // Customer & Address
        TextView nameView = label(activity, recipient.isEmpty() ? "Customer" : recipient, 14, PLUM, false);
        card.addView(nameView);
        if (!address.isEmpty()) {
            TextView addrView = label(activity, address, 12, MUTED, false);
            addrView.setPadding(0, dp(activity, 2), 0, 0);
            card.addView(addrView);
        }

        // Bold Total · Cash on Delivery
        TextView totalView = label(activity, totalMoney + " · Cash on Delivery", 14, PLUM, true);
        totalView.setPadding(0, dp(activity, 8), 0, 0);
        card.addView(totalView);

        // Action row (side-by-side when 2 buttons, full-width when 1 button)
        if (primaryLabel != null && primaryAction != null) {
            LinearLayout buttons = new LinearLayout(activity);
            buttons.setOrientation(LinearLayout.HORIZONTAL);
            buttons.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            rowLp.topMargin = dp(activity, 12);
            card.addView(buttons, rowLp);

            Button primary = new Button(activity);
            primary.setText(primaryLabel);
            boolean primaryOutlined = "confirmed".equals(status) && secondaryLabel == null;
            styleButton(activity, primary, !primaryOutlined);
            primary.setOnClickListener(v -> primaryAction.run());

            if (secondaryLabel != null && secondaryAction != null) {
                LinearLayout.LayoutParams pLp = new LinearLayout.LayoutParams(0, dp(activity, 42), 1.45f);
                pLp.rightMargin = dp(activity, 8);
                buttons.addView(primary, pLp);

                Button secondary = new Button(activity);
                secondary.setText(secondaryLabel);
                styleButton(activity, secondary, false);
                secondary.setOnClickListener(v -> secondaryAction.run());
                buttons.addView(secondary, new LinearLayout.LayoutParams(0, dp(activity, 42), 1.0f));
            } else {
                buttons.addView(primary, new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 42)));
            }
        }
        return card;
    }

    private static void styleButton(Activity activity, Button button, boolean filledPrimary) {
        button.setAllCaps(false);
        button.setTextSize(12);
        button.setTypeface(null, Typeface.BOLD);
        button.setMinHeight(dp(activity, 42));
        button.setMinimumHeight(dp(activity, 42));
        button.setPadding(dp(activity, 10), 0, dp(activity, 10), 0);
        button.setBackgroundTintList(null);
        button.setBackgroundResource(filledPrimary
                ? R.drawable.admin_v2_btn_primary
                : R.drawable.admin_v2_btn_secondary);
        button.setTextColor(filledPrimary ? Color.WHITE : ROSE);
    }

    public static void styleFilterChips(View[] filters, boolean[] active) {
        for (int i = 0; i < filters.length; i++) {
            if (!(filters[i] instanceof TextView)) continue;
            TextView chip = (TextView) filters[i];
            boolean isOn = active[i];
            chip.setBackgroundResource(isOn
                    ? R.drawable.admin_v2_filter_active
                    : R.drawable.admin_v2_filter_idle);
            chip.setTextColor(isOn ? Color.WHITE : Color.rgb(94, 66, 80));
        }
    }

    public static void highlightNavigation(Activity activity, boolean inventoryMode) {
        int[] tabIds = {
                R.id.admin_nav_dashboard,
                R.id.admin_nav_inventory,
                R.id.admin_nav_analytics,
                R.id.admin_nav_alerts,
                R.id.admin_nav_profile
        };
        int activeId = inventoryMode ? R.id.admin_nav_inventory : R.id.admin_nav_dashboard;
        for (int id : tabIds) {
            View raw = activity.findViewById(id);
            if (!(raw instanceof TextView)) continue;
            TextView tab = (TextView) raw;
            boolean active = (id == activeId);
            int color = active ? ROSE : NAV_INACTIVE;
            tab.setTextColor(color);
            tab.setTypeface(null, active ? Typeface.BOLD : Typeface.NORMAL);
            TextViewCompat.setCompoundDrawableTintList(tab, ColorStateList.valueOf(color));
        }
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

    public static void updateCatalogSubtitle(Activity activity, int productCount, int variantCount) {
        TextView subtitle = activity.findViewById(R.id.admin_total_variants_subtitle);
        if (subtitle == null) return;
        subtitle.setText(productCount + (productCount == 1 ? " Fragrance · " : " Fragrances · ")
                + variantCount + (variantCount == 1 ? " size" : " sizes"));
    }

    // Kept for backwards compatibility with any caller referencing earlier helpers.
    public static void decorateInventory(Activity activity, LinearLayout card, String productId, long stock) {
        cardBase(activity, card);
    }

    public static void decorateOrder(Activity activity, LinearLayout card, String status) {
        cardBase(activity, card);
    }

    public static void styleAction(Activity activity, Button button, String actionText) {
        String lower = actionText == null ? "" : actionText.toLowerCase(Locale.ROOT);
        boolean destructive = lower.contains("cancel") || lower.contains("reject");
        styleButton(activity, button, !destructive);
    }

    private static void setCount(Activity activity, int id, int value) {
        TextView label = activity.findViewById(id);
        if (label != null) label.setText(String.valueOf(value));
    }
}
