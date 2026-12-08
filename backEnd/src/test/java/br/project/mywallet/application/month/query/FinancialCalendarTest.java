package br.project.mywallet.application.month.query;

import java.time.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FinancialCalendarTest {
    @Test
    void currentMonth_ShouldUseSaoPauloMidnightAtYearBoundary() {
        var before = new FinancialCalendar(Clock.fixed(Instant.parse("2027-01-01T02:59:59Z"), ZoneOffset.UTC));
        var after = new FinancialCalendar(Clock.fixed(Instant.parse("2027-01-01T03:00:00Z"), ZoneOffset.UTC));
        assertEquals(YearMonth.of(2026, 12), before.currentMonth());
        assertEquals(YearMonth.of(2027, 1), after.currentMonth());
    }
}
