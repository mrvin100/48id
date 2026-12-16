package io.k48.fortyeightid.operator.internal;

/**
 * Dashboard figures for one operator account: its members and the traffic
 * of its API key and members. Nothing here covers users outside the account.
 */
record OperatorDashboardResponse(
        long totalMembers,
        long activeMembers,
        long pendingMembers,
        long apiKeyCalls,
        long memberActions
) {}
