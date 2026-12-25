package com.huas.seatguard.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("!test")
public class ScheduledJobs {
    private static final Logger log = LoggerFactory.getLogger(ScheduledJobs.class);
    private final ReservationService reservationService;
    private final CreditService creditService;
    private final NotificationService notificationService;

    public ScheduledJobs(ReservationService reservationService, CreditService creditService,
                         NotificationService notificationService) {
        this.reservationService = reservationService;
        this.creditService = creditService;
        this.notificationService = notificationService;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void catchUpOnStartup() {
        try {
            creditService.runMonthlyRecovery();
            releaseOverdue();
            sendReminders();
        } catch (Exception e) {
            log.error("startup catch-up failed", e);
        }
    }

    @Scheduled(fixedDelay = 5000, initialDelay = 2000)
    public void releaseOverdue() {
        try {
            int noShows = reservationService.releaseOverdueNoShows();
            int leaves = reservationService.releaseOverdueTempLeaves();
            if (noShows > 0 || leaves > 0) {
                log.info("Auto released: no-shows={}, temp-leave-timeouts={}", noShows, leaves);
            }
        } catch (Exception e) {
            log.error("auto release job failed", e);
        }
    }

    @Scheduled(fixedDelay = 10000, initialDelay = 5000)
    public void sendReminders() {
        try {
            int count = reservationService.sendStartReminders();
            if (count > 0) {
                log.info("Sent {} start reminders", count);
            }
        } catch (Exception e) {
            log.error("start reminder job failed", e);
        }
    }

    @Scheduled(cron = "0 0 * * * *", zone = "Asia/Shanghai")
    public void monthlyRecoveryHourly() {
        try {
            creditService.runMonthlyRecovery();
        } catch (Exception e) {
            log.error("monthly recovery job failed", e);
        }
    }
}
