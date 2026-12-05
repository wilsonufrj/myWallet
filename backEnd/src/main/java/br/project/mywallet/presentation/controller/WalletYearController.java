package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.dto.WalletYearDTO;
import br.project.mywallet.application.walletyear.query.WalletYearQuery;
import br.project.mywallet.application.walletyear.usecase.WalletYearUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/wallet-year")
public class WalletYearController {
    private final WalletYearQuery query;
    private final WalletYearUseCase useCase;

    public WalletYearController(WalletYearQuery query, WalletYearUseCase useCase) {
        this.query = query;
        this.useCase = useCase;
    }

    @PostMapping
    public ResponseEntity<WalletYearDTO> create(@RequestBody WalletYearDTO dto) {
        return ResponseEntity.ok(useCase.create(dto));
    }

    @GetMapping("/{uuid}")
    public ResponseEntity<WalletYearDTO> findByUuid(@PathVariable UUID uuid) {
        return ResponseEntity.ok(query.findByUuid(uuid));
    }

    @GetMapping
    public ResponseEntity<List<WalletYearDTO>> findAll(@RequestParam UUID walletUuid) {
        return ResponseEntity.ok(query.findAll(walletUuid));
    }
}
