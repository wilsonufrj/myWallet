package br.project.mywallet.infrastructure.scheduling;

import br.project.mywallet.application.walletyear.usecase.WalletProjectionProcessor;
import br.project.mywallet.infrastructure.persistence.IWalletRepository;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
@ConditionalOnProperty(name = "mywallet.projection.enabled", havingValue = "true", matchIfMissing = true)
public class WalletProjectionScheduler {
    private static final Logger log = LoggerFactory.getLogger(WalletProjectionScheduler.class);
    private final IWalletRepository wallets;
    private final WalletProjectionProcessor processor;

    public WalletProjectionScheduler(IWalletRepository wallets, WalletProjectionProcessor processor) {
        this.wallets = wallets;
        this.processor = processor;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(cron = "${mywallet.projection.cron:0 0 0 * * *}", zone = "America/Sao_Paulo")
    public void process() {
        for (UUID wallet : wallets.findAllUuids()) {
            run(wallet, "calendar", () -> processor.ensureProjection(wallet));
            run(wallet, "installments", () -> processor.propagateInstallments(wallet));
            run(wallet, "recurring transactions", () -> processor.populateRecurring(wallet));
        }
    }

    private void run(UUID wallet, String stage, Runnable action) {
        try {
            action.run();
        } catch (RuntimeException ex) {
            log.error("Projection {} processing failed for wallet {}; retrying next run", stage, wallet, ex);
        }
    }
}
