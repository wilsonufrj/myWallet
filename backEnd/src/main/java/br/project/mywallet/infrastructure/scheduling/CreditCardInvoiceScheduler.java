package br.project.mywallet.infrastructure.scheduling;

import br.project.mywallet.application.creditcard.usecase.CreditCardInvoiceProcessor;
import br.project.mywallet.infrastructure.persistence.ICreditCardRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@EnableScheduling
public class CreditCardInvoiceScheduler {
    private static final Logger log = LoggerFactory.getLogger(CreditCardInvoiceScheduler.class);
    private final ICreditCardRepository cards;
    private final CreditCardInvoiceProcessor processor;

    public CreditCardInvoiceScheduler(ICreditCardRepository cards, CreditCardInvoiceProcessor processor) {
        this.cards = cards;
        this.processor = processor;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${mywallet.invoices.interval-ms:60000}", initialDelay = 60000)
    public void process() {
        for (var wallet : cards.findWalletsWithCards()) {
            try {
                processor.process(wallet);
            } catch (RuntimeException ex) {
                log.error("Invoice processing failed for wallet {}; retrying next run", wallet, ex);
            }
        }
    }
}
