package com.example.chachix;

import java.util.Locale;

/**
 * Pure-Java guard for the existing Spark Firestore admin transaction.
 * There are no SDK, network, UI or paid-service dependencies.
 * Stock writes remain inside ChachixFreeAdminActions' transaction.
 */
public final class ChachixPhase3FOrderGuard {
    public static final long MAX_STOCK = 100_000L;
    private ChachixPhase3FOrderGuard() { }

    public static boolean canTransition(String oldStatus, String nextStatus) {
        if (oldStatus == null || nextStatus == null) return false;
        switch (oldStatus) {
            case "pending":
                return "confirmed".equals(nextStatus) || "cancelled".equals(nextStatus);
            case "confirmed":
                return "shipped".equals(nextStatus) || "cancelled".equals(nextStatus);
            case "shipped":
                return "delivered".equals(nextStatus);
            default:
                return false;
        }
    }

    /** Confirm subtracts quantity; confirmed->cancelled restores quantity. */
    public static long nextStock(long current, long quantity, boolean restore) {
        if (current < 0 || current > MAX_STOCK) {
            throw new IllegalStateException("Invalid inventory stock.");
        }
        if (quantity < 1 || quantity > 99) {
            throw new IllegalStateException("Invalid order quantity.");
        }
        final long next;
        try {
            next = restore ? Math.addExact(current, quantity)
                           : Math.subtractExact(current, quantity);
        } catch (ArithmeticException overflow) {
            throw new IllegalStateException("Stock arithmetic exceeded limits.", overflow);
        }
        if (next < 0) {
            throw new IllegalStateException("Insufficient stock for order confirmation.");
        }
        if (next > MAX_STOCK) {
            throw new IllegalStateException("Restoring stock would exceed the inventory limit.");
        }
        return next;
    }

    /** Simple guidance; never prints user tokens, customer address or credentials. */
    public static String friendlyError(Throwable error) {
        String raw = error == null || error.getMessage() == null
                ? "" : error.getMessage();
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("permission_denied") || lower.contains("permission denied")) {
            return "Update denied. Check admin login and Firestore security rules.";
        }
        if (lower.contains("unavailable") || lower.contains("network") || lower.contains("offline")) {
            return "Network unavailable. Reconnect and check the order before retrying.";
        }
        if (lower.contains("aborted") || lower.contains("conflict")) {
            return "Order changed while processing. Refresh its status before retrying.";
        }
        if (lower.contains("insufficient stock") || lower.contains("inventory limit")
                || lower.contains("invalid inventory stock")) {
            return "Stock update rejected: " + (raw.length() > 140 ? raw.substring(0, 140) : raw);
        }
        return "Update failed. Check the order and connection before trying again.";
    }
}
