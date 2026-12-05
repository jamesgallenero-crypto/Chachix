package com.example.chachix;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.EdgeToEdge;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.android.gms.tasks.Task;

import java.text.DateFormat;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** PHASE3E: Realtime customer notification center; source of truth is Phase3C history. */
public final class ChachixPhase3ENotificationsActivity extends AppCompatActivity {
    private static final int BG = Color.rgb(255, 247, 250);
    private static final int INK = Color.rgb(102, 35, 64);
    private static final int PINK = Color.rgb(209, 70, 117);
    private static final int MUTED = Color.rgb(142, 107, 122);
    private static final int BORDER = Color.rgb(237, 217, 225);

    private final ChachixPhase3EFeed feed = new ChachixPhase3EFeed();
    private LinearLayout content;
    private TextView summary;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        EdgeToEdge.enable(this);
        createScreen();
    }

    private void createScreen() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(16), dp(8), dp(16), dp(12));
        setContentView(root);
        final int l = root.getPaddingLeft(), t = root.getPaddingTop();
        final int r = root.getPaddingRight(), b = root.getPaddingBottom();
        ViewCompat.setOnApplyWindowInsetsListener(root, (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            view.setPadding(l + bars.left, t + bars.top, r + bars.right, b + bars.bottom);
            return insets;
        });
        ViewCompat.requestApplyInsets(root);

        LinearLayout toolbar = new LinearLayout(this);
        toolbar.setOrientation(LinearLayout.HORIZONTAL);
        toolbar.setGravity(Gravity.CENTER_VERTICAL);
        root.addView(toolbar, new LinearLayout.LayoutParams(-1, dp(64)));
        TextView back = label("‹", 32, INK, true);
        back.setGravity(Gravity.CENTER);
        back.setContentDescription("Back to dashboard");
        toolbar.addView(back, new LinearLayout.LayoutParams(dp(46), dp(48)));
        back.setOnClickListener(view -> getOnBackPressedDispatcher().onBackPressed());
        LinearLayout titles = new LinearLayout(this);
        titles.setOrientation(LinearLayout.VERTICAL);
        toolbar.addView(titles);
        titles.addView(label("Notifications", 23, INK, true));
        titles.addView(label("Your Chachix order updates", 12, MUTED, false));

        summary = label("Loading order updates...", 13, MUTED, false);
        summary.setPadding(dp(5), dp(8), dp(5), dp(12));
        root.addView(summary);
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setVerticalScrollBarEnabled(false);
        root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(2), dp(4), dp(2), dp(24));
        scroll.addView(content);
    }

    @Override
    protected void onStart() {
        super.onStart();
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || !ChachixSession.isAllowed(this, user)) {
            Intent login = new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(login);
            finish();
            return;
        }
        feed.start(user, this::render);
    }

    private void render(List<ChachixPhase3EFeed.Notice> notices, Set<String> reads,
                        boolean cached, String warning) {
        content.removeAllViews();
        int unread = 0;
        for (ChachixPhase3EFeed.Notice notice : notices) {
            if (!reads.contains(notice.id())) unread++;
        }
        String message = unread + (unread == 1 ? " unread update" : " unread updates")
                + "  ·  " + notices.size() + " total"
                + (cached ? "  ·  Cached data" : "")
                + (warning == null ? "" : "\n" + warning);
        summary.setText(message);
        if (notices.isEmpty()) {
            TextView empty = label("No order updates yet.\nConfirm, ship or deliver a test order to see notifications.",
                    14, MUTED, false);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(dp(20), dp(66), dp(20), dp(60));
            content.addView(empty);
            return;
        }
        for (ChachixPhase3EFeed.Notice notice : notices) {
            content.addView(card(notice, reads.contains(notice.id())));
        }
    }

    private View card(ChachixPhase3EFeed.Notice notice, boolean read) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(15), dp(16), dp(14));
        box.setBackground(background(read ? Color.WHITE : Color.rgb(255, 234, 242), 17));
        LinearLayout.LayoutParams outer = new LinearLayout.LayoutParams(-1, -2);
        outer.setMargins(dp(1), dp(4), dp(1), dp(12));
        box.setLayoutParams(outer);

        String prefix = read ? "✓  " : "●  ";
        box.addView(label(prefix + notice.title(), 16, read ? INK : PINK, true));
        box.addView(label(notice.summary(), 13, INK, false));
        String shortOrder = notice.orderId.length() > 10
                ? notice.orderId.substring(0, 10) : notice.orderId;
        box.addView(label("Order #" + shortOrder.toUpperCase(Locale.ROOT), 12, MUTED, false));
        box.addView(label(DateFormat.getDateTimeInstance(DateFormat.MEDIUM,
                DateFormat.SHORT).format(notice.at.toDate()), 12, MUTED, false));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(-1, -2);
        actionsLp.topMargin = dp(10);
        box.addView(actions, actionsLp);
        TextView open = label("Track order  ›", 13, PINK, true);
        open.setPadding(dp(6), dp(10), dp(15), dp(10));
        actions.addView(open);
        View.OnClickListener openTracking = v -> {
            // Do not block navigation if the read-receipt write fails.
            if (!read) writeRead(notice);
            startActivity(ChachixOrderTrackingActivity.forOrder(this, notice.orderId));
        };
        open.setOnClickListener(openTracking);
        box.setOnClickListener(openTracking);

        if (!read) {
            TextView mark = label("Mark as read", 12, INK, true);
            mark.setPadding(dp(8), dp(10), dp(5), dp(10));
            actions.addView(mark);
            mark.setOnClickListener(v -> writeRead(notice));
        }
        return box;
    }

    private void writeRead(ChachixPhase3EFeed.Notice notice) {
        try {
            Task<Void> task = feed.markRead(notice);
            if (task != null) task.addOnFailureListener(err -> Toast.makeText(this,
                    "Could not mark read. Check connection or Firestore permissions.",
                    Toast.LENGTH_LONG).show());
        } catch (IllegalStateException error) {
            Toast.makeText(this, "Please reopen Notifications.", Toast.LENGTH_SHORT).show();
        }
    }

    private GradientDrawable background(int fill, int radiusDp) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(fill);
        shape.setCornerRadius(dp(radiusDp));
        shape.setStroke(dp(1), BORDER);
        return shape;
    }

    private TextView label(String label, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(label);
        view.setTextColor(color);
        view.setTextSize(size);
        view.setLineSpacing(dp(2), 1f);
        if (bold) view.setTypeface(null, Typeface.BOLD);
        return view;
    }

    private int dp(float size) {
        return Math.round(size * getResources().getDisplayMetrics().density);
    }

    @Override
    protected void onStop() {
        feed.stop();
        super.onStop();
    }
}
