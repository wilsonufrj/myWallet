package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TransactionInstallmentPlanTest {
    @Test
    void plan_ShouldSplitTotalAcrossYearsAndKeepFutureInstallmentsUnpaid() {
        var source = TestData.transaction();
        source.setDate(LocalDate.of(2027, 12, 31));
        source.getMonth().setYear(2027);
        source.setAmount(new BigDecimal("100.00"));
        source.setInstallments(3);
        source.setStatus(Status.PAID);
        var plan = new TransactionInstallmentPlan(source);

        assertEquals(java.util.List.of(LocalDate.of(2027, 12, 31), LocalDate.of(2028, 1, 31),
                LocalDate.of(2028, 2, 29)), plan.dates());
        var year = new WalletYear(source.getMonth().getWallet(), 2028);
        year.fillMonths();
        var first = plan.createInstallment(0, source.getMonth());
        var second = plan.createInstallment(1, year.getMonths().get(0));
        var third = plan.createInstallment(2, year.getMonths().get(1));

        assertEquals(new BigDecimal("33.34"), first.getAmount());
        assertEquals(new BigDecimal("33.33"), second.getAmount());
        assertEquals(source.getAmount(), first.getAmount().add(second.getAmount()).add(third.getAmount()));
        assertEquals(Status.PAID, first.getStatus());
        assertEquals(Status.UNPAID, second.getStatus());
        assertEquals(Status.UNPAID, third.getStatus());
        assertEquals(first.getInstallmentGroupUuid(), third.getInstallmentGroupUuid());
        assertNotEquals(first.getUuid(), third.getUuid());
        assertEquals(3, third.getInstallmentNumber());
        assertNull(third.getId());
        assertEquals(source.getDescription(), third.getDescription());
    }

    @Test
    void plan_ShouldRetainOriginalDayAfterShortMonth() {
        var source = TestData.transaction();
        source.setDate(LocalDate.of(2026, 1, 31));
        source.getMonth().setName("JANUARY");
        source.setInstallments(3);
        var plan = new TransactionInstallmentPlan(source);
        assertEquals(LocalDate.of(2026, 2, 28), plan.dates().get(1));
        assertEquals(LocalDate.of(2026, 3, 31), plan.dates().get(2));
    }

    @Test
    void plan_WhenTotalCannotCoverInstallmentsOrCountExceedsLimit_ShouldReject() {
        var source = TestData.transaction();
        source.setAmount(new BigDecimal("0.02"));
        source.setInstallments(3);
        assertThrows(IllegalArgumentException.class, () -> new TransactionInstallmentPlan(source));
        source.setAmount(new BigDecimal("120.00"));
        source.setInstallments(121);
        assertThrows(IllegalArgumentException.class, () -> new TransactionInstallmentPlan(source));
    }

    @Test
    void plan_WhenDateDoesNotMatchMonthOrExceedsSupportedYear_ShouldReject() {
        var source = TestData.transaction();
        source.setInstallments(3);
        source.setDate(LocalDate.of(2027, 1, 1));
        assertThrows(IllegalArgumentException.class, () -> new TransactionInstallmentPlan(source));
        source.setDate(LocalDate.of(9999, 12, 31));
        source.getMonth().setYear(9999);
        assertThrows(IllegalArgumentException.class, () -> new TransactionInstallmentPlan(source));
    }

    @Test
    void createInstallment_WhenTargetPeriodOrWalletDiffers_ShouldReject() {
        var source = TestData.transaction();
        source.setInstallments(3);
        var plan = new TransactionInstallmentPlan(source);
        assertThrows(IllegalArgumentException.class, () -> plan.createInstallment(0, TestData.month()));
        var wrongPeriod = new Month("JANUARY", 2027, source.getMonth().getWallet(), new ArrayList<>());
        assertThrows(IllegalArgumentException.class, () -> plan.createInstallment(0, wrongPeriod));
    }
}
