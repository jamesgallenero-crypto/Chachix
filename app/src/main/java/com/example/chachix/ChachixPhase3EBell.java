package com.example.chachix;

import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.RelativeLayout;
import android.widget.TextView;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

import java.util.List;
import java.util.Set;

/** Uses the existing dashboard notification button and adds a small unread badge. */
final class ChachixPhase3EBell {
    private final Dashboard dashboard;
    private final ChachixPhase3EFeed feed = new ChachixPhase3EFeed();
    private TextView badge;

    ChachixPhase3EBell(Dashboard dashboard) { this.dashboard = dashboard; }

    void install() {
        View bell = dashboard.findViewById(R.id.notifications_button);
        if (bell == null || !(bell.getParent() instanceof RelativeLayout)) {
            throw new IllegalStateException("Existing Chachix notification button not found.");
        }
        RelativeLayout header = (RelativeLayout) bell.getParent();
        badge = new TextView(dashboard);
        badge.setTextColor(Color.WHITE);
        badge.setTextSize(10);
        badge.setTypeface(null, Typeface.BOLD);
        badge.setGravity(Gravity.CENTER);
        badge.setVisibility(View.GONE);
        badge.setContentDescription("Unread order notifications");
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(Color.rgb(202, 51, 100));
        pill.setCornerRadius(dp(16));
        badge.setBackground(pill);
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(dp(24), dp(22));
        params.addRule(RelativeLayout.ALIGN_END, R.id.notifications_button);
        params.addRule(RelativeLayout.ALIGN_TOP, R.id.notifications_button);
        header.addView(badge, params);
        badge.setOnClickListener(view -> openCenter());
        bell.setOnClickListener(view -> openCenter());
    }

    private void openCenter() {
        dashboard.startActivity(new Intent(dashboard, ChachixPhase3ENotificationsActivity.class));
    }

    void start() {
        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null || !ChachixSession.isAllowed(dashboard, user)) return;
        // PHASE5H_PHONE_NOTIFICATIONS: ask only after an authenticated customer signs in.
        ChachixPhase5HLocalNotifications.requestIfNeeded(dashboard);
        feed.start(user, this::render);
    }

    private void render(List<ChachixPhase3EFeed.Notice> all, Set<String> read,
                        boolean cached, String error) {
        if (badge == null) return;
        int unread = 0;
        for (ChachixPhase3EFeed.Notice notice : all) {
            if (!read.contains(notice.id())) unread++;
        }
        badge.setVisibility(unread == 0 ? View.GONE : View.VISIBLE);
        if (unread > 0) badge.setText(unread > 99 ? "99+" : String.valueOf(unread));
        badge.setContentDescription(unread + " unread order notifications");
        ChachixPhase5HLocalNotifications.onCustomerNotices(
                dashboard, all, read, cached, error);
    }

    void stop() { feed.stop(); }

    private int dp(float value) {
        return Math.round(value * dashboard.getResources().getDisplayMetrics().density);
    }
}
