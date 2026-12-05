package com.example.chachix;

import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.Locale;

/**
 * Phase 3D: read-only, lifecycle-aware real averages and verified review preview.
 * Reuses existing UI in catalog and product-detail layouts, no layout edits.
 */
public final class ChachixPhase3DRatings {
    private static final String[] IDS = {
            "scentricity", "richy", "luminous", "kelsey", "candice"
    };
    private static final int[] CARD_IDS = {
            R.id.scentricity_card, R.id.richy_card, R.id.luminous_card,
            R.id.kelsey_card, R.id.candice_card
    };

    private ChachixPhase3DRatings() { }

    public static void bindCatalog(AppCompatActivity activity) {
        for (int i = 0; i < IDS.length; i++) {
            View card = activity.findViewById(CARD_IDS[i]);
            if (card == null) continue;
            TextView rating = findCatalogRating(card);
            if (rating == null) continue;
            bind(activity, rating, IDS[i], false);
        }
    }

    public static void bindProduct(AppCompatActivity activity, String id) {
        TextView rating = activity.findViewById(R.id.detail_rating);
        if (rating == null) return;
        clearLegacyPreview(activity, "Loading verified reviews…");
        View seeMore = activity.findViewById(R.id.detail_see_reviews);
        if (seeMore != null) {
            seeMore.setOnClickListener(view -> activity.startActivity(
                    ChachixPhase3DReviews.forProduct(activity, id)));
        }
        bind(activity, rating, id, true);
    }

    private static void bind(AppCompatActivity activity, TextView rating,
                             String productId, boolean productDetail) {
        rating.setText("☆ Loading verified reviews…");
        rating.setContentDescription("Verified customer reviews for " + productName(productId));
        rating.setOnClickListener(view -> activity.startActivity(
                ChachixPhase3DReviews.forProduct(activity, productId)));

        final ListenerRegistration[] subscription = new ListenerRegistration[1];
        activity.getLifecycle().addObserver((LifecycleEventObserver) (owner, event) -> {
            if (event == Lifecycle.Event.ON_START) {
                if (subscription[0] != null) subscription[0].remove();
                subscription[0] = FirebaseFirestore.getInstance()
                        .collection("products").document(productId).collection("reviews")
                        .addSnapshotListener((snapshot, error) -> {
                            if (error != null || snapshot == null) {
                                rating.setText("☆ Ratings unavailable");
                                if (productDetail) clearLegacyPreview(activity,
                                        "Reviews unavailable. Check your connection.");
                                return;
                            }
                            int total = 0;
                            int count = 0;
                            DocumentSnapshot newest = null;
                            Timestamp newestDate = null;
                            for (QueryDocumentSnapshot doc : snapshot) {
                                Long value = doc.getLong("rating");
                                if (value == null || value < 1 || value > 5) continue;
                                total += value.intValue();
                                count++;
                                Timestamp date = doc.getTimestamp("createdAt");
                                if (newest == null || (date != null
                                        && (newestDate == null || date.compareTo(newestDate) > 0))) {
                                    newest = doc;
                                    newestDate = date;
                                }
                            }
                            String value = count == 0 ? "☆ No reviews yet"
                                    : String.format(Locale.US, "★ %.1f (%d review%s)",
                                            (double) total / count, count,
                                            count == 1 ? "" : "s");
                            if (snapshot.getMetadata().isFromCache()) value += " · Cached";
                            rating.setText(value);
                            if (productDetail) renderPreview(activity, count, newest);
                        });
            } else if (event == Lifecycle.Event.ON_STOP
                    || event == Lifecycle.Event.ON_DESTROY) {
                if (subscription[0] != null) {
                    subscription[0].remove();
                    subscription[0] = null;
                }
            }
        });
    }

    private static void clearLegacyPreview(AppCompatActivity activity, String message) {
        set(activity, R.id.detail_review_stars, "");
        set(activity, R.id.detail_reviewer_name, "No verified reviews yet");
        set(activity, R.id.detail_review_attributes, message);
        set(activity, R.id.detail_review_comment, "");
        TextView header = findReviewHeader(activity.findViewById(R.id.detail_reviews_header));
        if (header != null) header.setText("Verified customer reviews (0)");
        View avatar = activity.findViewById(R.id.detail_reviewer_avatar);
        if (avatar != null) avatar.setVisibility(View.GONE);
    }

    private static void renderPreview(AppCompatActivity activity,
                                      int count, DocumentSnapshot newest) {
        TextView header = findReviewHeader(activity.findViewById(R.id.detail_reviews_header));
        if (header != null) {
            header.setText("Verified customer reviews (" + count + ")");
        }
        if (count == 0 || newest == null) {
            clearLegacyPreview(activity, "Only customers with delivered orders can review.");
            return;
        }
        Long stars = newest.getLong("rating");
        String comment = newest.getString("review");
        int rating = stars == null ? 0 : stars.intValue();
        StringBuilder displayed = new StringBuilder();
        for (int i = 0; i < 5; i++) displayed.append(i < rating ? '★' : '☆');
        set(activity, R.id.detail_review_stars, displayed.toString());
        set(activity, R.id.detail_reviewer_name, "Verified customer");
        set(activity, R.id.detail_review_attributes,
                "Verified delivered purchase · " + rating + "/5 stars");
        set(activity, R.id.detail_review_comment,
                comment == null ? "" : comment);
        View avatar = activity.findViewById(R.id.detail_reviewer_avatar);
        if (avatar != null) avatar.setVisibility(View.VISIBLE);
    }

    private static void set(AppCompatActivity activity, int viewId, String value) {
        TextView label = activity.findViewById(viewId);
        if (label != null) label.setText(value);
    }

    private static TextView findReviewHeader(View view) {
        if (!(view instanceof ViewGroup)) return null;
        ViewGroup group = (ViewGroup) view;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof TextView) {
                TextView text = (TextView) child;
                if (text.getText().toString().startsWith("Customer reviews")
                        || text.getText().toString().startsWith("Verified customer reviews")) {
                    return text;
                }
            }
        }
        return null;
    }

    private static TextView findCatalogRating(View node) {
        if (node instanceof TextView) {
            TextView text = (TextView) node;
            String content = text.getText().toString();
            if (content.contains("★") || content.contains("5.2K sold")) return text;
        }
        if (node instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) node;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView label = findCatalogRating(group.getChildAt(i));
                if (label != null) return label;
            }
        }
        return null;
    }

    public static String productName(String id) {
        switch (id) {
            case "richy": return "Richy Scent";
            case "scentricity": return "Scentricity";
            case "luminous": return "Luminous";
            case "kelsey": return "Kelsey";
            case "candice": return "Candice";
            default: return "Perfume";
        }
    }
}
