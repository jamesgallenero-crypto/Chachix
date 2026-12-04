package com.example.chachix;

import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.QuerySnapshot;

import java.util.HashSet;
import java.util.Set;

/** Phase 3A: real, account-specific wishlist; no hard-coded placeholder cards. */
public class wishlist_product extends AppCompatActivity {
    private LinearLayout products;
    private TextView summary;
    private ListenerRegistration listener;

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private GradientDrawable background(int color, int radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        return g;
    }

    private TextView text(String label, int size, boolean bold, int color) {
        TextView v = new TextView(this);
        v.setText(label);
        v.setTextSize(size);
        v.setTextColor(color);
        if (bold) v.setTypeface(null, Typeface.BOLD);
        return v;
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (getSupportActionBar() != null) getSupportActionBar().hide();

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(255, 248, 251));
        root.setFitsSystemWindows(true);
        root.setPadding(dp(16), dp(16), dp(16), 0);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setOrientation(LinearLayout.HORIZONTAL);

        TextView back = text("\u2039  Back", 17, true, Color.rgb(205, 61, 109));
        back.setGravity(Gravity.CENTER_VERTICAL);
        back.setMinimumHeight(dp(48));
        back.setOnClickListener(v -> getOnBackPressedDispatcher().onBackPressed());
        header.addView(back);

        TextView title = text("My Wishlist", 24, true, Color.rgb(54, 35, 44));
        LinearLayout.LayoutParams heading = new LinearLayout.LayoutParams(0, dp(48), 1f);
        title.setGravity(Gravity.CENTER);
        header.addView(title, heading);
        TextView spacer = text("", 17, false, Color.BLACK);
        header.addView(spacer, new LinearLayout.LayoutParams(dp(54), dp(48)));
        root.addView(header);

        summary = text("Loading saved perfumes...", 13, false, Color.rgb(123, 110, 118));
        summary.setGravity(Gravity.CENTER);
        summary.setPadding(0, dp(8), 0, dp(18));
        root.addView(summary);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        products = new LinearLayout(this);
        products.setOrientation(LinearLayout.VERTICAL);
        products.setPadding(0, 0, 0, dp(30));
        scroll.addView(products);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1f));

        setContentView(root);
    }

    @Override protected void onStart() {
        super.onStart();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            summary.setText("Please log in to view saved perfumes.");
            products.removeAllViews();
            return;
        }
        listener = ChachixWishlist.favorites(user.getUid())
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        products.removeAllViews();
                        summary.setText("Wishlist unavailable. Check your internet and Firestore rules.");
                        return;
                    }
                    showFavorites(snapshot);
                });
    }

    private void showFavorites(QuerySnapshot snapshot) {
        Set<String> ids = new HashSet<>();
        if (snapshot != null) {
            snapshot.getDocuments().forEach(document -> {
                if (ChachixWishlist.indexOf(document.getId()) >= 0) ids.add(document.getId());
            });
        }
        products.removeAllViews();
        if (ids.isEmpty()) {
            summary.setText("0 saved perfumes");
            TextView empty = text("No favorites yet. Open the perfume catalog and tap the heart on a product.",
                    15, false, Color.rgb(125, 108, 118));
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(16), dp(60), dp(16), dp(30));
            products.addView(empty);
            return;
        }
        summary.setText(ids.size() + (ids.size() == 1 ? " saved perfume" : " saved perfumes"));
        for (String id : ChachixWishlist.IDS) {
            if (ids.contains(id)) addProductCard(id);
        }
    }

    private void addProductCard(String id) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(10), dp(10), dp(10), dp(10));
        row.setBackground(background(Color.WHITE, 14));
        row.setElevation(dp(2));
        LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, dp(116));
        rowParams.setMargins(dp(3), dp(4), dp(3), dp(12));
        products.addView(row, rowParams);

        ImageView photo = new ImageView(this);
        photo.setImageResource(ChachixWishlist.image(id));
        photo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        photo.setBackground(background(Color.rgb(255, 241, 246), 12));
        row.addView(photo, new LinearLayout.LayoutParams(dp(92), dp(92)));
        photo.setOnClickListener(v -> ChachixWishlist.openProduct(this, id));

        LinearLayout details = new LinearLayout(this);
        details.setPadding(dp(12), 0, 0, 0);
        details.setOrientation(LinearLayout.VERTICAL);
        row.addView(details, new LinearLayout.LayoutParams(0, -2, 1f));

        TextView title = text(ChachixWishlist.name(id), 16, true, Color.rgb(53, 35, 42));
        details.addView(title);
        title.setOnClickListener(v -> ChachixWishlist.openProduct(this, id));

        TextView hint = text("Select a size to view current price", 11, false,
                Color.rgb(120, 106, 111));
        hint.setPadding(0, dp(4), 0, dp(6));
        details.addView(hint);

        TextView open = text("View perfume  \u2192", 13, true, Color.rgb(215, 63, 111));
        open.setPadding(0, dp(4), 0, dp(4));
        details.addView(open);
        open.setOnClickListener(v -> ChachixWishlist.openProduct(this, id));

        TextView remove = text("\u2665", 27, true, Color.rgb(214, 56, 106));
        remove.setGravity(Gravity.CENTER);
        remove.setContentDescription("Remove " + ChachixWishlist.name(id) + " from wishlist");
        row.addView(remove, new LinearLayout.LayoutParams(dp(48), dp(50)));
        remove.setOnClickListener(view -> new AlertDialog.Builder(this)
                .setTitle("Remove from wishlist?")
                .setMessage(ChachixWishlist.name(id))
                .setNegativeButton("Keep", null)
                .setPositiveButton("Remove", (dialog, which) ->
                        ChachixWishlist.save(this, id, false, null))
                .show());
    }

    @Override protected void onStop() {
        if (listener != null) {
            listener.remove();
            listener = null;
        }
        super.onStop();
    }
}
