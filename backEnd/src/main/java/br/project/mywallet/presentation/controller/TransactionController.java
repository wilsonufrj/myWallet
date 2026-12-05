package br.project.mywallet.presentation.controller;

import java.util.UUID;
import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.application.dto.CloneTransactionsRequest;
import br.project.mywallet.application.transactions.usecase.CloneTransactionsUseCase;
import br.project.mywallet.application.transactions.query.TransactionQuery;
import br.project.mywallet.application.transactions.usecase.TransactionUseCase;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/transaction")
public class TransactionController {
    private final TransactionQuery query;
    private final TransactionUseCase useCase;
    private final CloneTransactionsUseCase cloneUseCase;

    public TransactionController(TransactionQuery query, TransactionUseCase useCase, CloneTransactionsUseCase cloneUseCase) {
        this.query = query;
        this.useCase = useCase;
        this.cloneUseCase = cloneUseCase;
    }

    @PostMapping
    public ResponseEntity<TransactionDTO> create(@RequestBody TransactionDTO dto) {
        return ResponseEntity.ok(useCase.create(dto));
    }

    @PostMapping("/clone")
    public ResponseEntity<List<TransactionDTO>> cloneTransactions(@RequestBody CloneTransactionsRequest request) {
        return ResponseEntity.ok(cloneUseCase.cloneTransactions(request));
    }

    @PutMapping("/{uuid}")
    public ResponseEntity<TransactionDTO> update(@PathVariable UUID uuid, @RequestBody TransactionDTO dto) {
        return ResponseEntity.ok(useCase.update(uuid, dto));
    }

    @DeleteMapping("/{uuid}")
    public ResponseEntity<Void> delete(@PathVariable UUID uuid) {
        useCase.delete(uuid);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{uuid}")
    public ResponseEntity<TransactionDTO> findByUuid(@PathVariable UUID uuid) {
        return ResponseEntity.ok(query.findByUuid(uuid));
    }

    @GetMapping
    public ResponseEntity<List<TransactionDTO>> findAll() {
        return ResponseEntity.ok(query.findAll());
    }
}
