package com.example.chachix;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.Space;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.Lifecycle;
import androidx.lifecycle.LifecycleEventObserver;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;
import com.google.firebase.firestore.QueryDocumentSnapshot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Phase 3B: client-side filtering of five existing catalog cards. Reads only products;
 * never changes checkout, inventory, orders, user profiles, or wishlist records.
 */
public final class ChachixCatalogPhase3B {
    private static final String[] IDS = {
            "scentricity", "richy", "luminous", "kelsey", "candice"
    };
    private static final String[] NAMES = {
            "Scentricity", "Richy Scent", "Luminous", "Kelsey", "Candice"
    };
    private static final int[] CARD_IDS = {
            R.id.scentricity_card, R.id.richy_card, R.id.luminous_card,
            R.id.kelsey_card, R.id.candice_card
    };
    private static final int[] PRICE_IDS = {
            R.id.scentricity_price, R.id.richy_price, R.id.luminous_price,
            R.id.kelsey_price, R.id.candice_price
    };
    private static final int[] STATUS_IDS = {
            R.id.scentricity_offer, R.id.richy_offer, R.id.luminous_offer,
            R.id.kelsey_offer, R.id.candice_offer
    };
    private static final String[] SIZE_LABELS = {
            "All sizes", "100ML", "50ML", "30ML", "15ML", "10ML"
    };
    private static final String[] PRICE_LABELS = {
            "Any price", "Up to ₱150", "Up to ₱250", "Up to ₱300", "Up to ₱400", "Over ₱300"
    };
    private static final String[] SORT_LABELS = {
            "Featured", "Name: A to Z", "Price: low to high", "Price: high to low"
    };

    private final AppCompatActivity activity;
    private final EditText search;
    private final LinearLayout cardDeck;
    private final View[] cards = new View[IDS.length];
    private final TextView[] priceViews = new TextView[IDS.length];
    private final TextView[] stockViews = new TextView[IDS.length];
    private final Map<String, Product> products = new HashMap<>();
    private Spinner sizeFilter;
    private Spinner priceFilter;
    private Spinner sortFilter;
    private CheckBox stockOnly;
    private TextView summary;
    private ListenerRegistration productListener;
    private boolean hasSnapshot;
    private boolean cachedSnapshot;
    private String loadError;
    private boolean initialized;

    public static void install(AppCompatActivity activity) {
        new ChachixCatalogPhase3B(activity).setup();
    }

    private ChachixCatalogPhase3B(AppCompatActivity activity) {
        this.activity = activity;
        this.search = activity.findViewById(R.id.perfumes_search);

        // The existing XML has a vertical LinearLayout holding two two-column
        // rows and a full-width Candice card. Reuse the actual existing cards.
        View grid = activity.findViewById(R.id.perfumes_grid);
        View firstCard = activity.findViewById(CARD_IDS[0]);
        if (grid == null || search == null || firstCard == null
                || !(firstCard.getParent() instanceof LinearLayout)
                || !(((View) firstCard.getParent()).getParent() instanceof LinearLayout)) {
            throw new IllegalStateException("Phase 3B: expected existing perfume catalog layout");
        }
        this.cardDeck = (LinearLayout) ((View) firstCard.getParent()).getParent();
        for (int i = 0; i < IDS.length; i++) {
            cards[i] = activity.findViewById(CARD_IDS[i]);
            priceViews[i] = activity.findViewById(PRICE_IDS[i]);
            stockViews[i] = activity.findViewById(STATUS_IDS[i]);
            if (cards[i] == null || priceViews[i] == null || stockViews[i] == null
                    || !(cards[i].getParent() instanceof ViewGroup)) {
                throw new IllegalStateException("Phase 3B: a perfume card or label is missing");
            }
        }
    }

