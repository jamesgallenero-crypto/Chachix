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

public class product2 extends AppCompatActivity {

    private int selectedSizeIndex = 0;
    private int selectedCartSizeIndex = 0;
    private int selectedQuantity = ChachixProductQuantity.MIN_QUANTITY;

    private final String[] sizes = {"100ML", "15ML", "30ML", "10ML"};
    private final int[] prices = {399, 252, 200, 136};
    private final String[] cartSizes = sizes.clone();
    private final int[] cartPrices = prices.clone();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        EdgeToEdge.enable(this);
        setContentView(R.layout.activity_product2);
        ChachixPhase5CLiveUi.bindProduct(this, "scentricity");
        // PHASE3D: read-only live review badge in the existing photo card.
        ChachixPhase3DRatings.bindProduct(this, "scentricity");
        ChachixWishlist.bindFavorite(this, "scentricity");
        ChachixProductGallery.bind(this, "scentricity");

        if (getSupportActionBar() != null) {
            getSupportActionBar().hide();
        }

        if (savedInstanceState != null) {
            selectedSizeIndex =
                    savedInstanceState.getInt("selected_size", 0);

            selectedCartSizeIndex =
                    savedInstanceState.getInt("selected_cart_size", 0);
        }

        if (selectedSizeIndex < 0
                || selectedSizeIndex >= sizes.length) {
            selectedSizeIndex = 0;
        }

        if (selectedCartSizeIndex < 0
                || selectedCartSizeIndex >= cartSizes.length) {
            selectedCartSizeIndex = 0;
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
                showSizeSelector()
        );

