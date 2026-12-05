package br.project.mywallet.application.month.query;

import java.time.Clock;
import java.time.YearMonth;
import java.time.ZoneId;
import org.springframework.stereotype.Component;

@Component
public class FinancialCalendar {
    private final Clock clock;

    public FinancialCalendar(Clock clock) {
        this.clock = clock.withZone(ZoneId.of("America/Sao_Paulo"));
    }

    public java.time.LocalDate today() { return java.time.LocalDate.now(clock); }

    public YearMonth currentMonth() {
        return YearMonth.now(clock);
    }
}