    private void setup() {
        if (!(search.getParent() instanceof LinearLayout)) {
            throw new IllegalStateException("Phase 3B: search bar parent is not a LinearLayout");
        }

        LinearLayout filters = new LinearLayout(activity);
        filters.setOrientation(LinearLayout.VERTICAL);
        filters.setPadding(dp(12), dp(12), dp(12), dp(10));
        GradientDrawable panel = new GradientDrawable();
        panel.setColor(Color.WHITE);
        panel.setCornerRadius(dp(14));
        panel.setStroke(dp(1), Color.parseColor("#F1D7E2"));
        filters.setBackground(panel);
        LinearLayout.LayoutParams panelParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        panelParams.topMargin = dp(12);
        LinearLayout host = (LinearLayout) search.getParent();
        host.addView(filters, host.indexOfChild(search) + 1, panelParams);

        LinearLayout firstRow = horizontal();
        sizeFilter = addSpinner(firstRow, "Bottle size", SIZE_LABELS, 0);
        priceFilter = addSpinner(firstRow, "Price range", PRICE_LABELS, 1);
        filters.addView(firstRow);

        LinearLayout secondRow = horizontal();
        LinearLayout.LayoutParams secondParams = new LinearLayout.LayoutParams(-1, -2);
        secondParams.topMargin = dp(8);
        sortFilter = addSpinner(secondRow, "Sort products", SORT_LABELS, 0);
        LinearLayout checkArea = new LinearLayout(activity);
        checkArea.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(0, -2, 1f);
        checkParams.leftMargin = dp(8);
        secondRow.addView(checkArea, checkParams);
        TextView checkLabel = caption("Availability");
        checkArea.addView(checkLabel);
        stockOnly = new CheckBox(activity);
        stockOnly.setText("In stock only");
        stockOnly.setTextSize(12f);
        stockOnly.setTextColor(Color.parseColor("#702B47"));
        stockOnly.setButtonTintList(ColorStateList.valueOf(Color.parseColor("#D3537D")));
        checkArea.addView(stockOnly);
        filters.addView(secondRow, secondParams);

        summary = new TextView(activity);
        summary.setTextSize(12f);
        summary.setTextColor(Color.parseColor("#93697B"));
        LinearLayout.LayoutParams summaryParams = new LinearLayout.LayoutParams(-1, -2);
        summaryParams.topMargin = dp(8);
        filters.addView(summary, summaryParams);

        // Remove the old *row containers*, not the perfume cards, and preserve
        // every product click listener and the original card designs.
        for (View card : cards) {
            ((ViewGroup) card.getParent()).removeView(card);
        }
        cardDeck.removeAllViews();
        initialized = true;

        AdapterView.OnItemSelectedListener selectionListener = new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view, int position, long id) {
                render();
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {
                render();
            }
        };
        sizeFilter.setOnItemSelectedListener(selectionListener);
        priceFilter.setOnItemSelectedListener(selectionListener);
        sortFilter.setOnItemSelectedListener(selectionListener);
        stockOnly.setOnCheckedChangeListener((button, checked) -> render());
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                render();
            }
            @Override public void afterTextChanged(Editable value) {}
        });

        // The original catalog installs an Enter-key search dialog later in its
        // onCreate. Set our new keyboard handler after onCreate is finished.
        search.post(() -> search.setOnEditorActionListener((field, actionId, event) -> {
            InputMethodManager keyboard = (InputMethodManager)
                    activity.getSystemService(Context.INPUT_METHOD_SERVICE);
            if (keyboard != null) {
                keyboard.hideSoftInputFromWindow(search.getWindowToken(), 0);
            }
            search.clearFocus();
            return true;
        }));

        activity.getLifecycle().addObserver((LifecycleEventObserver) (owner, event) -> {
            if (event == Lifecycle.Event.ON_START) startListening();
            if (event == Lifecycle.Event.ON_STOP) stopListening();
            if (event == Lifecycle.Event.ON_DESTROY) stopListening();
        });
        render();
    }

    private LinearLayout horizontal() {
        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.TOP);
        row.setLayoutParams(new LinearLayout.LayoutParams(-1, -2));
        return row;
    }

    private Spinner addSpinner(LinearLayout row, String label, String[] values, int number) {
        LinearLayout group = new LinearLayout(activity);
        group.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams groupParams = new LinearLayout.LayoutParams(0, -2, 1f);
        if (number > 0) groupParams.leftMargin = dp(8);
        row.addView(group, groupParams);
        group.addView(caption(label));
        Spinner spinner = new Spinner(activity);
        ArrayAdapter<String> adapter = new ArrayAdapter<>(activity,
                android.R.layout.simple_spinner_item, Arrays.asList(values));
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spinner.setAdapter(adapter);
        spinner.setMinimumHeight(dp(46));
        group.addView(spinner, new LinearLayout.LayoutParams(-1, dp(48)));
        return spinner;
    }

    private TextView caption(String value) {
        TextView label = new TextView(activity);
        label.setText(value);
        label.setTextSize(11f);
        label.setTypeface(null, Typeface.BOLD);
        label.setTextColor(Color.parseColor("#AE5874"));
        return label;
    }

    private void startListening() {
        if (productListener != null) return;
        if (FirebaseAuth.getInstance().getCurrentUser() == null) {
            loadError = "Sign in to see live inventory";
            render();
            return;
        }
        loadError = null;
        productListener = FirebaseFirestore.getInstance().collection("products")
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null) {
                        loadError = "Stock refresh failed — check internet and Firestore permissions";
                        cachedSnapshot = true;
                        render();
                        return;
                    }
                    if (snapshot == null) return;
                    products.clear();
                    for (QueryDocumentSnapshot doc : snapshot) {
                        Product product = parse(doc);
                        if (product != null) products.put(doc.getId(), product);
                    }
                    hasSnapshot = true;
                    cachedSnapshot = snapshot.getMetadata().isFromCache();
                    loadError = null;
                    render();
                });
    }

    private void stopListening() {
        if (productListener != null) {
            productListener.remove();
            productListener = null;
        }
    }

    private Product parse(DocumentSnapshot document) {
        if (!Boolean.TRUE.equals(document.getBoolean("active"))) return null;
        Object raw = document.get("variants");
        if (!(raw instanceof Map)) return null;
        Product result = new Product();
        Map<?, ?> variants = (Map<?, ?>) raw;
        for (String size : new String[]{"100ML", "50ML", "30ML", "15ML", "10ML"}) {
            Object item = variants.get(size);
            if (!(item instanceof Map)) continue;
            Map<?, ?> fields = (Map<?, ?>) item;
            Object price = fields.get("priceCents");
            Object stock = fields.get("stock");
            if (!(price instanceof Number) || !(stock instanceof Number)) continue;
            long priceCents = ((Number) price).longValue();
            long quantity = ((Number) stock).longValue();
            if (priceCents < 0 || quantity < 0) continue;
            result.variants.put(size, new Variant(priceCents, quantity));
        }
        return result.variants.isEmpty() ? null : result;
    }

    private static final class Variant {
        final long cents;
        final long stock;
        Variant(long cents, long stock) {
            this.cents = cents;
            this.stock = stock;
        }
    }

    private static final class Product {
        final Map<String, Variant> variants = new HashMap<>();
    }

    private static final class Choice {
        final int index;
        final long cents;
        final long stock;
        final boolean offered;
        Choice(int index, long cents, long stock, boolean offered) {
            this.index = index;
            this.cents = cents;
            this.stock = stock;
            this.offered = offered;
        }
    }

    private Choice selectionFor(int index) {
        Product data = products.get(IDS[index]);
        if (data == null) return new Choice(index, Long.MAX_VALUE, 0, false);
        String selectedSize = SIZE_LABELS[sizeFilter.getSelectedItemPosition()];
        if (!"All sizes".equals(selectedSize)) {
            Variant variant = data.variants.get(selectedSize);
            return variant == null
                    ? new Choice(index, Long.MAX_VALUE, 0, false)
                    : new Choice(index, variant.cents, variant.stock, true);
        }
        long lowestPrice = Long.MAX_VALUE;
        long lowestInStockPrice = Long.MAX_VALUE;
        long available = 0;
        for (Variant variant : data.variants.values()) {
            lowestPrice = Math.min(lowestPrice, variant.cents);
            if (variant.stock > 0) lowestInStockPrice = Math.min(lowestInStockPrice, variant.cents);
            available += variant.stock;
        }
        // A "From" price must correspond to an actually buyable size if one exists.
        long shownPrice = lowestInStockPrice != Long.MAX_VALUE ? lowestInStockPrice : lowestPrice;
        return new Choice(index, shownPrice, available, shownPrice != Long.MAX_VALUE);
    }

    private boolean priceMatches(long cents) {
        int pos = priceFilter.getSelectedItemPosition();
        switch (pos) {
            case 1: return cents <= 15000;
            case 2: return cents <= 25000;
            case 3: return cents <= 30000;
            case 4: return cents <= 40000;
            case 5: return cents > 30000;
            default: return true;
        }
    }

    private void render() {
        if (!initialized) return;
        String phrase = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        if (phrase.equals("sentricity")) phrase = "scentricity";
        boolean filteringByPrice = priceFilter.getSelectedItemPosition() != 0;
        boolean filteringBySize = sizeFilter.getSelectedItemPosition() != 0;
        List<Choice> choices = new ArrayList<>();
        for (int i = 0; i < IDS.length; i++) {
            Choice item = selectionFor(i);
            String terms = (NAMES[i] + " " + IDS[i] + " unisex eau de parfum perfume scent fragrance")
                    .toLowerCase(Locale.ROOT);
            if (!terms.contains(phrase)) continue;
            if (filteringBySize && hasSnapshot && !item.offered) continue;
            if (filteringByPrice && (!item.offered || !priceMatches(item.cents))) continue;
            if (stockOnly.isChecked() && (!item.offered || item.stock <= 0)) continue;
            choices.add(item);
        }
        int order = sortFilter.getSelectedItemPosition();
        if (order == 1) {
            Collections.sort(choices, (left, right) ->
                    NAMES[left.index].compareToIgnoreCase(NAMES[right.index]));
        } else if (order == 2 || order == 3) {
            final boolean descending = order == 3;
            Collections.sort(choices, (left, right) -> {
                int compare = Long.compare(left.cents, right.cents);
                return compare == 0 ? Integer.compare(left.index, right.index)
                        : (descending ? -compare : compare);
            });
        }
        cardDeck.removeAllViews();
        LinearLayout currentRow = null;
        int inRow = 0;
        for (Choice choice : choices) {
            int index = choice.index;
            View card = cards[index];
            if (card.getParent() instanceof ViewGroup) {
                ((ViewGroup) card.getParent()).removeView(card);
            }
            updateLabels(choice);
            if (index == 4) {
                if (currentRow != null && inRow != 0) {
                    finishPartialRow(currentRow);
                    currentRow = null;
                    inRow = 0;
                }
                LinearLayout.LayoutParams candice = new LinearLayout.LayoutParams(-1, dp(185));
                if (cardDeck.getChildCount() > 0) candice.topMargin = dp(12);
                cardDeck.addView(card, candice);
                continue;
            }
            if (currentRow == null) {
                currentRow = horizontal();
                LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(-1, -2);
                if (cardDeck.getChildCount() > 0) rowParams.topMargin = dp(12);
                cardDeck.addView(currentRow, rowParams);
            }
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, dp(278), 1f);
            if (inRow == 0) cell.rightMargin = dp(6);
            else cell.leftMargin = dp(6);
            currentRow.addView(card, cell);
            inRow++;
            if (inRow == 2) {
                currentRow = null;
                inRow = 0;
            }
        }
        if (currentRow != null && inRow == 1) finishPartialRow(currentRow);

        String sync;
        if (loadError != null) sync = loadError;
        else if (!hasSnapshot) sync = "Checking Firebase stock and prices…";
        else if (cachedSnapshot) sync = "Cached inventory — reconnect for latest stock";
        else sync = "Live Firebase inventory";
        String count = choices.size() + (choices.size() == 1 ? " perfume" : " perfumes");
        if (choices.isEmpty()) count = "No matching perfumes — adjust filters";
        summary.setText(count + "  •  " + sync);
    }

    private void finishPartialRow(LinearLayout row) {
        Space empty = new Space(activity);
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(0, dp(278), 1f);
        params.leftMargin = dp(6);
        row.addView(empty, params);
    }

    private void updateLabels(Choice chosen) {
        TextView price = priceViews[chosen.index];
        TextView badge = stockViews[chosen.index];
        if (!hasSnapshot || loadError != null && products.isEmpty()) {
            price.setText("Checking…");
            badge.setText("Unknown");
            return;
        }
        if (!chosen.offered) {
            price.setText("Unavailable");
            badge.setText("Not offered");
            return;
        }
        String value = String.format(Locale.US, "₱%,d", chosen.cents / 100);
        if (sizeFilter.getSelectedItemPosition() == 0) value = "From " + value;
        price.setText(value);
        price.setTextSize(TypedValue.COMPLEX_UNIT_SP,
                sizeFilter.getSelectedItemPosition() == 0 ? 14f : 17f);
        if (chosen.stock == 0) badge.setText("Sold out");
        else if (chosen.stock <= 99) badge.setText(chosen.stock + " left");
        else badge.setText("In stock");
    }

    private int dp(float value) {
        return (int) (value * activity.getResources().getDisplayMetrics().density + 0.5f);
    }
}
