package com.huas.seatguard.domain;

import java.util.EnumSet;
import java.util.Set;

public enum ReservationStatus {
    PENDING_CHECKIN,
    IN_USE,
    TEMPORARY_LEAVE,
    COMPLETED,
    CANCELLED,
    NO_SHOW,
    TEMP_LEAVE_TIMEOUT,
    ADMIN_RELEASED;

    public static final Set<ReservationStatus> HOLDING = EnumSet.of(PENDING_CHECKIN, IN_USE, TEMPORARY_LEAVE);
    public static final Set<ReservationStatus> USING = EnumSet.of(IN_USE, TEMPORARY_LEAVE);

    public boolean isHolding() {
        return HOLDING.contains(this);
    }

    public boolean isUsing() {
        return USING.contains(this);
    }
}
