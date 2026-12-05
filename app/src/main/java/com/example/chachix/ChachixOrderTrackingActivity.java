package com.example.chachix;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * PHASE3C: Real-time read-only customer tracking and timestamped status history.
 * Does not alter checkout, customer cancellation, or stock/inventory logic.
 */
public final class ChachixOrderTrackingActivity extends AppCompatActivity {
    private static final int BG = Color.rgb(255, 247, 250);
    private static final int INK = Color.rgb(104, 36, 63);
    private static final int MUTED = Color.rgb(136, 108, 120);
    private static final int PINK = Color.rgb(211, 71, 118);
    private static final int LIGHT = Color.rgb(252, 230, 239);
    private static final int LINE = Color.rgb(237, 216, 225);

    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private ListenerRegistration orderListener;
    private ListenerRegistration historyListener;
    private DocumentSnapshot order;
    private final List<DocumentSnapshot> events = new ArrayList<>();
    private LinearLayout content;
    private TextView banner;
    private String orderId;
    private boolean orderCached;
    private boolean historyCached;
    private String historyError;

    public static Intent forOrder(android.content.Context context, String id) {
        Intent intent = new Intent(context, ChachixOrderTrackingActivity.class);
        intent.putExtra("phase3c_order_id", id);
        return intent;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        orderId = getIntent().getStringExtra("phase3c_order_id");
        createScreen();
        if (orderId == null || orderId.trim().isEmpty() || orderId.contains("/")) {
            showMessage("Invalid order reference.");
            return;
        }
        showMessage("Loading your order...");
    }

