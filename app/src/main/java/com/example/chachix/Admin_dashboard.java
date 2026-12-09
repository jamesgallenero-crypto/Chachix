package com.example.chachix;

import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RelativeLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.Query;
import com.google.firebase.functions.FirebaseFunctions;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * ChaChix Phase 2: admin management for the five existing perfumes and COD orders.
 * Uses existing activity_admin_dashboard.xml IDs, preserving the layout.
 * All modifications use admin-only callable Cloud Functions.
 */
public class Admin_dashboard extends AppCompatActivity {
    private static final int PINK = 0xFFC63A65;
    private static final int INK = 0xFF482236;
    private static final int MUTED = 0xFF81717A;
    private static final int LOW_STOCK_THRESHOLD = 5;
    private static final String REGION = "us-central1";

    private final List<DocumentSnapshot> orders = new ArrayList<>();
    private final List<DocumentSnapshot> products = new ArrayList<>();
    private FirebaseAuth auth;
    private FirebaseFirestore firestore;
    private ListenerRegistration ordersListener;
    private ListenerRegistration productsListener;
    private FirebaseFunctions functions;
    private LinearLayout content;
    private TextView status;
    private TextView title;
    private EditText search;
    private Button action;
    private ChachixAdminLowStockAlerts lowStockAlerts;
    private String section = "orders";
    private String filter = "all";

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_admin_dashboard);
        auth = FirebaseAuth.getInstance();
        firestore = FirebaseFirestore.getInstance();
        functions = FirebaseFunctions.getInstance(REGION);

        View root = findViewById(R.id.main);
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

        content = findViewById(R.id.admin_product_list);
        status = findViewById(R.id.admin_status);
        search = findViewById(R.id.admin_search);
        action = findViewById(R.id.admin_add_product);
        RelativeLayout heading = findViewById(R.id.admin_inventory_heading);
        title = (TextView) heading.getChildAt(0);
        // PHASE5G_LOW_STOCK_ALERTS: UI only, using the existing real-time products listener.
        lowStockAlerts = new ChachixAdminLowStockAlerts(
                this, (android.widget.ScrollView) findViewById(R.id.admin_scroll),
                (TextView) findViewById(R.id.admin_nav_alerts), LOW_STOCK_THRESHOLD,
                () -> { showSection("inventory"); setFilter("low"); },
                () -> { showSection("inventory"); setFilter("out"); });

        findViewById(R.id.admin_logout).setOnClickListener(v -> confirmLogout());
        findViewById(R.id.admin_nav_dashboard).setOnClickListener(v -> showSection("orders"));
        findViewById(R.id.admin_nav_inventory).setOnClickListener(v -> showSection("inventory"));
        findViewById(R.id.admin_nav_analytics).setOnClickListener(v -> showStatistics());
        findViewById(R.id.admin_nav_alerts).setOnClickListener(v -> showStockAlerts());
        findViewById(R.id.admin_nav_profile).setOnClickListener(v -> confirmLogout());

        findViewById(R.id.admin_filter_all).setOnClickListener(v -> setFilter("all"));
        findViewById(R.id.admin_filter_low).setOnClickListener(v ->
                setFilter("inventory".equals(section) ? "low" : "pending"));
        findViewById(R.id.admin_filter_out).setOnClickListener(v ->
                setFilter("inventory".equals(section) ? "out" : "shipped"));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                render();
            }
            @Override public void afterTextChanged(Editable s) { }
        });
        showSection("orders");
        status.setText("Checking administrator access...");
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser user = auth.getCurrentUser();
        if (user == null || !ChachixSession.isAllowed(this, user)) {
            exitToLogin();
            return;
        }
        user.getIdToken(true).addOnCompleteListener(this, task -> {
            if (!task.isSuccessful() || task.getResult() == null ||
                    !Boolean.TRUE.equals(task.getResult().getClaims().get("admin"))) {
                status.setText("Administrator access denied.");
                Toast.makeText(this, "Administrator access required.", Toast.LENGTH_LONG).show();
                exitToLogin();
                return;
            }
            if (!isFinishing() && !isDestroyed()) {
                // PHASE5H_PHONE_NOTIFICATIONS: opt-in Android system permission.
                ChachixPhase5HLocalNotifications.requestIfNeeded(this);
                startListeners();
            }
        });
    }

    private void startListeners() {
        stopListeners();
        ordersListener = firestore.collection("orders")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(100)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        status.setText("Orders unavailable. Check Firestore permissions.");
                        return;
                    }
                    orders.clear();
                    if (snapshot != null) orders.addAll(snapshot.getDocuments());
                    render();
                });
        productsListener = firestore.collection("products")
                .limit(100)
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) {
                        status.setText("Inventory unavailable. Check Firestore permissions.");
                        lowStockAlerts.onInventoryError();
                        return;
                    }
                    products.clear();
                    if (snapshot != null) products.addAll(snapshot.getDocuments());
                    products.sort(Comparator.comparing(doc -> value(doc.getString("name"))));
                    updateStockSummary();
                    lowStockAlerts.onProducts(products);
                    ChachixPhase5HLocalNotifications.onAdminProducts(
                            this, products,
                            snapshot != null && snapshot.getMetadata().isFromCache());
                    render();
                });
    }

    private void showSection(String selected) {
        section = selected;
        filter = "all";
        search.setText("");
        boolean inventory = "inventory".equals(section);
        title.setText(inventory ? "Perfume Inventory" : "Customer COD Orders");
        search.setHint(inventory ? "Search perfumes or sizes" : "Search orders, customer, or status");
        findViewById(R.id.admin_overview_card).setVisibility(inventory ? View.VISIBLE : View.GONE);
        View healthHeader = findViewById(R.id.atelier_admin_health_header);
        if (healthHeader != null) healthHeader.setVisibility(inventory ? View.VISIBLE : View.GONE);
        findViewById(R.id.admin_stock_summary).setVisibility(inventory ? View.VISIBLE : View.GONE);
        action.setVisibility(inventory ? View.VISIBLE : View.GONE);
        action.setText("+ Initialize Catalog");
        action.setOnClickListener(v -> confirmInitializeCatalog());
        if (lowStockAlerts != null) lowStockAlerts.setVisible(!inventory);
        ((TextView) findViewById(R.id.admin_filter_all)).setText(inventory ? "All" : "All Orders");
        ((TextView) findViewById(R.id.admin_filter_low)).setText(inventory ? "Low Stock" : "Pending");
        ((TextView) findViewById(R.id.admin_filter_out)).setText(inventory ? "Out of Stock" : "Shipped");
        ChachixPhase5EAdminUi.highlightNavigation(this, inventory);
        render();
    }

    private void setFilter(String next) {
        filter = next;
        render();
    }

    private void render() {
        if (content == null) return;
        content.removeAllViews();
        boolean inventory = "inventory".equals(section);
        ChachixPhase5EAdminUi.updateOrderSummary(this, orders, inventory);
        String searchText = search.getText().toString().trim().toLowerCase(Locale.ROOT);
        int count = 0;
        if (inventory) {
            for (DocumentSnapshot product : products) {
                String name = value(product.getString("name"));
                Map<String, Object> variants = variantsOf(product);
                for (Map.Entry<String, Object> entry : variants.entrySet()) {
                    String size = entry.getKey();
                    Map<String, Object> option = fields(entry.getValue());
                    long stock = number(option.get("stock"));
                    if ("low".equals(filter) && !(stock > 0 && stock <= LOW_STOCK_THRESHOLD)) continue;
                    if ("out".equals(filter) && stock != 0) continue;
                    String searchable = (name + " " + size).toLowerCase(Locale.ROOT);
                    if (!searchable.contains(searchText)) continue;
                    addInventoryCard(product, size, option);
                    count++;
                }
            }
            status.setText(count + (count == 1 ? " size" : " sizes"));
            if (count == 0) addInfo(products.isEmpty() ?
                    "No products yet. Tap + Initialize Catalog above, then set stock for each size." :
                    "No matching perfume sizes.");
        } else {
            for (DocumentSnapshot order : orders) {
                String state = value(order.getString("status"));
                if (!"all".equals(filter) && !filter.equals(state)) continue;
                String searchable = (order.getId() + " " +
                        value(order.getString("recipient")) + " " + state).toLowerCase(Locale.ROOT);
                if (!searchable.contains(searchText)) continue;
                addOrderCard(order);
                count++;
            }
            status.setText(count == orders.size()
                    ? orders.size() + " recent"
                    : count + " of " + orders.size());
            if (count == 0) addInfo("No matching COD orders.");
        }
        View[] filters = {findViewById(R.id.admin_filter_all),
                findViewById(R.id.admin_filter_low), findViewById(R.id.admin_filter_out)};
        String secondary = inventory ? "low" : "pending";
        String tertiary = inventory ? "out" : "shipped";
        boolean[] active = {"all".equals(filter), secondary.equals(filter), tertiary.equals(filter)};
        ChachixPhase5EAdminUi.styleFilterChips(filters, active);
    }

    private void addInventoryCard(DocumentSnapshot product, String size, Map<String, Object> option) {
        String name = value(product.getString("name"));
        long cents = number(option.get("priceCents"));
        long stock = number(option.get("stock"));
        LinearLayout card = ChachixPhase5EAdminUi.buildInventoryCard(
                this,
                product.getId(),
                name,
                size,
                money(cents),
                stock,
                () -> editStock(product.getId(), size, stock)
        );
        content.addView(card);
    }

    private void editStock(String productId, String size, long currentStock) {
        EditText quantity = new EditText(this);
        quantity.setInputType(InputType.TYPE_CLASS_NUMBER);
        quantity.setSingleLine(true);
        quantity.setText(String.valueOf(currentStock));
        quantity.selectAll();
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(24), dp(8), dp(24), 0);
        body.addView(quantity);
        new AlertDialog.Builder(this)
                .setTitle("Set available stock · " + size)
                .setMessage("Enter the number of units currently available for new orders.")
                .setView(body)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Save", (dialog, which) -> {
                    try {
                        long parsed = Long.parseLong(quantity.getText().toString().trim());
                        if (parsed < 0 || parsed > 100000) throw new NumberFormatException();
                        Map<String, Object> request = new HashMap<>();
                        request.put("productId", productId);
                        request.put("size", size);
                        request.put("stock", parsed);
                        call("updateProductStock", request, "Stock updated.");
                    } catch (NumberFormatException e) {
                        Toast.makeText(this, "Enter a whole number from 0 to 100000.",
                                Toast.LENGTH_LONG).show();
                    }
                }).show();
    }

    private void confirmInitializeCatalog() {
        new AlertDialog.Builder(this)
                .setTitle("Initialize perfume catalog?")
                .setMessage("Creates any missing default perfumes with 0 stock. Existing items and quantities remain unchanged. Add stock afterward.")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Initialize", (dialog, which) ->
                        call("initializeChachixCatalog", new HashMap<>(),
                                "Catalog initialized. Set stock for each size."))
                .show();
    }

    private void addOrderCard(DocumentSnapshot order) {
        String state = value(order.getString("status"));
        String id = order.getId();
        String shortId = id.substring(0, Math.min(10, id.length()));
        String primaryLabel = null;
        Runnable primaryAction = null;
        String secondaryLabel = null;
        Runnable secondaryAction = null;

        if ("pending".equals(state)) {
            primaryLabel = "Confirm & Deduct";
            primaryAction = () -> confirmOrderTransition(id, "confirmed");
            secondaryLabel = "Reject";
            secondaryAction = () -> confirmOrderTransition(id, "cancelled");
        } else if ("confirmed".equals(state)) {
            primaryLabel = "Mark as Shipped";
            primaryAction = () -> confirmOrderTransition(id, "shipped");
            secondaryLabel = "Cancel";
            secondaryAction = () -> confirmOrderTransition(id, "cancelled");
        } else if ("shipped".equals(state)) {
            primaryLabel = "Mark as Delivered";
            primaryAction = () -> confirmOrderTransition(id, "delivered");
        }

        LinearLayout card = ChachixPhase5EAdminUi.buildOrderCard(
                this,
                shortId,
                state,
                value(order.getString("recipient")),
                value(order.getString("address")),
                money(number(order.get("totalCents"))),
                primaryLabel,
                primaryAction,
                secondaryLabel,
                secondaryAction
        );
        content.addView(card);
    }

    private void confirmOrderTransition(String orderId, String newStatus) {
        new AlertDialog.Builder(this)
                .setTitle("Update order status?")
                .setMessage("Change order to " + newStatus + "? Inventory updates, if needed, happen automatically.")
                .setNegativeButton("Keep current status", null)
                .setPositiveButton("Confirm", (dialog, which) -> {
                    Map<String, Object> request = new HashMap<>();
                    request.put("orderId", orderId);
                    request.put("status", newStatus);
                    call("updateCodOrderStatus", request, "Order marked " + newStatus + ".");
                }).show();
    }

    private void call(String functionName, Map<String, Object> payload, String successMessage) {
        ChachixFreeAdminActions.call(this, firestore, auth, functionName, payload, successMessage);
    }

    private void updateStockSummary() {
        long inStock = 0;
        long lowStock = 0;
        long outOfStock = 0;
        for (DocumentSnapshot product : products) {
            for (Object raw : variantsOf(product).values()) {
                long stock = number(fields(raw).get("stock"));
                if (stock <= 0) outOfStock++;
                else if (stock <= LOW_STOCK_THRESHOLD) lowStock++;
                else inStock++;
            }
        }
        ((TextView) findViewById(R.id.admin_total_products)).setText(String.valueOf(products.size()));
        ((TextView) findViewById(R.id.admin_in_stock)).setText(String.valueOf(inStock));
        ((TextView) findViewById(R.id.admin_low_stock)).setText(String.valueOf(lowStock));
        ((TextView) findViewById(R.id.admin_out_stock)).setText(String.valueOf(outOfStock));
        ChachixPhase5EAdminUi.updateCatalogSubtitle(
                this, products.size(), (int) (inStock + lowStock + outOfStock));
    }

    private void showStockAlerts() {
        lowStockAlerts.showAlerts();
    }

    private void showStatistics() {
        int pending = 0;
        int confirmed = 0;
        int shipped = 0;
        int delivered = 0;
        int cancelled = 0;
        long deliveredValue = 0;
        for (DocumentSnapshot order : orders) {
            String state = order.getString("status");
            if ("pending".equals(state)) pending++;
            else if ("confirmed".equals(state)) confirmed++;
            else if ("shipped".equals(state)) shipped++;
            else if ("delivered".equals(state)) {
                delivered++;
                deliveredValue += number(order.get("totalCents"));
            } else if ("cancelled".equals(state)) cancelled++;
        }
        new AlertDialog.Builder(this)
                .setTitle("Recent COD order statistics")
                .setMessage("Based on the latest 100 orders only.\n\n" +
                        "Pending: " + pending + "\n" +
                        "Confirmed: " + confirmed + "\n" +
                        "Shipped: " + shipped + "\n" +
                        "Delivered: " + delivered + "\n" +
                        "Cancelled: " + cancelled + "\n\n" +
                        "Delivered order value: " + money(deliveredValue) +
                        "\nThis is NOT verified collected revenue.")
                .setPositiveButton("Close", null).show();
    }

    private void confirmLogout() {
        new AlertDialog.Builder(this)
                .setTitle("Sign out?")
                .setNegativeButton("Stay", null)
                .setPositiveButton("Sign out", (dialog, which) -> exitToLogin()).show();
    }
    private void exitToLogin() {
        stopListeners();
        auth.signOut();
        ChachixSession.clear(this);
        Intent intent = new Intent(this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
    private void stopListeners() {
        if (ordersListener != null) { ordersListener.remove(); ordersListener = null; }
        if (productsListener != null) { productsListener.remove(); productsListener = null; }
    }
    @Override protected void onStop() {
        super.onStop();
        ChachixLowStockRing.stop();
        stopListeners();
    }

    private LinearLayout card() {
        LinearLayout result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        result.setPadding(dp(15), dp(12), dp(15), dp(12));
        result.setBackgroundResource(R.drawable.cart_surface_card);
        LinearLayout.LayoutParams layout = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        layout.bottomMargin = dp(12);
        result.setLayoutParams(layout);
        return result;
    }
    private void addAction(LinearLayout parent, String title, Runnable callback) {
        Button button = new Button(this);
        button.setText(title);
        button.setAllCaps(false);
        ChachixPhase5EAdminUi.styleAction(this, button, title);
        parent.addView(button, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        button.setOnClickListener(v -> callback.run());
    }
    private void addText(LinearLayout parent, String text, int textSize, int color) {
        TextView label = new TextView(this);
        label.setText(text);
        label.setTextSize(textSize);
        label.setTextColor(color);
        label.setPadding(0, dp(3), 0, dp(3));
        parent.addView(label);
    }
    private void addInfo(String message) {
        TextView label = new TextView(this);
        label.setText(message);
        label.setTextSize(14);
        label.setTextColor(MUTED);
        label.setPadding(0, dp(10), 0, dp(10));
        content.addView(label);
    }
    private static String value(String value) { return value == null ? "" : value; }
    private static long number(Object value) { return value instanceof Number ? ((Number) value).longValue() : 0; }
    private static String money(long cents) { return String.format(Locale.US, "₱%,.2f", cents / 100.0); }
    @SuppressWarnings("unchecked")
    private static Map<String, Object> fields(Object raw) {
        return raw instanceof Map ? (Map<String, Object>) raw : new HashMap<>();
    }
    private static Map<String, Object> variantsOf(DocumentSnapshot doc) {
        return fields(doc.get("variants"));
    }
    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
