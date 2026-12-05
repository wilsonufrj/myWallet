package br.project.mywallet.domain.model;

import br.project.mywallet.application.month.query.FinancialCalendar;
import br.project.mywallet.support.TestData;
import java.time.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import static org.junit.jupiter.api.Assertions.*;

class MonthTest {
    @ParameterizedTest
    @CsvSource({" Janeiro ,JANUARY", "fevereiro,FEBRUARY", "Março,MARCH", "MARCO,MARCH", "April,APRIL",
            "Maio,MAY", "Junho,JUNE", "Julho,JULY", "Agosto,AUGUST", "Setembro,SEPTEMBER",
            "Outubro,OCTOBER", "Novembro,NOVEMBER", "Dezembro,DECEMBER"})
    void normalizeName_ShouldRecognizeEnglishAndPortuguese(String value, String expected) {
        assertEquals(expected, Month.normalizeName(value));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "Custom period", "JAN", "13"})
    void normalizeName_WhenNotCalendarMonth_ShouldReject(String value) {
        assertThrows(IllegalArgumentException.class, () -> Month.normalizeName(value));
    }

    @Test
    void changePeriod_WhenTransactionsOrOccurrencesExist_ShouldReject() {
        var month = TestData.month();
        month.getTransactions().add(TestData.transaction());
        assertThrows(IllegalStateException.class,
                () -> month.requireEmptyForPeriodChange("JANUARY", 2027, month.getWallet(), false));
        month.getTransactions().clear();
        assertThrows(IllegalStateException.class,
                () -> month.requireEmptyForPeriodChange("JANUARY", 2027, month.getWallet(), true));
        assertDoesNotThrow(() -> month.requireEmptyForPeriodChange("Dezembro", 2026, month.getWallet(), true));
    }

    @Test
    void currentMonth_ShouldUseSaoPauloAtUtcMonthBoundary() {
        var clock = Clock.fixed(Instant.parse("2027-01-01T01:00:00Z"), ZoneOffset.UTC);
        assertEquals(YearMonth.of(2026, 12), new FinancialCalendar(clock).currentMonth());
    }
}
