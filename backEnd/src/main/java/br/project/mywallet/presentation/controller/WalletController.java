package br.project.mywallet.presentation.controller;

import java.util.UUID;
import br.project.mywallet.application.dto.WalletDTO;
import br.project.mywallet.application.wallet.query.WalletQuery;
import br.project.mywallet.application.wallet.usecase.WalletUseCase;
import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wallet")
public class WalletController {
    private final WalletQuery query;
    private final WalletUseCase useCase;

    public WalletController(WalletQuery query, WalletUseCase useCase) {
        this.query = query;
        this.useCase = useCase;
    }

    @PostMapping
    public ResponseEntity<WalletDTO> create(@RequestBody WalletDTO dto) {
        return ResponseEntity.ok(useCase.create(dto));
    }

    @PutMapping("/{uuid}")
    public ResponseEntity<WalletDTO> update(@PathVariable UUID uuid, @RequestBody WalletDTO dto) {
        return ResponseEntity.ok(useCase.update(uuid, dto));
    }

    @DeleteMapping("/{uuid}")
    public ResponseEntity<Void> delete(@PathVariable UUID uuid) {
        useCase.delete(uuid);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{uuid}")
    public ResponseEntity<WalletDTO> findByUuid(@PathVariable UUID uuid) {
        return ResponseEntity.ok(query.findByUuid(uuid));
    }

    @GetMapping
    public ResponseEntity<List<WalletDTO>> findAll() {
        return ResponseEntity.ok(query.findAll());
    }
}
