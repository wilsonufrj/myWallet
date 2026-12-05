package br.project.mywallet.domain.model;

import br.project.mywallet.support.TestData;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WalletYearTest {
    @Test
    void fillMonths_ShouldCreateEveryCalendarMonthOnceIncludingLeapFebruary() {
        var wallet = TestData.wallet();
        var year = wallet.addYear(2028);
        year.fillMonths();
        var uuids = year.getMonths().stream().map(Month::getUuid).toList();
        year.fillMonths();
        assertEquals(12, year.getMonths().size());
        assertEquals(uuids, year.getMonths().stream().map(Month::getUuid).toList());
        assertEquals("JANUARY", year.getMonths().get(0).getName());
        assertEquals("DECEMBER", year.getMonths().get(11).getName());
        assertEquals(29, year.getMonths().get(1).period().lengthOfMonth());
        assertTrue(year.getMonths().stream().allMatch(month -> month.getWalletYear() == year
                && month.getWallet() == wallet && month.getYear() == 2028));
        assertEquals(12, wallet.getMonths().size());
        assertEquals(12, uuids.stream().distinct().count());
    }

    @Test
    void initializeProjection_ShouldStartInCreationYearEvenInDecember() {
        var wallet = TestData.wallet();
        wallet.initializeProjection(2026);
        assertEquals(24, wallet.getMonths().size());
        assertEquals(java.util.List.of(2026, 2027), wallet.getYears().stream().map(WalletYear::getYear).toList());
    }

    @Test
    void create_WhenYearIsMissingOrOutOfRange_ShouldReject() {
        var wallet = TestData.wallet();
        for (Integer invalid : new Integer[]{null, 0, 10000}) {
            assertThrows(IllegalArgumentException.class, () -> new WalletYear(wallet, invalid));
        }
        assertThrows(IllegalArgumentException.class, () -> new WalletYear(null, 2027));
    }

    @Test
    void addMonth_WhenWalletOrYearDoesNotMatch_ShouldReject() {
        var wallet = TestData.wallet();
        var year = wallet.addYear(2027);
        assertThrows(IllegalArgumentException.class, () -> year.addMonth(
                new Month("JANUARY", 2026, wallet, new ArrayList<>())));
        assertThrows(IllegalArgumentException.class, () -> year.addMonth(
                new Month("JANUARY", 2027, TestData.wallet(), new ArrayList<>())));
        year.fillMonths();
        assertThrows(IllegalStateException.class, () -> year.addMonth(
                new Month("JANUARY", 2027, wallet, new ArrayList<>())));
        assertThrows(IllegalStateException.class, () -> wallet.addYear(2027));
    }
}
