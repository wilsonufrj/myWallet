package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.dto.GoalDTO;
import br.project.mywallet.application.goal.query.GoalQuery;
import br.project.mywallet.application.goal.usecase.GoalUseCase;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/goal")
public class GoalController {
    private final GoalQuery query;
    private final GoalUseCase useCase;

    public GoalController(GoalQuery query, GoalUseCase useCase) {
        this.query = query;
        this.useCase = useCase;
    }

    @PostMapping
    public ResponseEntity<GoalDTO> create(@RequestBody GoalDTO dto) {
        return ResponseEntity.ok(useCase.create(dto));
    }

    @PutMapping("/{uuid}")
    public ResponseEntity<GoalDTO> update(@PathVariable UUID uuid, @RequestBody GoalDTO dto) {
        return ResponseEntity.ok(useCase.update(uuid, dto));
    }

    @DeleteMapping("/{uuid}")
    public ResponseEntity<Void> delete(@PathVariable UUID uuid) {
        useCase.delete(uuid);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{uuid}")
    public ResponseEntity<GoalDTO> findByUuid(@PathVariable UUID uuid) {
        return ResponseEntity.ok(query.findByUuid(uuid));
    }

    @GetMapping
    public ResponseEntity<List<GoalDTO>> findAll(@RequestParam(required = false) Integer year) {
        return ResponseEntity.ok(query.findAll(year));
    }
}
