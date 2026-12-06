package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.support.TestData;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LegacyInstallmentPlanTest {
    @Test
    void plan_ShouldPreserveLegacyInstallmentAmountIdentityAndPayment() {
        var source = TestData.transaction();
        source.setInstallments(3);
        source.setDate(LocalDate.of(2027, 12, 31));
        source.getMonth().setYear(2027);
        source.setStatus(Status.PAID);
        var uuid = source.getUuid();
        var plan = new LegacyInstallmentPlan(source);
        var february = new Month("FEBRUARY", 2028, source.getMonth().getWallet(), new ArrayList<>());

        plan.associate(source, 1);
        var last = plan.createInstallment(3, february);

        assertEquals(new BigDecimal("120.00"), last.getAmount());
        assertEquals(LocalDate.of(2028, 2, 29), last.getDate());
        assertEquals(uuid, source.getUuid());
        assertEquals(Status.PAID, source.getStatus());
        assertEquals(Status.UNPAID, last.getStatus());
        assertTrue(source.isInstallmentScheduleCompleted());
        assertEquals(source.getInstallmentGroupUuid(), last.getInstallmentGroupUuid());
        assertEquals(3, last.getInstallmentNumber());
    }

    @Test
    void plan_WhenFirstSurvivingRecordIsIntermediate_ShouldOnlyContinueToLastInstallment() {
        var source = TestData.transaction();
        source.setInstallments(5);
        source.setInstallmentNumber(3);
        source.setInstallmentGroupUuid(UUID.randomUUID());
        var plan = new LegacyInstallmentPlan(source);
        assertEquals(3, plan.firstNumber());
        assertEquals(5, plan.lastNumber());
        assertEquals(LocalDate.of(2027, 2, 3), plan.date(5));
        assertEquals(source.getInstallmentGroupUuid(), plan.groupUuid());
    }

    @Test
    void matchesUngrouped_ShouldRecognizeManualMonthlyCopyWithoutRequiringSamePaymentStatusOrDay() {
        var source = TestData.transaction();
        source.setInstallments(3);
        var target = TestData.transaction();
        target.setInstallments(3);
        target.setDate(LocalDate.of(2027, 1, 15));
        target.getMonth().setWallet(source.getMonth().getWallet());
        target.getMonth().setYear(2027);
        target.getMonth().setName("JANUARY");
        target.setStatus(Status.PAID);
        var plan = new LegacyInstallmentPlan(source);
        assertTrue(plan.matchesUngrouped(target, 2));
        target.setResponsiblePerson("Someone else");
        assertFalse(plan.matchesUngrouped(target, 2));
    }

    @Test
    void matchesUngrouped_WhenOtherWalletOrExistingGroup_ShouldReject() {
        var source = TestData.transaction();
        source.setInstallments(3);
        var plan = new LegacyInstallmentPlan(source);
        var candidate = TestData.transaction();
        candidate.setInstallments(3);
        assertFalse(plan.matchesUngrouped(candidate, 1));
        candidate.getMonth().setWallet(source.getMonth().getWallet());
        candidate.setInstallmentGroupUuid(UUID.randomUUID());
        assertFalse(plan.matchesUngrouped(candidate, 1));
    }

    @Test
    void setInstallmentGroupUuid_WhenAlreadyAssigned_ShouldPreserveGroupIdentity() {
        var transaction = TestData.transaction();
        var group = UUID.randomUUID();
        transaction.setInstallmentGroupUuid(group);
        transaction.setInstallmentGroupUuid(group);
        assertThrows(IllegalArgumentException.class, () -> transaction.setInstallmentGroupUuid(UUID.randomUUID()));
        assertThrows(IllegalArgumentException.class, () -> transaction.setInstallmentGroupUuid(null));
        assertEquals(group, transaction.getInstallmentGroupUuid());
    }
}
