package com.example.chachix;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Practical CC106 enhancements: Clipboard, Intent, UI controls and event handlers.
 * This class only exposes non-sensitive order references; it never touches payments.
 */
public final class ChachixOrderReferenceActions {
    private ChachixOrderReferenceActions() { }

    public static void attach(Activity activity, LinearLayout orderCard, String orderId) {
        if (activity == null || orderCard == null || orderId == null || orderId.isEmpty()) return;

        LinearLayout actions = new LinearLayout(activity);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1, -2);
        row.topMargin = dp(activity, 8);
        orderCard.addView(actions, row);

        TextView copy = action(activity, "Copy order ID", android.R.drawable.ic_menu_edit);
        LinearLayout.LayoutParams copyParams = new LinearLayout.LayoutParams(0, dp(activity, 48), 1f);
        copyParams.rightMargin = dp(activity, 8);
        actions.addView(copy, copyParams);
        copy.setOnClickListener(view -> {
            ClipboardManager clipboard = (ClipboardManager) activity.getSystemService(Context.CLIPBOARD_SERVICE);
            if (clipboard == null) {
                Toast.makeText(activity, "Clipboard unavailable", Toast.LENGTH_SHORT).show();
                return;
            }
            clipboard.setPrimaryClip(ClipData.newPlainText("Chachix order ID", orderId));
            Toast.makeText(activity, "Order ID copied", Toast.LENGTH_SHORT).show();
        });

        TextView share = action(activity, "Share reference", android.R.drawable.ic_menu_share);
        actions.addView(share, new LinearLayout.LayoutParams(0, dp(activity, 48), 1f));
        share.setOnClickListener(view -> {
            Intent send = new Intent(Intent.ACTION_SEND);
            send.setType("text/plain");
            // Deliberately exclude customer name, address, phone number and prices.
            send.putExtra(Intent.EXTRA_TEXT, "Chachix Scents order reference: " + orderId);
            try {
                activity.startActivity(Intent.createChooser(send, "Share order reference"));
            } catch (android.content.ActivityNotFoundException error) {
                Toast.makeText(activity, "No sharing app available", Toast.LENGTH_SHORT).show();
            }
        });
    }

    private static TextView action(Activity activity, String label, int icon) {
        TextView view = new TextView(activity);
        view.setText(label);
        view.setTextSize(12);
        view.setTextColor(Color.rgb(111, 44, 69));
        view.setGravity(Gravity.CENTER);
        view.setPadding(dp(activity, 5), 0, dp(activity, 5), 0);
        view.setCompoundDrawablesWithIntrinsicBounds(icon, 0, 0, 0);
        view.setCompoundDrawablePadding(dp(activity, 5));
        view.setContentDescription(label);
        view.setClickable(true);
        view.setFocusable(true);
        GradientDrawable bg = new GradientDrawable();
        bg.setColor(Color.rgb(255, 246, 250));
        bg.setStroke(dp(activity, 1), Color.rgb(236, 213, 225));
        bg.setCornerRadius(dp(activity, 12));
        view.setBackground(bg);
        return view;
    }

    private static int dp(Activity activity, int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }
}

