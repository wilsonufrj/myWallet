package br.project.mywallet.application.transactions.usecase;

import java.util.UUID;
import br.project.mywallet.application.transactions.query.TransactionQuery;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.presentation.exception.ResourceNotFoundException;
import br.project.mywallet.domain.model.Transaction;
import br.project.mywallet.infrastructure.mappers.TransactionMapper;
import br.project.mywallet.infrastructure.persistence.ITransactionRepository;
import br.project.mywallet.support.TestData;
import br.project.mywallet.support.MapperConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@SpringJUnitConfig(MapperConfig.class)
@ExtendWith(MockitoExtension.class)
class TransactionUseCaseTest {
    @Mock private ITransactionRepository repository;
    @Mock private TransactionQuery query;
    @Mock private MonthQuery parentQuery;
    @Autowired private TransactionMapper mapper;
    @Mock private br.project.mywallet.application.wallet.usecase.WalletWriteLock locks;
    @Mock private br.project.mywallet.infrastructure.persistence.IRecurringOccurrenceRepository occurrences;
    @Mock private br.project.mywallet.application.creditcard.query.CreditCardQuery cards;
    @Mock private TransactionInstallmentCreator installments;
    private TransactionUseCase useCase;

    @BeforeEach
    void setUp() {
        useCase = new TransactionUseCase(repository, mapper, query, parentQuery, locks, occurrences, cards, org.mockito.Mockito.mock(br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceLifecycle.class), installments);
    }

    @Test
    void create_WhenInstallmentsRequested_ShouldGenerateScheduleAndReturnFirstInstallment() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        dto.setInstallments(3);
        var first = TestData.transaction();
        first.setAmount(new java.math.BigDecimal("40.00"));
        first.setInstallments(3);
        first.setInstallmentGroupUuid(UUID.randomUUID());
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(source.getMonth());
        when(installments.create(any())).thenReturn(first);

        var result = useCase.create(dto);

