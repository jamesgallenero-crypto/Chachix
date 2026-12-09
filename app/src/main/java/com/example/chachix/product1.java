package com.example.chachix;

import android.app.Dialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import java.util.Locale;

public class product1 extends AppCompatActivity {

    private int selectedSizeIndex = 0;
    private int selectedQuantity = ChachixProductQuantity.MIN_QUANTITY;

    private final String[] sizes = {
            "100ML", "50ML", "30ML", "10ML"
    };

    private final int[] prices = {
            399, 252, 200, 136
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_product1);
        ChachixPhase5CLiveUi.bindProduct(this, "richy");
        // PHASE3D: read-only live review badge in the existing photo card.
        ChachixPhase3DRatings.bindProduct(this, "richy");
        ChachixWishlist.bindFavorite(this, "richy");
        ChachixProductGallery.bind(this, "richy");

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        if (savedInstanceState != null) {
            selectedSizeIndex =
                    savedInstanceState.getInt("selected_size", 0);
        }

        if (selectedSizeIndex < 0
                || selectedSizeIndex >= sizes.length) {
            selectedSizeIndex = 0;
        }

        View main = findViewById(R.id.main);

        final int left = main.getPaddingLeft();
        final int top = main.getPaddingTop();
        final int right = main.getPaddingRight();
        final int bottom = main.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(main, (view, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars()
                            | WindowInsetsCompat.Type.displayCutout()
            );

            view.setPadding(
                    left + bars.left,
                    top + bars.top,
                    right + bars.right,
                    bottom + bars.bottom
            );

            return insets;
        });

        ViewCompat.requestApplyInsets(main);

        findViewById(R.id.detail_back).setOnClickListener(view ->
                getOnBackPressedDispatcher().onBackPressed()
        );

        findViewById(R.id.detail_buy_now).setOnClickListener(view ->
                showSizePopup(false)
        );

        findViewById(R.id.detail_add_to_cart).setOnClickListener(view ->
                showSizePopup(true)
        );
    }

    private void showSizePopup(boolean addToCartMode) {
        Dialog dialog = new Dialog(this, R.style.ChachixPopupPlainDialogTheme);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);

        dialog.setContentView(
                addToCartMode
                        ? R.layout.activity_product1_cart
                        : R.layout.activity_product1_buy
        );

        dialog.setCanceledOnTouchOutside(true);

        TextView priceView =
                dialog.findViewById(R.id.size_product_price);

        TextView selectedSizeView =
                dialog.findViewById(R.id.size_selected_label);

        TextView actionButton =
                dialog.findViewById(R.id.size_buy_now);

        TextView[] sizeButtons = {
                dialog.findViewById(R.id.size_100ml),
                dialog.findViewById(R.id.size_50ml),
                dialog.findViewById(R.id.size_30ml),
                dialog.findViewById(R.id.size_10ml)
        };

        final ChachixSizeStock.Binding[] stockHolder = new ChachixSizeStock.Binding[1];

        for (int i = 0; i < sizeButtons.length; i++) {
            final int index = i;

            sizeButtons[i].setOnClickListener(view -> {
                selectedSizeIndex = index;

                updateSizeSelection(
                        sizeButtons,
                        priceView,
                        selectedSizeView,
                        actionButton,
                        addToCartMode
                );
                if (stockHolder[0] != null) {
                    stockHolder[0].refresh();
                }
            });
        }

        selectedQuantity = ChachixProductQuantity.MIN_QUANTITY;
        ChachixProductQuantity.Controller quantityController = ChachixProductQuantity.bind(
                dialog.findViewById(R.id.popup_quantity_row),
                selectedQuantity,
                quantity -> {
                    selectedQuantity = quantity;
                    updateSizeSelection(
                            sizeButtons,
                            priceView,
                            selectedSizeView,
                            actionButton,
                            addToCartMode
                    );
                    if (stockHolder[0] != null) {
                        stockHolder[0].refresh();
                    }
                }
        );

        updateSizeSelection(
                sizeButtons,
                priceView,
                selectedSizeView,
                actionButton,
                addToCartMode
        );

        stockHolder[0] = ChachixSizeStock.attach(
                dialog,
                "richy",
                sizes,
                sizeButtons,
                selectedSizeView,
                actionButton,
                quantityController,
                addToCartMode,
                new ChachixSizeStock.SelectionState() {
                    @Override public int sizeIndex() { return selectedSizeIndex; }
                    @Override public int unitPrice() { return prices[selectedSizeIndex]; }
                    @Override public int quantity() { return selectedQuantity; }
                    @Override public void onQuantityClamped(int quantity) { selectedQuantity = quantity; }
                }
        );

        actionButton.setOnClickListener(view -> {
            if (stockHolder[0] != null && stockHolder[0].isSelectedSoldOut()) {
                return;
            }
            actionButton.setEnabled(false);

            if (addToCartMode) {
                addToCart();
                dialog.dismiss();

                Intent intent =
                        new Intent(product1.this, cart.class);

                intent.addFlags(
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                                | Intent.FLAG_ACTIVITY_SINGLE_TOP
                );

                startActivity(intent);

            } else {
                dialog.dismiss();
                openBuyNowCheckout();
            }
        });

        dialog.show();

        Window window = dialog.getWindow();

        if (window != null) {
            window.setBackgroundDrawable(
                    new ColorDrawable(Color.TRANSPARENT)
            );

            window.setLayout(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.WRAP_CONTENT
            );

            window.setGravity(Gravity.BOTTOM);
            window.addFlags(
                    WindowManager.LayoutParams.FLAG_DIM_BEHIND
            );

            WindowManager.LayoutParams params =
                    window.getAttributes();

            params.dimAmount = 0.45f;
            window.setAttributes(params);

            View content = window.getDecorView()
                    .findViewById(android.R.id.content);

            final int left = content.getPaddingLeft();
            final int top = content.getPaddingTop();
            final int right = content.getPaddingRight();
            final int bottom = content.getPaddingBottom();

            ViewCompat.setOnApplyWindowInsetsListener(
                    content,
                    (view, insets) -> {
                        Insets bars = insets.getInsets(
                                WindowInsetsCompat.Type.systemBars()
                                        | WindowInsetsCompat.Type.displayCutout()
                        );

                        view.setPadding(
                                left + bars.left,
                                top,
                                right + bars.right,
                                bottom + bars.bottom
                        );

                        return insets;
                    }
            );

            ViewCompat.requestApplyInsets(content);
        }
    }

    private void updateSizeSelection(
            TextView[] buttons,
            TextView priceView,
            TextView selectedSizeView,
            TextView actionButton,
            boolean addToCartMode
    ) {
        for (int i = 0; i < buttons.length; i++) {
            buttons[i].setSelected(i == selectedSizeIndex);
        }

        int price = prices[selectedSizeIndex];

        priceView.setText(
                String.format(Locale.US, "₱%d.00", price)
        );

        selectedSizeView.setText(
                ChachixProductQuantity.formatSelectedSummary(
                        sizes[selectedSizeIndex],
                        selectedQuantity
                )
        );

        if (addToCartMode) {
            actionButton.setText(
                    ChachixProductQuantity.formatAddToCartLabel(
                            price,
                            selectedQuantity
                    )
            );
        } else {
            actionButton.setText(
                    ChachixProductQuantity.formatBuyNowLabel(
                            price,
                            selectedQuantity
                    )
            );
        }
    }

    private void addToCart() {
        String size = sizes[selectedSizeIndex];
        ChachixProductQuantity.addToCart(
                this,
                "richy_" + size,
                "Richy Scent",
                "Richy",
                size,
                prices[selectedSizeIndex],
                selectedQuantity
        );
    }

    private void openBuyNowCheckout() {
        Intent intent =
                new Intent(product1.this, payment.class);

        intent.putExtra("buy_now", true);
        intent.putExtra(
                "buy_key",
                "richy_" + sizes[selectedSizeIndex]
        );
        intent.putExtra("buy_name", "Richy Scent");
        intent.putExtra("buy_size", sizes[selectedSizeIndex]);
        intent.putExtra("buy_price", prices[selectedSizeIndex]);
        intent.putExtra("buy_quantity", selectedQuantity);

        startActivity(intent);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("selected_size", selectedSizeIndex);
        super.onSaveInstanceState(outState);
    }
}