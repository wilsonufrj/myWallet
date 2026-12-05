package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.dto.RecurringTransactionDTO;
import br.project.mywallet.application.dto.CloneRecurringTransactionsRequest;
import br.project.mywallet.application.recurringtransaction.query.RecurringTransactionQuery;
import br.project.mywallet.application.recurringtransaction.usecase.CloneRecurringTransactionsUseCase;
import br.project.mywallet.application.recurringtransaction.usecase.RecurringTransactionUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/recurring-transaction")
public class RecurringTransactionController {
    private final RecurringTransactionQuery query;
    private final RecurringTransactionUseCase useCase;
    private final CloneRecurringTransactionsUseCase cloneUseCase;

    public RecurringTransactionController(RecurringTransactionQuery query, RecurringTransactionUseCase useCase,
            CloneRecurringTransactionsUseCase cloneUseCase) {
        this.query = query;
        this.useCase = useCase;
        this.cloneUseCase = cloneUseCase;
    }

    @PostMapping
    public ResponseEntity<RecurringTransactionDTO> create(@RequestBody RecurringTransactionDTO dto) {
        return ResponseEntity.ok(useCase.create(dto));
    }

    @PostMapping("/clone")
    public ResponseEntity<List<RecurringTransactionDTO>> cloneRecurringTransactions(
            @RequestBody CloneRecurringTransactionsRequest request) {
        return ResponseEntity.ok(cloneUseCase.cloneRecurringTransactions(request));
    }

    @PutMapping("/{uuid}")
    public ResponseEntity<RecurringTransactionDTO> update(@PathVariable UUID uuid, @RequestBody RecurringTransactionDTO dto) {
        return ResponseEntity.ok(useCase.update(uuid, dto));
    }

    @DeleteMapping("/{uuid}")
    public ResponseEntity<Void> delete(@PathVariable UUID uuid) {
        useCase.delete(uuid);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{uuid}")
    public ResponseEntity<RecurringTransactionDTO> findByUuid(@PathVariable UUID uuid) {
        return ResponseEntity.ok(query.findByUuid(uuid));
    }

    @GetMapping
    public ResponseEntity<List<RecurringTransactionDTO>> findAll(@RequestParam UUID walletUuid) {
        return ResponseEntity.ok(query.findAll(walletUuid));
    }
}
