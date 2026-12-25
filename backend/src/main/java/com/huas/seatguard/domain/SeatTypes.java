package com.huas.seatguard.domain;

import java.util.List;

public final class SeatTypes {
    public static final String WINDOW = "靠窗";
    public static final String POWER = "带电源";
    public static final String STANDARD = "普通";
    public static final List<String> ALL = List.of(WINDOW, POWER, STANDARD);

    private SeatTypes() {}
}
