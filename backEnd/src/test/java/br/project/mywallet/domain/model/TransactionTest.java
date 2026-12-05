package br.project.mywallet.domain.model;

import br.project.mywallet.domain.enums.RecurringCategory;
import br.project.mywallet.domain.enums.Status;
import br.project.mywallet.support.TestData;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class TransactionTest {
    @Test
    void copyTo_ShouldPreserveValuesWithIndependentIdentityAndRelationships() {
        var source = TestData.transaction();
        source.setStatus(Status.PAID);
        source.setInstallments(3);
        source.setInstallmentNumber(2);
        source.setInstallmentGroupUuid(UUID.randomUUID());
        source.setCreditCard(new CreditCard());
        source.setRecurringCategory(RecurringCategory.FIXED_EXPENSE);
        source.setRecurringOccurrence(new RecurringOccurrence());
        var target = TestData.month();
        target.setName("JANUARY");
        target.setYear(2027);

        var copy = source.copyTo(target);

        assertNull(copy.getId());
        assertNotEquals(source.getUuid(), copy.getUuid());
        assertSame(target, copy.getMonth());
        assertEquals(source.getDate(), copy.getDate());
        assertEquals(source.getDescription(), copy.getDescription());
        assertEquals(source.getAmount(), copy.getAmount());
        assertEquals(3, copy.getInstallments());
        assertEquals(2, copy.getInstallmentNumber());
        assertEquals(source.getIncome(), copy.getIncome());
        assertEquals(source.getBank(), copy.getBank());
        assertEquals(source.getPaymentMethod(), copy.getPaymentMethod());
        assertEquals(Status.PAID, copy.getStatus());
        assertEquals(source.getResponsiblePerson(), copy.getResponsiblePerson());
        assertEquals(source.getTransactionType(), copy.getTransactionType());
        assertNull(copy.getCreditCard());
        assertNull(copy.getRecurringOccurrence());
        assertNull(copy.getRecurringCategory());
        assertNull(copy.getInstallmentGroupUuid());
        assertNotNull(source.getId());
        assertNotSame(target, source.getMonth());
        assertNotNull(source.getCreditCard());
        assertNotNull(source.getRecurringOccurrence());
        assertNotNull(source.getInstallmentGroupUuid());
    }

    @Test
    void copyTo_WhenTargetIsInSameWallet_ShouldReject() {
        var source = TestData.transaction();
        var target = TestData.month();
        target.setWallet(source.getMonth().getWallet());
        assertThrows(IllegalArgumentException.class, () -> source.copyTo(target));
    }

    @Test
    void copyTo_WhenTargetIsMissing_ShouldReject() {
        assertThrows(IllegalArgumentException.class, () -> TestData.transaction().copyTo(null));
    }
}
