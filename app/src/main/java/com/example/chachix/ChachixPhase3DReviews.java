package com.example.chachix;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.Timestamp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Phase 3D / Spark-free verified-purchase reviews.
 * Only writes a review after the Firestore Rules validate a delivered order.
 * All existing COD/admin/wishlist/catalog code stays unchanged.
 */
public final class ChachixPhase3DReviews extends AppCompatActivity {
    private static final int BG = Color.rgb(255, 247, 250);
    private static final int INK = Color.rgb(106, 42, 70);
    private static final int MUTED = Color.rgb(139, 113, 124);
    private static final int PINK = Color.rgb(211, 71, 118);
    private static final int BORDER = Color.rgb(239, 216, 224);
    private static final String[] KEYS = {
            "richy", "scentricity", "luminous", "kelsey", "candice"
    };
    private static final Pattern VALID_ITEM_KEY = Pattern.compile(
            "^(richy|scentricity|luminous|kelsey|candice)_(100ML|50ML|30ML|15ML|10ML)$");

    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private ListenerRegistration subscription;
    private LinearLayout content;
    private TextView info;
    private String orderId;
    private String productId;
    private DocumentSnapshot currentOrder;
    private boolean saving;

    public static Intent forOrder(Context context, String orderId) {
        Intent intent = new Intent(context, ChachixPhase3DReviews.class);
        intent.putExtra("phase3d_order", orderId);
        return intent;
    }

    public static Intent forProduct(Context context, String productId) {
        Intent intent = new Intent(context, ChachixPhase3DReviews.class);
        intent.putExtra("phase3d_product", productId);
        return intent;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();
        orderId = getIntent().getStringExtra("phase3d_order");
        productId = getIntent().getStringExtra("phase3d_product");
        createScreen();
        showMessage("Loading…");
    }

