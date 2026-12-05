package br.project.mywallet.presentation.controller;

import java.util.UUID;
import br.project.mywallet.application.dto.MonthDTO;
import br.project.mywallet.application.dto.MonthBalanceDTO;
import br.project.mywallet.application.month.query.MonthBalanceQuery;
import br.project.mywallet.application.dto.CreditCardInvoiceDTO;
import br.project.mywallet.application.creditcard.query.CreditCardQuery;
import br.project.mywallet.application.month.query.MonthQuery;
import br.project.mywallet.application.month.usecase.MonthUseCase;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/month")
public class MonthController {
    private final MonthQuery query;
    private final MonthUseCase useCase;
    private final CreditCardQuery creditCards;
    private final MonthBalanceQuery balances;

    public MonthController(MonthQuery query, MonthUseCase useCase, CreditCardQuery creditCards,
            MonthBalanceQuery balances) {
        this.query = query;
        this.useCase = useCase;
        this.creditCards = creditCards;
        this.balances = balances;
    }

    @PostMapping
    public ResponseEntity<MonthDTO> create(@RequestBody MonthDTO dto) {
        return ResponseEntity.ok(useCase.create(dto));
    }

    @PutMapping("/{uuid}")
    public ResponseEntity<MonthDTO> update(@PathVariable UUID uuid, @RequestBody MonthDTO dto) {
        return ResponseEntity.ok(useCase.update(uuid, dto));
    }

    @DeleteMapping("/{uuid}")
    public ResponseEntity<Void> delete(@PathVariable UUID uuid) {
        useCase.delete(uuid);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{uuid}")
    public ResponseEntity<MonthDTO> findByUuid(@PathVariable UUID uuid) {
        return ResponseEntity.ok(query.findByUuid(uuid));
    }

    @GetMapping
    public ResponseEntity<List<MonthDTO>> findAll() {
        return ResponseEntity.ok(query.findAll());
    }

    @GetMapping("/{uuid}/credit-card-invoices")
    public ResponseEntity<List<CreditCardInvoiceDTO>> findCreditCardInvoices(@PathVariable UUID uuid) {
        return ResponseEntity.ok(creditCards.findInvoicesForMonth(uuid));
    }

    @GetMapping("/{uuid}/balance")
    public ResponseEntity<MonthBalanceDTO> findBalance(@PathVariable UUID uuid) {
        return ResponseEntity.ok(balances.findByMonthUuid(uuid));
    }
}
