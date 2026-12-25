package com.huas.seatguard.service;

import com.huas.seatguard.domain.CreditRecord;
import com.huas.seatguard.domain.HotPeriod;
import com.huas.seatguard.domain.ReadingArea;
import com.huas.seatguard.domain.Role;
import com.huas.seatguard.domain.Seat;
import com.huas.seatguard.domain.SeatTypes;
import com.huas.seatguard.domain.User;
import com.huas.seatguard.repository.CreditRecordRepository;
import com.huas.seatguard.repository.HotPeriodRepository;
import com.huas.seatguard.repository.ReadingAreaRepository;
import com.huas.seatguard.repository.SeatRepository;
import com.huas.seatguard.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

/**
 * Seeds the demo dataset agreed in Q-12 B (2F–4F, three reading areas, 320 seats)
 * plus local mock-identity users, default rules and two demo hot periods.
 */
@Component
public class DataInitializer implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private final UserRepository userRepository;
    private final ReadingAreaRepository areaRepository;
    private final SeatRepository seatRepository;
    private final CreditRecordRepository creditRecordRepository;
    private final HotPeriodRepository hotPeriodRepository;
    private final ConfigService configService;
    private final Clock clock;

    public DataInitializer(UserRepository userRepository, ReadingAreaRepository areaRepository,
                           SeatRepository seatRepository, CreditRecordRepository creditRecordRepository,
                           HotPeriodRepository hotPeriodRepository, ConfigService configService, Clock clock) {
        this.userRepository = userRepository;
        this.areaRepository = areaRepository;
        this.seatRepository = seatRepository;
        this.creditRecordRepository = creditRecordRepository;
        this.hotPeriodRepository = hotPeriodRepository;
        this.configService = configService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(String... args) {
        LocalDateTime now = LocalDateTime.now(clock);
        String month = YearMonth.now(clock).toString();
        configService.ensureDefaults();
        int initialCredit = configService.getInt(ConfigService.INITIAL_CREDIT);

        boolean createdLow = !userRepository.findByUsername("202514060322").isPresent();
        seedUser("admin", "图书馆管理员", Role.ADMIN, 100, month, now);
        seedUser("staff01", "张老师", Role.ADMIN, 100, month, now);
        seedUser("202514060320", "别海月", Role.STUDENT, initialCredit, month, now);
        seedUser("202514060321", "李同学", Role.STUDENT, initialCredit, month, now);
        seedUser("202514060322", "王同学", Role.STUDENT, 55, month, now);
        seedUser("202514060323", "赵同学", Role.STUDENT, initialCredit, month, now);

        // 申诉审核人员由管理员设置；首次启动时只把主管理员设为默认审核员，其他管理员默认未授权。
        User adminUser = userRepository.findByUsername("admin").orElseThrow();
        if (adminUser.getAppealReviewer() == null) {
            adminUser.setAppealReviewer(true);
            userRepository.save(adminUser);
        }
        User staffUser = userRepository.findByUsername("staff01").orElseThrow();
        if (staffUser.getAppealReviewer() == null) {
            staffUser.setAppealReviewer(false);
            userRepository.save(staffUser);
        }

        if (createdLow) {
            User low = userRepository.findByUsername("202514060322").orElseThrow();
            int balance = 100;
            for (int i = 9; i >= 1; i--) {
                balance -= 5;
                CreditRecord record = new CreditRecord();
                record.setUserId(low.getId());
                record.setSeatCode("DEMO-HISTORY");
                record.setDelta(-5);
                record.setBalanceAfter(balance);
                record.setReason("演示数据：历史超时未签到（爽约）");
                record.setCreatedAt(now.minusDays(i));
                creditRecordRepository.save(record);
            }
        }

        if (areaRepository.count() == 0) {
            saveArea("明德阅览区", 2);
            saveArea("博学阅览区", 3);
            saveArea("致远阅览区", 4);
        }
        List<ReadingArea> areas = areaRepository.findAllByOrderByFloorAsc();
        if (seatRepository.count() == 0) {
            int[] counts = {105, 110, 105};
            List<Seat> seats = new ArrayList<>();
            for (int a = 0; a < areas.size() && a < counts.length; a++) {
                ReadingArea area = areas.get(a);
                for (int i = 1; i <= counts[a]; i++) {
                    Seat seat = new Seat();
                    seat.setArea(area);
                    seat.setSeatCode(String.format("%dF-%03d", area.getFloor(), i));
                    int mod = i % 5;
                    seat.setSeatType(mod == 1 || mod == 2 ? SeatTypes.WINDOW
                            : mod == 3 || mod == 4 ? SeatTypes.POWER : SeatTypes.STANDARD);
                    seat.setMaintenance(false);
                    seats.add(seat);
                }
            }
            seatRepository.saveAll(seats);
        }
        if (hotPeriodRepository.count() == 0) {
            saveHot("早高峰（演示）", LocalTime.of(8, 0), LocalTime.of(10, 0), now);
            saveHot("晚高峰（演示）", LocalTime.of(19, 0), LocalTime.of(21, 0), now);
        }
        log.info("Demo data ready: {} users, {} areas, {} seats, {} hot periods",
                userRepository.count(), areaRepository.count(), seatRepository.count(), hotPeriodRepository.count());
    }

    private void seedUser(String username, String name, Role role, int credit, String month, LocalDateTime now) {
        if (userRepository.findByUsername(username).isPresent()) {
            return;
        }
        User u = new User();
        u.setUsername(username);
        u.setName(name);
        u.setRole(role);
        u.setCreditScore(credit);
        u.setLastRecoveryMonth(month);
        u.setCreatedAt(now);
        userRepository.save(u);
    }

    private void saveArea(String name, int floor) {
        ReadingArea a = new ReadingArea();
        a.setName(name);
        a.setFloor(floor);
        areaRepository.save(a);
    }

    private void saveHot(String name, LocalTime start, LocalTime end, LocalDateTime now) {
        HotPeriod h = new HotPeriod();
        h.setName(name);
        h.setStartTime(start);
        h.setEndTime(end);
        h.setDaysOfWeek("1,2,3,4,5,6,7");
        h.setEnabled(true);
        h.setCreatedAt(now);
        hotPeriodRepository.save(h);
    }
}