    private void createScreen() {
        LinearLayout root = vertical();
        root.setBackgroundColor(BG);
        root.setPadding(dp(15), dp(10), dp(15), dp(12));
        setContentView(root);
        final int left = root.getPaddingLeft(), top = root.getPaddingTop();
        final int right = root.getPaddingRight(), bottom = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.ime());
            view.setPadding(left + bars.left, top + bars.top,
                    right + bars.right, bottom + Math.max(0, bars.bottom));
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(header, new LinearLayout.LayoutParams(-1, dp(55)));
        TextView back = label("‹", 30, INK, true);
        back.setGravity(Gravity.CENTER);
        back.setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        back.setContentDescription("Go back");
        header.addView(back, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = label("Chachix Reviews", 23, INK, true);
        header.addView(title);

        info = label("", 12, MUTED, false);
        info.setPadding(dp(5), dp(6), dp(5), dp(10));
        root.addView(info);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        content = vertical();
        content.setPadding(dp(2), dp(5), dp(2), dp(40));
        scroll.addView(content);
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null) {
            showMessage("Please sign in to view or submit reviews.");
            return;
        }
        if (subscription != null) subscription.remove();
        if (orderId != null && !orderId.isEmpty() && !orderId.contains("/")) {
            listenOrder(user);
        } else if (isProduct(productId)) {
            listenProduct();
        } else {
            showMessage("Invalid review link.");
        }
    }

    private void listenOrder(FirebaseUser user) {
        subscription = db.collection("orders").document(orderId)
                .addSnapshotListener((document, error) -> {
                    if (error != null) {
                        showMessage("Unable to load order. Check your connection.");
                        return;
                    }
                    if (document == null || !document.exists()
                            || !user.getUid().equals(document.getString("userId"))) {
                        showMessage("Order not found in your account.");
                        return;
                    }
                    currentOrder = document;
                    if (!saving) renderOrder(document);
                });
    }

    private void renderOrder(DocumentSnapshot order) {
        content.removeAllViews();
        String status = order.getString("status");
        if (!"delivered".equals(status)) {
            info.setText("Reviews unlock after delivery.");
            content.addView(label("This order is not Delivered yet.", 15, MUTED, false));
            return;
        }
        info.setText("Delivered order · Review only perfumes in this order");
        content.addView(label("Select a perfume to rate", 19, INK, true));
        content.addView(spacer(8));
        Object raw = order.get("items");
        if (!(raw instanceof List)) {
            content.addView(label("This order has no readable items.", 14, MUTED, false));
            return;
        }
        Set<String> found = new HashSet<>();
        int index = 0;
        for (Object item : (List<?>) raw) {
            if (!(item instanceof Map)) { index++; continue; }
            Map<?, ?> entry = (Map<?, ?>) item;
            String itemKey = String.valueOf(entry.get("key"));
            String id = productFromKey(itemKey);
            if (id == null || found.contains(id)) { index++; continue; }
            found.add(id);
            final int itemIndex = index;
            String size = String.valueOf(entry.get("size"));
            LinearLayout card = panel();
            card.addView(label(ChachixPhase3DRatings.productName(id), 17, INK, true));
            card.addView(label("Purchased size: " + size, 12, MUTED, false));
            TextView rate = action("★ Rate this perfume");
            card.addView(rate);
            rate.setOnClickListener(view -> openForm(id, itemIndex));
            content.addView(card);
            index++;
        }
        if (found.isEmpty()) {
            content.addView(label("No verifiable perfume item key was found in this order."
                    + " Older test orders may use an incompatible format.", 14, MUTED, false));
        }
    }

    private void openForm(String id, int itemIndex) {
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || currentOrder == null
                || !user.getUid().equals(currentOrder.getString("userId"))
                || !"delivered".equals(currentOrder.getString("status"))) {
            showMessage("This order is no longer available for review.");
            return;
        }
        DocumentReference ref = db.collection("products")
                .document(id).collection("reviews").document(orderId);
        info.setText("Checking whether this order was already reviewed…");
        ref.get().addOnSuccessListener(existing -> {
            if (existing.exists()) {
                renderOrder(currentOrder);
                Toast.makeText(this, "Already reviewed for this order.", Toast.LENGTH_LONG).show();
            } else {
                renderForm(id, itemIndex, ref);
            }
        }).addOnFailureListener(error -> {
            // Do not confuse an offline/cache error with an unreviewed order.
            info.setText("Review check failed. Reconnect and retry.");
        });
    }

    private void renderForm(String id, int itemIndex, DocumentReference target) {
        info.setText("Verified purchase review · " + ChachixPhase3DRatings.productName(id));
        content.removeAllViews();
        TextView heading = label("Rate " + ChachixPhase3DRatings.productName(id), 21, INK, true);
        content.addView(heading);
        content.addView(label("Choose 1–5 stars and write at least 10 characters.",
                13, MUTED, false));
        content.addView(spacer(16));

        LinearLayout starRow = new LinearLayout(this);
        starRow.setOrientation(LinearLayout.HORIZONTAL);
        starRow.setGravity(Gravity.CENTER);
        content.addView(starRow);
        final TextView[] starViews = new TextView[5];
        final int[] stars = {0};
        for (int i = 0; i < 5; i++) {
            final int selected = i + 1;
            TextView star = label("☆", 37, PINK, false);
            star.setGravity(Gravity.CENTER);
            star.setContentDescription(selected + " stars");
            starRow.addView(star, new LinearLayout.LayoutParams(0, dp(64), 1));
            starViews[i] = star;
            star.setOnClickListener(view -> {
                stars[0] = selected;
                for (int j = 0; j < 5; j++) {
                    starViews[j].setText(j < selected ? "★" : "☆");
                }
            });
        }

        EditText review = new EditText(this);
        review.setTextSize(15);
        review.setTextColor(INK);
        review.setHint("How was the scent, longevity, and overall experience?");
        review.setMinLines(4);
        review.setMaxLines(7);
        review.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        review.setGravity(Gravity.TOP | Gravity.START);
        review.setPadding(dp(13), dp(12), dp(13), dp(12));
        review.setBackground(round(Color.WHITE, 12));
        LinearLayout.LayoutParams reviewParams = new LinearLayout.LayoutParams(-1, -2);
        reviewParams.topMargin = dp(15);
        content.addView(review, reviewParams);

        TextView submit = action("Submit verified review");
        LinearLayout.LayoutParams submitParams = new LinearLayout.LayoutParams(-1, dp(50));
        submitParams.topMargin = dp(16);
        content.addView(submit, submitParams);

        TextView back = label("← Back to order", 14, MUTED, false);
        back.setPadding(dp(6), dp(18), dp(6), dp(18));
        back.setOnClickListener(view -> renderOrder(currentOrder));
        content.addView(back);

        submit.setOnClickListener(view -> {
            FirebaseUser user = auth.getCurrentUser();
            if (user == null || currentOrder == null || !"delivered".equals(currentOrder.getString("status"))) {
                Toast.makeText(this, "Order no longer eligible.", Toast.LENGTH_SHORT).show();
                return;
            }
            String comment = review.getText().toString().trim();
            if (stars[0] < 1 || comment.length() < 10 || comment.length() > 800) {
                Toast.makeText(this, "Select 1–5 stars and write 10–800 characters.",
                        Toast.LENGTH_LONG).show();
                return;
            }
            if (saving) return;
            saving = true;
            submit.setEnabled(false);
            submit.setText("Submitting…");
            Map<String, Object> record = new HashMap<>();
            record.put("productId", id);
            record.put("itemIndex", itemIndex);
            record.put("rating", stars[0]);
            record.put("review", comment);
            record.put("createdAt", FieldValue.serverTimestamp());
            target.set(record).addOnSuccessListener(unused -> {
                saving = false;
                Toast.makeText(this, "Review submitted!", Toast.LENGTH_SHORT).show();
                if (currentOrder != null) renderOrder(currentOrder);
            }).addOnFailureListener(error -> {
                saving = false;
                submit.setEnabled(true);
                submit.setText("Submit verified review");
                Toast.makeText(this, "Review not saved. Check delivery status, network,"
                        + " Firestore rules, or whether you already reviewed.",
                        Toast.LENGTH_LONG).show();
            });
        });
    }

    private void listenProduct() {
        info.setText("Real reviews from delivered orders");
        subscription = db.collection("products").document(productId)
                .collection("reviews")
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null || snapshot == null) {
                        showMessage("Unable to load reviews right now.");
                        return;
                    }
                    content.removeAllViews();
                    List<DocumentSnapshot> reviews = new ArrayList<>(snapshot.getDocuments());
                    Collections.sort(reviews, (a, b) -> {
                        Timestamp ta = a.getTimestamp("createdAt");
                        Timestamp tb = b.getTimestamp("createdAt");
                        if (ta == null && tb == null) return 0;
                        if (ta == null) return 1;
                        if (tb == null) return -1;
                        return tb.compareTo(ta);
                    });
                    int total = 0, count = 0;
                    for (DocumentSnapshot review : reviews) {
                        Long stars = review.getLong("rating");
                        if (stars == null || stars < 1 || stars > 5) continue;
                        total += stars;
                        count++;
                    }
                    String headline = count == 0 ? "No reviews yet" : String.format(Locale.US,
                            "★ %.1f / 5 · %d verified review%s",
                            (double) total / count, count, count == 1 ? "" : "s");
                    info.setText(ChachixPhase3DRatings.productName(productId)
                            + (snapshot.getMetadata().isFromCache() ? " · Cached data" : ""));
                    content.addView(label(headline, 19, INK, true));
                    content.addView(spacer(12));
                    for (DocumentSnapshot review : reviews) {
                        Long stars = review.getLong("rating");
                        String comment = review.getString("review");
                        if (stars == null || stars < 1 || stars > 5 || comment == null) continue;
                        LinearLayout card = panel();
                        card.addView(label(repeatStar(stars.intValue()), 22, PINK, true));
                        card.addView(label("Verified customer", 12, MUTED, true));
                        Timestamp date = review.getTimestamp("createdAt");
                        if (date != null) {
                            card.addView(label(DateFormat.getDateTimeInstance(DateFormat.MEDIUM,
                                    DateFormat.SHORT).format(date.toDate()), 12, MUTED, false));
                        }
                        TextView body = label(comment, 14, INK, false);
                        body.setPadding(0, dp(8), 0, dp(1));
                        card.addView(body);
                        content.addView(card);
                    }
                });
    }

    private String repeatStar(int count) {
        StringBuilder text = new StringBuilder();
        for (int i = 0; i < 5; i++) text.append(i < count ? "★" : "☆");
        return text.toString();
    }

    private static boolean isProduct(String id) {
        if (id == null) return false;
        for (String key : KEYS) if (key.equals(id)) return true;
        return false;
    }

    private static String productFromKey(String itemKey) {
        if (itemKey == null || !VALID_ITEM_KEY.matcher(itemKey).matches()) return null;
        for (String key : KEYS) {
            if (itemKey.startsWith(key + "_")) return key;
        }
        return null;
    }

    private LinearLayout vertical() {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        return result;
    }

    private LinearLayout panel() {
        LinearLayout card = vertical();
        card.setPadding(dp(16), dp(15), dp(16), dp(15));
        card.setBackground(round(Color.WHITE, 16));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-1, -2);
        params.bottomMargin = dp(12);
        card.setLayoutParams(params);
        return card;
    }

    private TextView action(String title) {
        TextView view = label(title, 15, Color.WHITE, true);
        view.setGravity(Gravity.CENTER);
        view.setBackground(round(PINK, 12));
        view.setMinHeight(dp(48));
        view.setPadding(dp(12), dp(9), dp(12), dp(9));
        return view;
    }

    private TextView label(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        view.setLineSpacing(dp(2), 1f);
        return view;
    }

    private GradientDrawable round(int color, int radius) {
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(color);
        bg.setCornerRadius(dp(radius));
        bg.setStroke(dp(1), BORDER);
        return bg;
    }

    private View spacer(int size) {
        View view = new View(this);
        view.setLayoutParams(new LinearLayout.LayoutParams(1, dp(size)));
        return view;
    }

    private void showMessage(String message) {
        info.setText(message);
        content.removeAllViews();
        content.addView(label(message, 14, MUTED, false));
    }

    private int dp(float dp) {
        return Math.round(dp * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onStop() {
        if (subscription != null) {
            subscription.remove();
            subscription = null;
        }
        super.onStop();
    }
}
