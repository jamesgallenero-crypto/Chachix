package com.example.chachix;

import android.app.Activity;

import androidx.appcompat.app.AlertDialog;

/** Safe fallback approval UI for projects that did not install the earlier demo-card package. */
public final class ChachixDemoCardScanApproval {
    private ChachixDemoCardScanApproval() { }

    public static void show(Activity activity, String amount, Runnable onClose) {
        new AlertDialog.Builder(activity)
                .setTitle("School demo: Card payment approved")
                .setMessage("TEST CARD **** 4242\n\n"
                        + "Simulated amount: " + amount + "\n\n"
                        + "DEMO ONLY: No payment was processed. "
                        + "No order was created and no inventory was changed.")
                .setCancelable(false)
                .setPositiveButton("Return to Cash on Delivery", (dialog, which) -> {
                    if (onClose != null) onClose.run();
                })
                .show();
    }
}