    private void createScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(15), dp(12), dp(15), dp(12));
        setContentView(root);
        final int left = root.getPaddingLeft(), top = root.getPaddingTop();
        final int right = root.getPaddingRight(), bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(left + bars.left, top + bars.top,
                    right + bars.right, bottom + bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(58)));
        TextView back = label("‹", 32, INK, true);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Back to My Orders");
        header.addView(back, new LinearLayout.LayoutParams(dp(48), dp(48)));
        back.setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        LinearLayout headings = new LinearLayout(this);
        headings.setOrientation(LinearLayout.VERTICAL);
        header.addView(headings);
        headings.addView(label("Track order", 23, INK, true));
        headings.addView(label("Chachix Scents · Cash on delivery", 12, MUTED, false));

        banner = label("", 12, MUTED, false);
        banner.setPadding(dp(8), dp(8), dp(8), dp(9));
        root.addView(banner);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(2), dp(7), dp(2), dp(32));
        scroll.addView(content);
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || !ChachixSession.isAllowed(this, user)) {
            startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
            finish();
            return;
        }
        if (orderId == null || orderId.trim().isEmpty() || orderId.contains("/")) return;
        final String uid = user.getUid();
        DocumentReference ref = db.collection("orders").document(orderId);
        orderListener = ref.addSnapshotListener((snap, error) -> {
            if (error != null) {
                showMessage("Can't load this order. Check your connection or Firestore Rules.");
                return;
            }
            if (snap == null || !snap.exists() || !uid.equals(snap.getString("userId"))) {
                order = null;
                showMessage("Order unavailable for this account.");
                return;
            }
            order = snap;
            orderCached = snap.getMetadata().isFromCache();
            render();
        });
        historyListener = ref.collection("history").addSnapshotListener((snap, error) -> {
            if (error != null) {
                historyError = "Status history is unavailable. Check Phase 3C Firestore permissions.";
                events.clear();
            } else if (snap != null) {
                historyError = null;
                events.clear();
                events.addAll(snap.getDocuments());
                historyCached = snap.getMetadata().isFromCache();
            }
            if (order != null) render();
        });
    }

    private void showMessage(String message) {
        if (content == null) return;
        content.removeAllViews();
        TextView text = label(message, 14, MUTED, false);
        text.setGravity(Gravity.CENTER);
        text.setPadding(dp(20), dp(55), dp(20), dp(55));
        content.addView(text);
        if (banner != null) banner.setText(" ");
    }

    private void render() {
        if (order == null || content == null) return;
        content.removeAllViews();
        banner.setText(orderCached || historyCached
                ? "Cached information — updates may be delayed"
                : "Live updates from Firebase");
        String status = order.getString("status");
        if (status == null) status = "unknown";

        LinearLayout overview = section();
        overview.addView(label("ORDER #" + order.getId().toUpperCase(Locale.ROOT), 12, MUTED, true));
        TextView statusHeading = label(statusLabel(status), 21, PINK, true);
        statusHeading.setPadding(0, dp(10), 0, dp(4));
        overview.addView(statusHeading);
        overview.addView(label("Total (COD): " + money(number(order.get("totalCents"))),
                17, INK, true));
        overview.addView(label("Placed: " + when(order.getTimestamp("createdAt")),
                12, MUTED, false));
        content.addView(overview);

        LinearLayout timeline = section();
        timeline.addView(sectionTitle("Order progress"));
        String[] states = "cancelled".equals(status)
                ? new String[]{"pending", "cancelled"}
                : new String[]{"pending", "confirmed", "shipped", "delivered"};
        for (int i = 0; i < states.length; i++) {
            String step = states[i];
            boolean reached = reached(status, step);
            Timestamp occurred = timestampOf(step);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.TOP);
            row.setPadding(0, dp(7), 0, dp(8));
            TextView icon = label(reached ? "●" : "○", 24, reached ? PINK : MUTED, true);
            icon.setGravity(Gravity.CENTER_HORIZONTAL);
            row.addView(icon, new LinearLayout.LayoutParams(dp(37), -2));
            LinearLayout detail = new LinearLayout(this);
            detail.setOrientation(LinearLayout.VERTICAL);
            row.addView(detail, new LinearLayout.LayoutParams(0, -2, 1));
            detail.addView(label(statusLabel(step), 15, reached ? INK : MUTED, reached));
            String description = occurred != null ? when(occurred)
                    : reached ? "Date not recorded" : "Not reached";
            detail.addView(label(description, 12, MUTED, false));
            timeline.addView(row);
        }
        content.addView(timeline);

        LinearLayout history = section();
        history.addView(sectionTitle("Status history"));
        history.addView(label("Recorded status changes are saved with Firebase server timestamps.",
                12, MUTED, false));
        Timestamp created = order.getTimestamp("createdAt");
        if (created != null) history.addView(historyRow("Order placed", created));
        List<DocumentSnapshot> sorted = new ArrayList<>(events);
        sorted.sort(Comparator.comparing(ChachixOrderTrackingActivity::eventTime,
                Comparator.nullsLast(Comparator.naturalOrder())));
        for (DocumentSnapshot doc : sorted) {
            String eventStatus = doc.getString("status");
            if (eventStatus == null) continue;
            history.addView(historyRow(statusLabel(eventStatus), doc.getTimestamp("changedAt")));
        }
        boolean recordedCurrent = "pending".equals(status);
        for (DocumentSnapshot doc : sorted) {
            if (status.equals(doc.getString("status"))) recordedCurrent = true;
        }
        if (!recordedCurrent) {
            history.addView(historyRow(statusLabel(status) + " (last known change)",
                    order.getTimestamp("updatedAt")));
            history.addView(label("Older steps may not have timestamps because they happened before Phase 3C.",
                    12, MUTED, false));
        } else if (sorted.isEmpty() && !"pending".equals(status)) {
            history.addView(label("No recorded status-change events for this older order.",
                    12, MUTED, false));
        }
        if (historyError != null) {
            history.addView(label(historyError, 12, PINK, false));
        }
        content.addView(history);

        LinearLayout details = section();
        details.addView(sectionTitle("Order information"));
        details.addView(line("Payment method", "Cash on delivery"));
        details.addView(line("Payment status", str(order.get("paymentStatus"))));
        details.addView(line("Recipient", str(order.get("recipient"))));
        details.addView(line("Delivery address", str(order.get("address"))));
        details.addView(label("Items", 14, INK, true));
        Object raw = order.get("items");
        if (raw instanceof List) {
            for (Object entry : (List<?>) raw) {
                if (!(entry instanceof Map)) continue;
                Map<?, ?> item = (Map<?, ?>) entry;
                details.addView(label("• " + str(item.get("name")) + " · "
                        + str(item.get("size")) + " × " + number(item.get("quantity")),
                        13, INK, false));
                details.addView(label("  " + money(number(item.get("lineTotalCents"))),
                        12, MUTED, false));
            }
        }
        View separator = new View(this);
        separator.setBackgroundColor(LINE);
        LinearLayout.LayoutParams divider = new LinearLayout.LayoutParams(-1, dp(1));
        divider.setMargins(0, dp(11), 0, dp(9));
        details.addView(separator, divider);
        details.addView(line("Subtotal", money(number(order.get("subtotalCents")))));
        details.addView(line("Discount", "−" + money(number(order.get("discountCents")))));
        details.addView(line("Shipping", money(number(order.get("shippingCents")))));
        details.addView(line("COD total", money(number(order.get("totalCents")))));
        details.addView(label("Cancellation, when available, remains in My Orders.",
                12, MUTED, false));
        content.addView(details);
    }

    private static Timestamp eventTime(DocumentSnapshot doc) {
        return doc.getTimestamp("changedAt");
    }

    private Timestamp timestampOf(String step) {
        if ("pending".equals(step)) return order == null ? null : order.getTimestamp("createdAt");
        for (DocumentSnapshot doc : events) {
            if (step.equals(doc.getString("status"))) return doc.getTimestamp("changedAt");
        }
        if (order != null && step.equals(order.getString("status"))) {
            return order.getTimestamp("updatedAt");
        }
        return null;
    }

    private static boolean reached(String current, String step) {
        if ("cancelled".equals(current)) return "pending".equals(step) || "cancelled".equals(step);
        if ("pending".equals(step)) return true;
        int currentIndex = index(current), stepIndex = index(step);
        return currentIndex >= 0 && stepIndex >= 0 && currentIndex >= stepIndex;
    }

    private static int index(String state) {
        switch (state) {
            case "pending": return 0;
            case "confirmed": return 1;
            case "shipped": return 2;
            case "delivered": return 3;
            default: return -1;
        }
    }

    private static String statusLabel(String status) {
        switch (status) {
            case "pending": return "Pending merchant confirmation";
            case "confirmed": return "Confirmed";
            case "shipped": return "Shipped";
            case "delivered": return "Delivered";
            case "cancelled": return "Cancelled";
            case "packing": return "Preparing shipment";
            case "out_for_delivery": return "Out for delivery";
            default: return "Status: " + status;
        }
    }

    private LinearLayout section() {
        LinearLayout card = new LinearLayout(this);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(16), dp(16), dp(17));
        card.setBackground(bg(Color.WHITE, 18, LINE));
        card.setElevation(dp(2));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.setMargins(0, dp(4), 0, dp(13));
        card.setLayoutParams(params);
        return card;
    }

    private TextView sectionTitle(String text) {
        TextView title = label(text, 17, INK, true);
        title.setPadding(0, 0, 0, dp(12));
        return title;
    }

    private TextView historyRow(String title, Timestamp stamp) {
        TextView row = label("• " + title + "\n  " + when(stamp), 13, INK, false);
        row.setPadding(0, dp(8), 0, dp(6));
        return row;
    }

    private LinearLayout line(String title, String value) {
        LinearLayout wrapper = new LinearLayout(this);
        wrapper.setOrientation(LinearLayout.VERTICAL);
        wrapper.setPadding(0, dp(6), 0, dp(6));
        wrapper.addView(label(title, 12, MUTED, false));
        wrapper.addView(label(value, 14, INK, false));
        return wrapper;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setLineSpacing(dp(2), 1f);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private GradientDrawable bg(int fill, int radius, int border) {
        GradientDrawable result = new GradientDrawable();
        result.setColor(fill);
        result.setCornerRadius(dp(radius));
        result.setStroke(dp(1), border);
        return result;
    }

    private int dp(float size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    private static String str(Object value) {
        return value == null ? "Not provided" : String.valueOf(value);
    }

    private static long number(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private static String money(long cents) {
        return String.format(Locale.US, "₱%,.2f", cents / 100.0);
    }

    private static String when(Timestamp time) {
        return time == null ? "Timestamp not recorded"
                : DateFormat.getDateTimeInstance(DateFormat.MEDIUM,
                DateFormat.SHORT).format(time.toDate());
    }

    @Override
    protected void onStop() {
        if (orderListener != null) { orderListener.remove(); orderListener = null; }
        if (historyListener != null) { historyListener.remove(); historyListener = null; }
        super.onStop();
    }
}
