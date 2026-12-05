package com.example.chachix;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.RelativeLayout;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.Map;
import java.util.Locale;

/**
 * Phase 5C: presentation only. Reads live product variants and verified review counts.
 * It does not change product, stock, cart, order, or checkout operations.
 * Every subscription is automatically removed when its Activity stops.
 */
public final class ChachixPhase5CLiveUi {
    private ChachixPhase5CLiveUi() {}

    private static final String[] HOME_IDS = { "scentricity", "richy", "luminous" };
    private static final int[] HOME_CARDS = {
            R.id.product_sentricity, R.id.product_richy, R.id.product_luminous };
    // The original Home layout spells Scentricity without its second 'c'.
    private static final int[] HOME_PRICES = {
            R.id.sentricity_price, R.id.richy_price, R.id.luminous_price };

    public static void bindHome(AppCompatActivity activity) {
        View action = activity.findViewById(R.id.phase5c_hero_action);
        if (action != null) {
            action.setOnClickListener(view -> activity.startActivity(
                    new Intent(activity, activity_perfumes.class)));
        }

        final TextView[] prices = new TextView[3];
        final TextView[] availability = new TextView[3];
        final TextView[] ratings = new TextView[3];
        for (int i = 0; i < 3; i++) {
            View card = activity.findViewById(HOME_CARDS[i]);
            TextView price = activity.findViewById(HOME_PRICES[i]);
            if (!(card instanceof RelativeLayout) || price == null) {
                throw new IllegalStateException("Phase 5C expected original Home cards and price labels");
            }
            RelativeLayout parent = (RelativeLayout) card;
            prices[i] = price;
            price.setText("Checking price…");
            price.setTextSize(13);
            availability[i] = makeBadge(activity, parent);
            ratings[i] = makeRating(activity, parent);
        }

        final ListenerRegistration[] productListener = new ListenerRegistration[1];
        final ListenerRegistration[] reviewListeners = new ListenerRegistration[3];
        activity.getLifecycle().addObserver((LifecycleEventObserver) (owner, event) -> {
            if (event == Lifecycle.Event.ON_START) {
                remove(productListener);
                for (int i = 0; i < reviewListeners.length; i++) {
                    if (reviewListeners[i] != null) {
                        reviewListeners[i].remove();
                        reviewListeners[i] = null;
                    }
                }
                productListener[0] = FirebaseFirestore.getInstance()
                        .collection("products")
                        .addSnapshotListener((snapshot, error) -> {
                            if (error != null || snapshot == null) {
                                for (int i = 0; i < prices.length; i++) {
                                    prices[i].setText("Price unavailable");
                                    availability[i].setText("CHECK CONNECTION");
                                }
                                return;
                            }
                            for (int i = 0; i < HOME_IDS.length; i++) {
                                ProductState state = stateOf(snapshot.getDocuments(), HOME_IDS[i]);
                                showState(prices[i], availability[i], state);
                            }
                        });
                for (int i = 0; i < 3; i++) {
                    final int index = i;
                    ratings[index].setText("☆ Loading reviews");
                    reviewListeners[index] = FirebaseFirestore.getInstance()
                            .collection("products").document(HOME_IDS[i])
                            .collection("reviews")
                            .addSnapshotListener((snapshot, error) -> {
                                if (error != null || snapshot == null) {
                                    ratings[index].setText("☆ Reviews unavailable");
                                    return;
                                }
                                int count = 0;
                                int total = 0;
                                for (QueryDocumentSnapshot doc : snapshot) {
                                    Long score = doc.getLong("rating");
                                    if (score == null || score < 1 || score > 5) continue;
                                    count++;
                                    total += score.intValue();
                                }
                                ratings[index].setText(count == 0 ? "☆ No reviews yet"
                                        : String.format(Locale.US, "★ %.1f (%d)",
                                        (double) total / count, count));
                            });
                }
            } else if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                remove(productListener);
                for (int i = 0; i < reviewListeners.length; i++) {
                    if (reviewListeners[i] != null) {
                        reviewListeners[i].remove();
                        reviewListeners[i] = null;
                    }
                }
            }
        });
    }

    public static void bindProduct(AppCompatActivity activity, String productId) {
        final TextView price = activity.findViewById(R.id.detail_price);
        final TextView stock = activity.findViewById(R.id.phase5c_detail_stock);
        if (price == null || stock == null) {
            throw new IllegalStateException("Phase 5C product detail labels missing");
        }
        price.setText("Checking…");
        stock.setText("Checking live availability…");
        final ListenerRegistration[] listener = new ListenerRegistration[1];
        activity.getLifecycle().addObserver((LifecycleEventObserver) (owner, event) -> {
            if (event == Lifecycle.Event.ON_START) {
                remove(listener);
                listener[0] = FirebaseFirestore.getInstance().collection("products")
                        .document(productId).addSnapshotListener((document, error) -> {
                            if (error != null || document == null) {
                                price.setText("Price unavailable");
                                stock.setText("Stock unavailable · Check connection");
                                return;
                            }
                            ProductState state = parse(document);
                            if (!state.available) {
                                price.setText(state.hasPrice ? money(state.cheapest) : "Unavailable");
                                stock.setText("Currently sold out");
                                stock.setTextColor(Color.parseColor("#A23A5B"));
                            } else {
                                price.setText("From " + money(state.cheapestAvailable));
                                stock.setText("● In stock · Choose your preferred size");
                                stock.setTextColor(Color.parseColor("#357454"));
                            }
                        });
            } else if (event == Lifecycle.Event.ON_STOP || event == Lifecycle.Event.ON_DESTROY) {
                remove(listener);
            }
        });
    }

    private static TextView makeBadge(AppCompatActivity activity, RelativeLayout parent) {
        TextView view = new TextView(activity);
        view.setText("CHECKING STOCK");
        view.setTextSize(9);
        view.setTypeface(null, Typeface.BOLD);
        view.setTextColor(Color.parseColor("#47634F"));
        view.setGravity(Gravity.CENTER);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.parseColor("#F4FBF5"));
        bg.setCornerRadius(dp(activity, 10));
        bg.setStroke(dp(activity, 1), Color.parseColor("#DDECE1"));
        view.setBackground(bg);
        RelativeLayout.LayoutParams p = new RelativeLayout.LayoutParams(-2, dp(activity, 25));
        p.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        p.addRule(RelativeLayout.ALIGN_PARENT_START);
        p.setMargins(dp(activity, 3), dp(activity, 4), dp(activity, 2), 0);
        view.setPadding(dp(activity, 7), 0, dp(activity, 7), 0);
        parent.addView(view, p);
        return view;
    }

    private static TextView makeRating(AppCompatActivity activity, RelativeLayout parent) {
        TextView view = new TextView(activity);
        view.setText("☆ Loading reviews");
        view.setTextSize(11);
        view.setTextColor(Color.parseColor("#A27A43"));
        RelativeLayout.LayoutParams p = new RelativeLayout.LayoutParams(-1, -2);
        p.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
        p.bottomMargin = dp(activity, 33);
        p.leftMargin = dp(activity, 2);
        parent.addView(view, p);
        return view;
    }

    private static void showState(TextView price, TextView badge, ProductState state) {
        if (!state.hasPrice) {
            price.setText("Unavailable");
            badge.setText("NOT AVAILABLE");
        } else if (!state.available) {
            price.setText(money(state.cheapest));
            badge.setText("SOLD OUT");
        } else {
            price.setText("From " + money(state.cheapestAvailable));
            badge.setText("IN STOCK");
        }
        badge.setTextColor(Color.parseColor(state.available ? "#47634F" : "#A23A5B"));
    }

    private static ProductState stateOf(java.util.List<DocumentSnapshot> docs, String productId) {
        for (DocumentSnapshot doc : docs) {
            if (productId.equals(doc.getId())) return parse(doc);
        }
        return new ProductState();
    }

    private static ProductState parse(DocumentSnapshot document) {
        ProductState state = new ProductState();
        if (!document.exists() || !Boolean.TRUE.equals(document.getBoolean("active"))) return state;
        Object variantsRaw = document.get("variants");
        if (!(variantsRaw instanceof Map)) return state;
        for (Object raw : ((Map<?, ?>) variantsRaw).values()) {
            if (!(raw instanceof Map)) continue;
            Object cents = ((Map<?, ?>) raw).get("priceCents");
            Object stock = ((Map<?, ?>) raw).get("stock");
            if (!(cents instanceof Number) || !(stock instanceof Number)) continue;
            long p = ((Number) cents).longValue();
            long s = ((Number) stock).longValue();
            if (p < 0 || s < 0) continue;
            state.hasPrice = true;
            state.cheapest = Math.min(state.cheapest, p);
            if (s > 0) {
                state.available = true;
                state.cheapestAvailable = Math.min(state.cheapestAvailable, p);
            }
        }
        return state;
    }

    private static String money(long cents) {
        if (cents == Long.MAX_VALUE) return "Price unavailable";
        return cents % 100 == 0 ? String.format(Locale.US, "₱%,d", cents / 100)
                : String.format(Locale.US, "₱%,.2f", cents / 100.0);
    }

    private static void remove(ListenerRegistration[] slot) {
        if (slot[0] != null) {
            slot[0].remove();
            slot[0] = null;
        }
    }

    private static int dp(AppCompatActivity activity, float value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static final class ProductState {
        boolean hasPrice;
        boolean available;
        long cheapest = Long.MAX_VALUE;
        long cheapestAvailable = Long.MAX_VALUE;
    }
}
