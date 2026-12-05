package com.example.chachix;

import android.app.Activity;
import android.view.LayoutInflater;
import android.view.View;

import androidx.appcompat.app.AlertDialog;

/**
 * School demonstration only. This class displays preset fictional card data.
 * It never reads a real PAN, CVV, or expiration, does not persist data,
 * does not contact a payment processor, and does not create Firestore orders.
 */
public final class ChachixDemoCardPayment {
    private ChachixDemoCardPayment() { }

    public static void showTestCardDialog(Activity activity, Runnable onSelected) {
        View view = LayoutInflater.from(activity)
                .inflate(R.layout.chachix_demo_card_dialog, null, false);
        new AlertDialog.Builder(activity)
                .setTitle("Add demo card")
                .setView(view)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Use demo card", (dialog, which) -> onSelected.run())
                .show();
    }

    public static void showSimulatedApproval(Activity activity, String amount,
                                             Runnable switchToCod) {
        new AlertDialog.Builder(activity)
                .setTitle("Demo payment approved")
                .setMessage("SCHOOL DEMO - NOT A REAL PAYMENT\n\n" +
                        "Simulated card: TEST VISA ending 4242\n" +
                        "Demo amount: " + amount + "\n\n" +
                        "No funds were charged and no Firestore order was placed. " +
                        "Your cart is unchanged. Use Cash on Delivery if " +
                        "you need to create a test order in My Orders.")
                .setNegativeButton("Back to checkout", null)
                .setPositiveButton("Use COD instead", (dialog, which) -> switchToCod.run())
                .show();
    }
}
