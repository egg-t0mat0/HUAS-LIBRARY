package com.huas.seatguard;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.UserRepository;
import com.huas.seatguard.service.AuthService;
import com.huas.seatguard.service.HotPeriodService;
import com.huas.seatguard.service.NotificationService;
import com.huas.seatguard.service.ReservationService;
import com.huas.seatguard.service.SeatQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Import(TestClockConfig.class)
class MinimalLoopIntegrationTest {
    @Autowired AuthService authService;
    @Autowired ReservationService reservationService;
    @Autowired SeatQueryService seatQueryService;
    @Autowired NotificationService notificationService;
    @Autowired UserRepository userRepository;
    @Autowired MutableClock clock;
    @Autowired HotPeriodService hotPeriodService;

    private Dtos.ReservationView makeBooking(Dtos.SeatView seat, LocalDateTime start, LocalDateTime end) {
        return reservationService.create(login().user().id(), new Dtos.CreateReservationRequest(seat.id(), start, end));
    }

    private Dtos.LoginResponse login() {
        return authService.login("202514060320", "Student@123");
    }

    @Test
    void coreLoopFromReservationToRelease() {
        clock.set(LocalDateTime.of(2026, 12, 24, 9, 0));
        Dtos.LoginResponse login = login();
        Long userId = login.user().id();
        assertEquals("STUDENT", login.user().role());

        LocalDateTime start = LocalDateTime.of(2026, 12, 24, 10, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 24, 10, 30);
        Dtos.SeatView seat = seatQueryService.list(2, null, null, start, end).stream()
                .filter(Dtos.SeatView::bookableForRange).findFirst().orElseThrow();

        Dtos.ReservationView created = reservationService.create(userId, new Dtos.CreateReservationRequest(seat.id(), start, end));
        assertEquals("PENDING_CHECKIN", created.status());
        assertEquals(start.plusMinutes(15), created.checkinDueAt());
        assertTrue(created.canCancel());
        assertFalse(created.canCheckin());

        // Cannot check in before the start time, and the wrong seat must be rejected.
        ApiException tooEarly = assertThrows(ApiException.class,
                () -> reservationService.checkIn(userId, created.id(), "SEAT:" + seat.seatCode()));
        assertTrue(tooEarly.getMessage().contains("还未到"));

        clock.set(start);
        ApiException wrongSeat = assertThrows(ApiException.class,
                () -> reservationService.checkIn(userId, created.id(), "SEAT:9F-999"));
        assertTrue(wrongSeat.getMessage().contains("不一致"));

        Dtos.ReservationView checkedIn = reservationService.checkIn(userId, created.id(), "SEAT:" + seat.seatCode());
        assertEquals("IN_USE", checkedIn.status());
        assertEquals("ONLINE", checkedIn.checkinMethod());

        clock.advanceMinutes(5);
        Dtos.ReservationView onLeave = reservationService.temporaryLeave(userId, created.id());
        assertEquals("TEMPORARY_LEAVE", onLeave.status());
        assertEquals(1, onLeave.tempLeaveCount());
        assertEquals(clock.instant().atZone(clock.getZone()).toLocalDateTime().plusMinutes(15), onLeave.leaveDeadline());

        clock.advanceMinutes(5);
        Dtos.ReservationView returned = reservationService.returnFromLeave(userId, created.id());
        assertEquals("IN_USE", returned.status());

        clock.advanceMinutes(2);
        Dtos.ReservationView onLeave2 = reservationService.temporaryLeave(userId, created.id());
        assertEquals(2, onLeave2.tempLeaveCount());
        clock.advanceMinutes(3);
        reservationService.returnFromLeave(userId, created.id());
        ApiException noMoreLeave = assertThrows(ApiException.class,
                () -> reservationService.temporaryLeave(userId, created.id()));
        assertTrue(noMoreLeave.getMessage().contains("最多可暂离"));

        clock.advanceMinutes(5);
        Dtos.ReservationView ended = reservationService.endUse(userId, created.id());
        assertEquals("COMPLETED", ended.status());
        assertNotNull(ended.endedAt());
        assertTrue(ended.endedAt().isAfter(ended.startTime()));
        assertTrue(seatQueryService.list(2, null, null, start, end).stream()
                .filter(s -> s.id().equals(seat.id())).findFirst().orElseThrow().bookableForRange());
        assertTrue(notificationService.listFor(userId).items().stream()
                .anyMatch(n -> "CHECKIN_SUCCESS".equals(n.type())));
    }

    @Test
    void noShowAutomaticallyReleasesAndDeductsCredit() {
        clock.set(LocalDateTime.of(2026, 12, 24, 11, 0));
        Long userId = login().user().id();
        LocalDateTime start = LocalDateTime.of(2026, 12, 24, 12, 0);
        LocalDateTime end = LocalDateTime.of(2026, 12, 24, 12, 30);
        Dtos.SeatView seat = seatQueryService.list(3, null, null, start, end).stream()
                .filter(Dtos.SeatView::bookableForRange).findFirst().orElseThrow();
        reservationService.create(userId, new Dtos.CreateReservationRequest(seat.id(), start, end));
        clock.set(LocalDateTime.of(2026, 12, 24, 12, 15));
        assertEquals(0, reservationService.releaseOverdueNoShows(), "at the inclusive deadline no-show must not be released");
        clock.advanceSeconds(1);
        assertEquals(1, reservationService.releaseOverdueNoShows());
        Dtos.ReservationView after = reservationService.list(userId).stream()
                .filter(r -> r.seatId().equals(seat.id()) && r.status().equals("NO_SHOW")).findFirst().orElseThrow();
        assertEquals(5, after.creditDeducted());
        assertTrue(seatQueryService.list(3, null, null, start, end).stream()
                .filter(s -> s.id().equals(seat.id())).findFirst().orElseThrow().bookableForRange());
        User user = userRepository.findById(userId).orElseThrow();
        assertEquals(95, user.getCreditScore());
        assertTrue(notificationService.listFor(userId).items().stream()
                .anyMatch(n -> "NO_SHOW_RELEASE".equals(n.type())));
    }

    @Test
    void lowCreditStudentCannotBookHotPeriod() {
        clock.set(LocalDateTime.of(2026, 12, 24, 13, 0));
        Dtos.LoginResponse low = authService.login("202514060322", "Student@123");
        Dtos.SeatView seat = seatQueryService.list(4, null, null,
                LocalDateTime.of(2026, 12, 24, 19, 0), LocalDateTime.of(2026, 12, 24, 19, 30)).stream()
                .filter(Dtos.SeatView::bookableForRange).findFirst().orElseThrow();
        ApiException ex = assertThrows(ApiException.class, () -> reservationService.create(low.user().id(),
                new Dtos.CreateReservationRequest(seat.id(),
                        LocalDateTime.of(2026, 12, 24, 19, 0), LocalDateTime.of(2026, 12, 24, 19, 30))));
        assertTrue(ex.getMessage().contains("热门时段"));
        assertTrue(hotPeriodService.list().size() >= 2);
    }
}
