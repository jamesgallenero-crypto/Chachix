package com.example.chachix;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.DefaultLifecycleObserver;
import androidx.lifecycle.LifecycleOwner;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Phase 3A: per-account Firestore favorites. No Cloud Functions or paid services. */
public final class ChachixWishlist {

    public static final String[] IDS = {
            "richy", "scentricity", "luminous", "kelsey", "candice"
    };
    private static final String[] NAMES = {
            "Richy Scent", "Scentricity", "Luminous", "Kelsey", "Candice"
    };
    private static final int[] IMAGES = {
            R.drawable.product2, R.drawable.product1, R.drawable.product3,
            R.drawable.product4, R.drawable.product5
    };
    private static final Class<?>[] SCREENS = {
            product1.class, product2.class, product3.class,
            product4.class, product5.class
    };

    private ChachixWishlist() { }

    public static int indexOf(String id) {
        if (id == null) return -1;
        for (int i = 0; i < IDS.length; i++) {
            if (IDS[i].equals(id)) return i;
        }
        return -1;
    }

    public static String name(String id) {
        int index = indexOf(id);
        return index < 0 ? "Unknown perfume" : NAMES[index];
    }

    public static int image(String id) {
        int index = indexOf(id);
        return index < 0 ? R.drawable.product1 : IMAGES[index];
    }

    public static void openProduct(AppCompatActivity activity, String id) {
        int index = indexOf(id);
        if (index < 0) return;
        activity.startActivity(new Intent(activity, SCREENS[index]));
    }

    static com.google.firebase.firestore.CollectionReference favorites(String uid) {
        return FirebaseFirestore.getInstance()
                .collection("users").document(uid).collection("wishlist");
    }

    static DocumentReference favorite(String uid, String id) {
        return favorites(uid).document(id);
    }