        findViewById(R.id.detail_add_to_cart).setOnClickListener(view ->
                showCartPopup()
        );
    }

    private void showSizeSelector() {
        Dialog dialog = new Dialog(this, R.style.ChachixPopupPlainDialogTheme);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.activity_product2_buy);
        dialog.setCanceledOnTouchOutside(true);

        TextView price =
                dialog.findViewById(R.id.size_product_price);

        TextView selectedLabel =
                dialog.findViewById(R.id.size_selected_label);

        TextView buyButton =
                dialog.findViewById(R.id.size_buy_now);

        TextView[] sizeButtons = {
                dialog.findViewById(R.id.size_100ml),
                dialog.findViewById(R.id.size_15ml),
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
                        price,
                        selectedLabel,
                        buyButton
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
                            price,
                            selectedLabel,
                            buyButton
                    );
                    if (stockHolder[0] != null) {
                        stockHolder[0].refresh();
                    }
                }
        );

        updateSizeSelection(
                sizeButtons,
                price,
                selectedLabel,
                buyButton
        );

        stockHolder[0] = ChachixSizeStock.attach(
                dialog,
                "scentricity",
                sizes,
                sizeButtons,
                selectedLabel,
                buyButton,
                quantityController,
                false,
                new ChachixSizeStock.SelectionState() {
                    @Override public int sizeIndex() { return selectedSizeIndex; }
                    @Override public int unitPrice() { return prices[selectedSizeIndex]; }
                    @Override public int quantity() { return selectedQuantity; }
                    @Override public void onQuantityClamped(int quantity) { selectedQuantity = quantity; }
                }
        );

        buyButton.setOnClickListener(view -> {
            if (stockHolder[0] != null && stockHolder[0].isSelectedSoldOut()) {
                return;
            }
            buyButton.setEnabled(false);
            dialog.dismiss();
            openPayment();
        });

        showBottomDialog(dialog);
    }

    private void openPayment() {
        Intent intent = new Intent(product2.this, payment.class);

        intent.putExtra("buy_now", true);
        intent.putExtra(
                "buy_key",
                "scentricity_" + sizes[selectedSizeIndex]
        );
        intent.putExtra("buy_name", "Scentricity");
        intent.putExtra("buy_size", sizes[selectedSizeIndex]);
        intent.putExtra("buy_price", prices[selectedSizeIndex]);
        intent.putExtra("buy_quantity", selectedQuantity);

        startActivity(intent);
    }

    private void showCartPopup() {
        Dialog dialog = new Dialog(this, R.style.ChachixPopupPlainDialogTheme);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.activity_product2_cart);
        dialog.setCanceledOnTouchOutside(true);

        TextView price =
                dialog.findViewById(R.id.cart_size_price);

        TextView selectedLabel =
                dialog.findViewById(R.id.cart_size_selected);

        TextView addButton =
                dialog.findViewById(R.id.product_cart_add);

        TextView[] sizeButtons = {
                dialog.findViewById(R.id.cart_size_100ml),
                dialog.findViewById(R.id.cart_size_15ml),
                dialog.findViewById(R.id.cart_size_30ml),
                dialog.findViewById(R.id.cart_size_10ml)
        };

        final ChachixSizeStock.Binding[] stockHolder = new ChachixSizeStock.Binding[1];

        for (int i = 0; i < sizeButtons.length; i++) {
            final int index = i;

            sizeButtons[i].setOnClickListener(view -> {
                selectedCartSizeIndex = index;

                updateCartSelection(
                        sizeButtons,
                        price,
                        selectedLabel,
                        addButton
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
                    updateCartSelection(
                            sizeButtons,
                            price,
                            selectedLabel,
                            addButton
                    );
                    if (stockHolder[0] != null) {
                        stockHolder[0].refresh();
                    }
                }
        );

        updateCartSelection(
                sizeButtons,
                price,
                selectedLabel,
                addButton
        );

        stockHolder[0] = ChachixSizeStock.attach(
                dialog,
                "scentricity",
                cartSizes,
                sizeButtons,
                selectedLabel,
                addButton,
                quantityController,
                true,
                new ChachixSizeStock.SelectionState() {
                    @Override public int sizeIndex() { return selectedCartSizeIndex; }
                    @Override public int unitPrice() { return cartPrices[selectedCartSizeIndex]; }
                    @Override public int quantity() { return selectedQuantity; }
                    @Override public void onQuantityClamped(int quantity) { selectedQuantity = quantity; }
                }
        );

        addButton.setOnClickListener(view -> {
            if (stockHolder[0] != null && stockHolder[0].isSelectedSoldOut()) {
                return;
            }
            addButton.setEnabled(false);
            addToCart();
            dialog.dismiss();
        });

        showBottomDialog(dialog);
    }

    private void updateSizeSelection(
            TextView[] sizeButtons,
            TextView price,
            TextView selectedLabel,
            TextView buyButton
    ) {
        for (int i = 0; i < sizeButtons.length; i++) {
            sizeButtons[i].setSelected(i == selectedSizeIndex);
        }

        int selectedPrice = prices[selectedSizeIndex];

        price.setText(
                String.format(Locale.US, "₱%d.00", selectedPrice)
        );

        selectedLabel.setText(
                ChachixProductQuantity.formatSelectedSummary(
                        sizes[selectedSizeIndex],
                        selectedQuantity
                )
        );

        buyButton.setText(
                ChachixProductQuantity.formatBuyNowLabel(
                        selectedPrice,
                        selectedQuantity
                )
        );
    }

    private void updateCartSelection(
            TextView[] sizeButtons,
            TextView price,
            TextView selectedLabel,
            TextView addButton
    ) {
        for (int i = 0; i < sizeButtons.length; i++) {
            sizeButtons[i].setSelected(i == selectedCartSizeIndex);
        }

        int selectedPrice = cartPrices[selectedCartSizeIndex];

        price.setText(
                String.format(
                        Locale.US,
                        "₱%d.00",
                        selectedPrice
                )
        );

        selectedLabel.setText(
                ChachixProductQuantity.formatSelectedSummary(
                        cartSizes[selectedCartSizeIndex],
                        selectedQuantity
                )
        );

        addButton.setText(
                ChachixProductQuantity.formatAddToCartLabel(
                        selectedPrice,
                        selectedQuantity
                )
        );
    }

    private void addToCart() {
        String size = cartSizes[selectedCartSizeIndex];
        int price = cartPrices[selectedCartSizeIndex];
        ChachixProductQuantity.addToCart(
                this,
                "scentricity_" + size,
                "Scentricity",
                "Scentricity",
                size,
                price,
                selectedQuantity
        );
    }

    private void showBottomDialog(Dialog dialog) {
        dialog.show();

        Window window = dialog.getWindow();

        if (window == null) {
            return;
        }

        window.setBackgroundDrawable(
                new ColorDrawable(Color.TRANSPARENT)
        );

        window.setLayout(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT
        );

        window.setGravity(Gravity.BOTTOM);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);

        WindowManager.LayoutParams params = window.getAttributes();
        params.dimAmount = 0.45f;
        window.setAttributes(params);

        View content = window.getDecorView()
                .findViewById(android.R.id.content);

        final int left = content.getPaddingLeft();
        final int top = content.getPaddingTop();
        final int right = content.getPaddingRight();
        final int bottom = content.getPaddingBottom();

        ViewCompat.setOnApplyWindowInsetsListener(content, (view, insets) -> {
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
        });

        ViewCompat.requestApplyInsets(content);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        outState.putInt("selected_size", selectedSizeIndex);
        outState.putInt("selected_cart_size", selectedCartSizeIndex);
        super.onSaveInstanceState(outState);
    }
}