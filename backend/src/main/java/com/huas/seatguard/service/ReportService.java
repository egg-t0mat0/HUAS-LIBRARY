package com.huas.seatguard.service;

import com.huas.seatguard.common.ApiException;
import com.huas.seatguard.domain.Reservation;
import com.huas.seatguard.domain.ReservationStatus;
import com.huas.seatguard.dto.Dtos;
import com.huas.seatguard.repository.ReservationRepository;
import com.huas.seatguard.repository.SeatRepository;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class ReportService {
    private final ReservationRepository reservationRepository;
    private final SeatRepository seatRepository;
    private final Clock clock;

    public ReportService(ReservationRepository reservationRepository, SeatRepository seatRepository, Clock clock) {
        this.reservationRepository = reservationRepository;
        this.seatRepository = seatRepository;
        this.clock = clock;
    }

    public record Bucket(LocalDate start, LocalDate end, String label) {}

    private List<Bucket> buckets(String granularity, LocalDate from, LocalDate to) {
        String g = granularity == null ? "DAY" : granularity.toUpperCase(Locale.ROOT);
        if (!List.of("DAY", "WEEK", "MONTH").contains(g)) {
            throw ApiException.badRequest("统计粒度只能是 DAY、WEEK 或 MONTH");
        }
        if (from == null || to == null) {
            throw ApiException.badRequest("请选择统计开始日期和结束日期");
        }
        if (to.isBefore(from)) {
            throw ApiException.badRequest("结束日期不能早于开始日期");
        }
        if (from.plusDays(800).isBefore(to)) {
            throw ApiException.badRequest("单次统计范围最多 800 天");
        }
        List<Bucket> result = new ArrayList<>();
        DateTimeFormatter day = DateTimeFormatter.ISO_LOCAL_DATE;
        if ("DAY".equals(g)) {
            for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
                result.add(new Bucket(d, d, d.format(day)));
            }
        } else if ("WEEK".equals(g)) {
            LocalDate cursor = from.with(DayOfWeek.MONDAY);
            while (!cursor.isAfter(to)) {
                LocalDate end = cursor.plusDays(6);
                result.add(new Bucket(cursor, end, cursor.format(day) + "～" + end.format(day)));
                cursor = cursor.plusWeeks(1);
            }
        } else {
            YearMonth cursor = YearMonth.from(from);
            YearMonth last = YearMonth.from(to);
            while (!cursor.isAfter(last)) {
                LocalDate s = cursor.atDay(1);
                LocalDate e = cursor.atEndOfMonth();
                result.add(new Bucket(s, e, cursor.toString()));
                cursor = cursor.plusMonths(1);
            }
        }
        return result;
    }

    @Transactional(readOnly = true)
    public Dtos.ReportResponse report(String granularity, LocalDate from, LocalDate to) {
        List<Bucket> buckets = buckets(granularity, from, to);
        List<Reservation> all = reservationRepository.findAll();
        LocalDateTime now = LocalDateTime.now(clock);
        int seatCount = (int) seatRepository.countByMaintenanceFalse();
        List<Dtos.ReportRow> rows = new ArrayList<>();
        for (Bucket b : buckets) {
            long successful = 0;
            long endedSessions = 0;
            double durationSeconds = 0;
            long due = 0, checkedIn = 0, noShow = 0, cancelled = 0, created = 0;
            for (Reservation r : all) {
                // Usage sessions are attributed by their ending date, per the agreed metric draft.
                if (r.getCheckinAt() != null && r.getEndedAt() != null
                        && inBucket(r.getEndedAt().toLocalDate(), b)) {
                    successful++;
                    endedSessions++;
                    long seconds = Math.max(0, Duration.between(r.getCheckinAt(), r.getEndedAt()).getSeconds()
                            - r.getTotalLeaveSeconds());
                    durationSeconds += seconds;
                }
                // A reservation becomes part of the "due" denominator once its check-in window has ended.
                boolean dueNow = !r.getStartTime().plusMinutes(r.getCheckinWindowMinutes()).isAfter(now);
                if (dueNow && r.getStatus() != ReservationStatus.CANCELLED
                        && inBucket(r.getStartTime().toLocalDate(), b)) {
                    due++;
                    if (r.getCheckinAt() != null) {
                        checkedIn++;
                    }
                    if (r.getStatus() == ReservationStatus.NO_SHOW) {
                        noShow++;
                    }
                }
                if (inBucket(r.getCreatedAt().toLocalDate(), b)) {
                    created++;
                    if (r.getStatus() == ReservationStatus.CANCELLED) {
                        cancelled++;
                    }
                }
            }
            double turnover = seatCount == 0 ? 0 : (double) successful / seatCount;
            double checkinRate = due == 0 ? 0 : (double) checkedIn / due;
            double noShowRate = due == 0 ? 0 : (double) noShow / due;
            double cancelRate = created == 0 ? 0 : (double) cancelled / created;
            double avgMinutes = endedSessions == 0 ? 0 : durationSeconds / 60.0 / endedSessions;
            rows.add(new Dtos.ReportRow(b.start(), b.end(), b.label(), successful, round4(turnover),
                    due, checkedIn, round4(checkinRate), noShow, round4(noShowRate),
                    cancelled, created, round4(cancelRate), endedSessions, round2(avgMinutes)));
        }
        return new Dtos.ReportResponse(granularity == null ? "DAY" : granularity.toUpperCase(Locale.ROOT),
                from, to, seatCount, now, rows);
    }

    private boolean inBucket(LocalDate d, Bucket b) {
        return !d.isBefore(b.start()) && !d.isAfter(b.end());
    }

    private double round2(double v) { return Math.round(v * 100.0) / 100.0; }
    private double round4(double v) { return Math.round(v * 10000.0) / 10000.0; }

    @Transactional(readOnly = true)
    public byte[] exportExcel(String granularity, LocalDate from, LocalDate to) {
        Dtos.ReportResponse resp = report(granularity, from, to);
        try (Workbook wb = new XSSFWorkbook(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet s = wb.createSheet("使用统计");
            CellStyle head = wb.createCellStyle();
            Font hf = wb.createFont();
            hf.setBold(true);
            hf.setColor(IndexedColors.WHITE.getIndex());
            head.setFont(hf);
            head.setFillForegroundColor(IndexedColors.DARK_BLUE.getIndex());
            head.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            head.setAlignment(HorizontalAlignment.CENTER);
            String[] headers = {"统计周期", "开始日期", "结束日期", "座位周转率(次/座)", "签到率", "爽约率",
                    "平均在座时长(分钟)", "取消率", "成功签到使用次数", "应签到预约数", "已签到预约数",
                    "爽约数", "开始前主动取消数", "全部新建预约数", "已结束使用记录数"};
            Row titleRow = s.createRow(0);
            titleRow.createCell(0).setCellValue("座位管家使用统计报表");
            Row sub = s.createRow(1);
            sub.createCell(0).setCellValue("粒度：" + resp.granularity() + "；范围：" + from + " 至 " + to
                    + "；可预约座位数（不含维修）：" + resp.availableSeatCount() + "；生成时间：" + resp.generatedAt());
            Row h = s.createRow(2);
            for (int i = 0; i < headers.length; i++) {
                Cell c = h.createCell(i);
                c.setCellValue(headers[i]);
                c.setCellStyle(head);
            }
            int rowIdx = 3;
            for (Dtos.ReportRow r : resp.rows()) {
                Row row = s.createRow(rowIdx++);
                int col = 0;
                row.createCell(col++).setCellValue(r.label());
                row.createCell(col++).setCellValue(r.periodStart().toString());
                row.createCell(col++).setCellValue(r.periodEnd().toString());
                row.createCell(col++).setCellValue(r.seatTurnoverRate());
                row.createCell(col++).setCellValue(r.checkinRate());
                row.createCell(col++).setCellValue(r.noShowRate());
                row.createCell(col++).setCellValue(r.avgSeatDurationMinutes());
                row.createCell(col++).setCellValue(r.cancelRate());
                row.createCell(col++).setCellValue(r.successfulCheckins());
                row.createCell(col++).setCellValue(r.dueReservations());
                row.createCell(col++).setCellValue(r.checkedInReservations());
                row.createCell(col++).setCellValue(r.noShows());
                row.createCell(col++).setCellValue(r.cancelledBeforeStart());
                row.createCell(col++).setCellValue(r.allReservations());
                row.createCell(col).setCellValue(r.endedSessions());
            }
            for (int i = 0; i < headers.length; i++) s.autoSizeColumn(i);
            Sheet note = wb.createSheet("口径说明");
            String[] notes = {
                    "统计时区：Asia/Shanghai；日/周/月为自然周期，周从周一开始。",
                    "座位周转率 = 统计期内成功签到的已结束使用次数 ÷ 当前可预约座位数（不含维修）。",
                    "签到率 = 已签到预约数 ÷ 应签到预约数；爽约率 = 超时未签到自动取消数 ÷ 同一应签到分母。",
                    "应签到预约数：开始时间落在周期内、签到时间窗已结束且不是开始前主动取消的预约。",
                    "平均在座时长 = 已结束使用记录的（结束时间−签到时间−已登记暂离秒数）算术平均，单位分钟。",
                    "取消率 = 开始前主动取消数 ÷ 统计周期内新建的全部预约数。",
                    "使用记录按结束时间归属周期；签到率/爽约率按预约开始时间归属周期。",
                    "页面与导出使用同一份报告计算结果；源数据为本地演示数据。"
            };
            for (int i = 0; i < notes.length; i++) note.createRow(i).createCell(0).setCellValue(notes[i]);
            note.setColumnWidth(0, 130 * 256);
            wb.write(out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new IllegalStateException("导出 Excel 失败", e);
        }
    }

    @Transactional(readOnly = true)
    public byte[] exportCsv(String granularity, LocalDate from, LocalDate to) {
        Dtos.ReportResponse resp = report(granularity, from, to);
        StringBuilder sb = new StringBuilder("\uFEFF");
        sb.append("统计周期,开始日期,结束日期,座位周转率(次/座),签到率,爽约率,平均在座时长(分钟),取消率,"
                + "成功签到使用次数,应签到预约数,已签到预约数,爽约数,开始前主动取消数,全部新建预约数,已结束使用记录数\r\n");
        for (Dtos.ReportRow r : resp.rows()) {
            sb.append(csv(r.label())).append(',').append(r.periodStart()).append(',').append(r.periodEnd()).append(',')
                    .append(r.seatTurnoverRate()).append(',').append(r.checkinRate()).append(',')
                    .append(r.noShowRate()).append(',').append(r.avgSeatDurationMinutes()).append(',')
                    .append(r.cancelRate()).append(',').append(r.successfulCheckins()).append(',')
                    .append(r.dueReservations()).append(',').append(r.checkedInReservations()).append(',')
                    .append(r.noShows()).append(',').append(r.cancelledBeforeStart()).append(',')
                    .append(r.allReservations()).append(',').append(r.endedSessions()).append("\r\n");
        }
        return sb.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8);
    }

    private String csv(String value) {
        if (value == null) return "";
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
