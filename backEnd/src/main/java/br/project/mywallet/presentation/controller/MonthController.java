package br.project.mywallet.presentation.controller;

import java.util.UUID;
import br.project.mywallet.application.dto.MonthDTO;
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

    public MonthController(MonthQuery query, MonthUseCase useCase) {
        this.query = query;
        this.useCase = useCase;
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
}