        assertEquals(first.getUuid(), result.getUuid());
        assertEquals(first.getAmount(), result.getAmount());
        assertEquals(first.getInstallmentGroupUuid(), result.getInstallmentGroupUuid());
        var order = inOrder(locks, parentQuery, installments);
        order.verify(locks).forMonth(dto.getMonth().getUuid());
        order.verify(parentQuery).getByUuid(dto.getMonth().getUuid());
        order.verify(installments).create(any());
        verifyNoInteractions(repository);
    }

    @Test
    void create_ShouldPreserveDataAndRelationshipWithoutReusingId() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(source.getMonth());
        when(repository.save(any())).thenAnswer(invocation -> invocation.getArgument(0));
        useCase.create(dto);
        var captor = ArgumentCaptor.forClass(Transaction.class);
        verify(repository).save(captor.capture());
        assertNull(captor.getValue().getId());
        assertNotNull(captor.getValue().getUuid());
        assertNotEquals(dto.getUuid(), captor.getValue().getUuid());
        assertEquals(dto.getMonth().getUuid(), captor.getValue().getMonth().getUuid());
        assertFalse(captor.getValue().getIncome());
        assertEquals("Wilson", captor.getValue().getResponsiblePerson());
        assertEquals(dto.getBank(), captor.getValue().getBank());
    }

    @Test
    void create_WhenInvalid_ShouldNotSave() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        dto.setResponsiblePerson(" ");
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(source.getMonth());
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void update_ShouldPreserveIdentityAndApplyChanges() {
        var entity = TestData.transaction();
        var originalUuid = entity.getUuid();
        var dto = mapper.toDTO(entity);
        dto.setUuid(UUID.randomUUID());
        dto.setIncome(true);
        dto.setResponsiblePerson("Gabrielle");
        when(query.getByUuid(entity.getUuid())).thenReturn(entity);
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(entity.getMonth());
        when(repository.save(entity)).thenReturn(entity);
        useCase.update(entity.getUuid(), dto);
        assertTrue(entity.getIncome());
        assertEquals("Gabrielle", entity.getResponsiblePerson());
        assertEquals(originalUuid, entity.getUuid());
        verify(repository).save(entity);
    }

    @Test
    void delete_WhenPresent_ShouldDeleteExistingEntity() {
        var entity = TestData.transaction();
        when(query.getByUuid(entity.getUuid())).thenReturn(entity);
        useCase.delete(entity.getUuid());
        verify(repository).delete(entity);
    }

    @Test
    void delete_WhenMissing_ShouldThrowException() {
        when(query.getByUuid(UUID.fromString("00000000-0000-4000-8000-000000000099"))).thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.delete(UUID.fromString("00000000-0000-4000-8000-000000000099")));
        verifyNoInteractions(repository);
    }

    @Test
    void create_WhenParentMissing_ShouldThrowException() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        when(parentQuery.getByUuid(dto.getMonth().getUuid()))
                .thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void create_WhenParentNotProvided_ShouldReject() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        dto.setMonth(null);
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository, parentQuery);
    }

    @Test
    void create_WhenCardProvided_ShouldResolveCardAndMaintainBothSides() {
        var source = TestData.transaction();
        var card = new br.project.mywallet.domain.model.CreditCard();
        card.setWallet(source.getMonth().getWallet());
        card.setBank(source.getBank());
        card.setPaymentDay(10);
        card.setCreditLimit(new java.math.BigDecimal("1000.00"));
        var dto = mapper.toDTO(source);
        dto.setCreditCardUuid(card.getUuid());
        dto.setPaymentMethod(br.project.mywallet.domain.enums.PaymentMethod.CARD);
        dto.setTransactionType(br.project.mywallet.domain.enums.TransactionType.CREDIT);
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(source.getMonth());
        when(cards.getByUuid(card.getUuid())).thenReturn(card);
        when(repository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        var created = useCase.create(dto);
        assertEquals(card.getUuid(), created.getCreditCardUuid());
        assertEquals(created.getUuid(), card.getTransactions().get(0).getUuid());
    }

    @Test
    void create_WhenCardIsForeign_ShouldRejectWithoutSaving() {
        var source = TestData.transaction();
        var dto = mapper.toDTO(source);
        dto.setCreditCardUuid(UUID.randomUUID());
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(source.getMonth());
        when(cards.getByUuid(dto.getCreditCardUuid())).thenThrow(new ResourceNotFoundException("Missing"));
        assertThrows(ResourceNotFoundException.class, () -> useCase.create(dto));
        verifyNoInteractions(repository);
    }

    @Test
    void delete_WhenCardPurchase_ShouldRemoveItFromCard() {
        var entity = TestData.transaction();
        var card = new br.project.mywallet.domain.model.CreditCard();
        entity.setCreditCard(card);
        entity.attachToCreditCard();
        when(query.getByUuid(entity.getUuid())).thenReturn(entity);
        useCase.delete(entity.getUuid());
        assertTrue(card.getTransactions().isEmpty());
        verify(repository).delete(entity);
    }

    @Test
    void create_WhenCardLimitIsInsufficient_ShouldRejectBeforeSaving() {
        var source = TestData.transaction();
        var card = new br.project.mywallet.domain.model.CreditCard();
        card.setWallet(source.getMonth().getWallet());
        card.setBank(source.getBank());
        card.setPaymentDay(10);
        card.setCreditLimit(new java.math.BigDecimal("100.00"));
        var dto = mapper.toDTO(source);
        dto.setCreditCardUuid(card.getUuid());
        dto.setPaymentMethod(br.project.mywallet.domain.enums.PaymentMethod.CARD);
        dto.setTransactionType(br.project.mywallet.domain.enums.TransactionType.CREDIT);
        when(parentQuery.getByUuid(dto.getMonth().getUuid())).thenReturn(source.getMonth());
        when(cards.getByUuid(card.getUuid())).thenReturn(card);
        assertThrows(IllegalArgumentException.class, () -> useCase.create(dto));
        assertTrue(card.getTransactions().isEmpty());
        verifyNoInteractions(repository);
    }
}
