package br.project.mywallet.infrastructure.scheduling;

import br.project.mywallet.application.walletyear.usecase.WalletProjectionProcessor;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.mockito.Mockito.*;

class WalletProjectionSchedulerTest {
    @Test
    void process_WhenOneFinancialStageFails_ShouldStillProcessOtherStagesAndWallets() {
        var wallets = mock(IWalletRepository.class);
        var processor = mock(WalletProjectionProcessor.class);
        var first = UUID.randomUUID();
        var second = UUID.randomUUID();
        when(wallets.findAllUuids()).thenReturn(List.of(first, second));
        doThrow(new IllegalArgumentException("Insufficient credit card limit")).when(processor).propagateInstallments(first);

        new WalletProjectionScheduler(wallets, processor).process();

        var order = inOrder(processor);
        order.verify(processor).ensureProjection(first);
        order.verify(processor).propagateInstallments(first);
        order.verify(processor).populateRecurring(first);
        order.verify(processor).ensureProjection(second);
        order.verify(processor).propagateInstallments(second);
        order.verify(processor).populateRecurring(second);
    }
}