    public static void save(AppCompatActivity activity, String id, boolean shouldSave,
                            Runnable onFailureRecovery) {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || indexOf(id) < 0) {
            Toast.makeText(activity, "Please sign in first.", Toast.LENGTH_SHORT).show();
            if (onFailureRecovery != null) onFailureRecovery.run();
            return;
        }
        DocumentReference ref = favorite(user.getUid(), id);
        if (shouldSave) {
            Map<String, Object> data = new HashMap<>();
            data.put("productId", id);
            data.put("addedAt", FieldValue.serverTimestamp());
            ref.set(data).addOnFailureListener(activity, error -> {
                Toast.makeText(activity, "Could not save favorite: " + error.getMessage(),
                        Toast.LENGTH_LONG).show();
                if (onFailureRecovery != null) onFailureRecovery.run();
            });
        } else {
            ref.delete().addOnFailureListener(activity, error -> {
                Toast.makeText(activity, "Could not remove favorite: " + error.getMessage(),
                        Toast.LENGTH_LONG).show();
                if (onFailureRecovery != null) onFailureRecovery.run();
            });
        }
    }

    private static int dp(AppCompatActivity activity, int value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }

    private static GradientDrawable rounded(int color, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color);
        background.setCornerRadius(radius);
        return background;
    }

    /** Add a persistent heart in the top-right corner of an existing product photo. */
    public static void bindFavorite(AppCompatActivity activity, String id) {
        if (indexOf(id) < 0) return;
        RelativeLayout photo = activity.findViewById(R.id.detail_photo_card);
        if (photo == null) throw new IllegalStateException("Missing detail_photo_card");

        TextView heart = new TextView(activity);
        heart.setText("\u2661");
        heart.setTextSize(28);
        heart.setTextColor(Color.rgb(225, 49, 106));
        heart.setGravity(Gravity.CENTER);
        heart.setContentDescription("Save " + name(id) + " to wishlist");
        heart.setBackground(rounded(Color.WHITE, dp(activity, 50)));
        heart.setElevation(dp(activity, 5));
        heart.setEnabled(false);

        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                dp(activity, 48), dp(activity, 48));
        params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        params.addRule(RelativeLayout.ALIGN_PARENT_END);
        params.setMargins(0, dp(activity, 8), dp(activity, 8), 0);
        photo.addView(heart, params);

        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            private ListenerRegistration registration;
            private boolean saved;
            private boolean busy;

            @Override public void onStart(@NonNull LifecycleOwner owner) {
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                busy = false;
                heart.setEnabled(false);
                if (user == null) {
                    heart.setText("\u2661");
                    heart.setContentDescription("Log in to save favorites");
                    heart.setEnabled(true);
                    return;
                }
                registration = favorite(user.getUid(), id)
                        .addSnapshotListener((document, error) -> {
                            if (error != null) {
                                heart.setEnabled(false);
                                Toast.makeText(activity, "Wishlist unavailable. Check Firestore rules.",
                                        Toast.LENGTH_LONG).show();
                                return;
                            }
                            saved = document != null && document.exists();
                            heart.setText(saved ? "\u2665" : "\u2661");
                            heart.setContentDescription(saved
                                    ? "Remove " + name(id) + " from wishlist"
                                    : "Save " + name(id) + " to wishlist");
                            if (!busy) heart.setEnabled(true);
                        });
            }

            @Override public void onStop(@NonNull LifecycleOwner owner) {
                if (registration != null) {
                    registration.remove();
                    registration = null;
                }
                heart.setEnabled(false);
            }

            @Override public void onDestroy(@NonNull LifecycleOwner owner) {
                activity.getLifecycle().removeObserver(this);
            }

            {
                heart.setOnClickListener(view -> {
                    FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                    if (user == null) {
                        Toast.makeText(activity, "Please sign in to save perfumes.",
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    if (busy) return;
                    busy = true;
                    heart.setEnabled(false);
                    boolean newSaved = !saved;
                    DocumentReference ref = favorite(user.getUid(), id);
                    com.google.android.gms.tasks.Task<?> task;
                    if (newSaved) {
                        Map<String, Object> data = new HashMap<>();
                        data.put("productId", id);
                        data.put("addedAt", FieldValue.serverTimestamp());
                        task = ref.set(data);
                    } else {
                        task = ref.delete();
                    }
                    task.addOnCompleteListener(activity, result -> {
                        busy = false;
                        if (!result.isSuccessful()) {
                            Toast.makeText(activity, "Wishlist update failed. Check your connection and rules.",
                                    Toast.LENGTH_LONG).show();
                        } else {
                            saved = newSaved;
                            heart.setText(saved ? "\u2665" : "\u2661");
                            heart.setContentDescription(saved
                                    ? "Remove " + name(id) + " from wishlist"
                                    : "Save " + name(id) + " to wishlist");
                            Toast.makeText(activity,
                                    saved ? "Added to My Wishlist" : "Removed from My Wishlist",
                                    Toast.LENGTH_SHORT).show();
                        }
                        heart.setEnabled(true);
                    });
                });
            }
        });
    }

    /** Replace the four static Profile cards with the current user's actual favorites. */
    public static void bindProfilePreview(Profile activity) {
        final int[] cardIds = {R.id.wishlist_one, R.id.wishlist_two,
                R.id.wishlist_three, R.id.wishlist_four};
        final View[] cards = new View[cardIds.length];
        for (int i = 0; i < cards.length; i++) {
            cards[i] = activity.findViewById(cardIds[i]);
            if (cards[i] != null) cards[i].setVisibility(View.GONE);
        }
        android.widget.LinearLayout parent = activity.findViewById(R.id.wishlist_card);
        TextView empty = new TextView(activity);
        empty.setText("No saved perfumes yet. Open a perfume and tap the heart.");
        empty.setTextColor(Color.rgb(125, 115, 122));
        empty.setTextSize(12);
        empty.setPadding(dp(activity, 12), dp(activity, 8), dp(activity, 12), dp(activity, 12));
        parent.addView(empty);

        activity.getLifecycle().addObserver(new DefaultLifecycleObserver() {
            private ListenerRegistration registration;

            @Override public void onStart(@NonNull LifecycleOwner owner) {
                FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
                if (user == null) {
                    empty.setText("Log in to view your wishlist.");
                    return;
                }
                registration = favorites(user.getUid())
                        .addSnapshotListener((snapshot, error) -> {
                            if (error != null) {
                                empty.setVisibility(View.VISIBLE);
                                empty.setText("Could not load wishlist. Check Firebase permissions.");
                                for (View card : cards) if (card != null) card.setVisibility(View.GONE);
                                return;
                            }
                            Set<String> saved = new HashSet<>();
                            if (snapshot != null) {
                                for (com.google.firebase.firestore.DocumentSnapshot doc : snapshot) {
                                    if (indexOf(doc.getId()) >= 0) saved.add(doc.getId());
                                }
                            }
                            int count = 0;
                            for (String id : IDS) {
                                if (!saved.contains(id)) continue;
                                if (count >= cards.length) break;
                                View card = cards[count++];
                                if (card == null) continue;
                                card.setVisibility(View.VISIBLE);
                                TextView title = card.findViewById(R.id.product_name);
                                ImageView image = card.findViewById(R.id.product_image);
                                TextView price = card.findViewById(R.id.product_price);
                                View fakeSale = card.findViewById(R.id.product_live);
                                View fakeRating = card.findViewById(R.id.product_rating);
                                View remove = card.findViewById(R.id.product_favorite);
                                TextView select = card.findViewById(R.id.add_to_cart);
                                title.setText(name(id));
                                image.setImageResource(image(id));
                                price.setText("Choose size to see price");
                                fakeSale.setVisibility(View.GONE);
                                fakeRating.setVisibility(View.GONE);
                                select.setText("Choose size");
                                View.OnClickListener open = v -> openProduct(activity, id);
                                card.setOnClickListener(open);
                                title.setOnClickListener(open);
                                image.setOnClickListener(open);
                                select.setOnClickListener(open);
                                remove.setOnClickListener(view -> new AlertDialog.Builder(activity)
                                        .setTitle("Remove from wishlist?")
                                        .setMessage(name(id))
                                        .setNegativeButton("Keep", null)
                                        .setPositiveButton("Remove", (dialog, which) ->
                                                save(activity, id, false, null))
                                        .show());
                            }
                            for (int i = count; i < cards.length; i++) {
                                if (cards[i] != null) cards[i].setVisibility(View.GONE);
                            }
                            empty.setVisibility(count == 0 ? View.VISIBLE : View.GONE);
                            empty.setText("No saved perfumes yet. Open a perfume and tap the heart.");
                        });
            }

            @Override public void onStop(@NonNull LifecycleOwner owner) {
                if (registration != null) {
                    registration.remove();
                    registration = null;
                }
            }
            @Override public void onDestroy(@NonNull LifecycleOwner owner) {
                activity.getLifecycle().removeObserver(this);
            }
        });
    }
}
