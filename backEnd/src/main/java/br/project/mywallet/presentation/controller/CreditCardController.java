package br.project.mywallet.presentation.controller;

import br.project.mywallet.application.creditcard.usecase.CreditCardInvoicePaymentUseCase;
import br.project.mywallet.application.dto.InvoicePaymentRequest;

import br.project.mywallet.application.creditcard.query.CreditCardQuery;
import br.project.mywallet.application.creditcard.usecase.CreditCardUseCase;
import br.project.mywallet.application.dto.AssignCreditCardExpensesRequest;
import br.project.mywallet.application.dto.CreditCardDTO;
import br.project.mywallet.application.dto.CreditCardExpenseRequest;
import br.project.mywallet.application.dto.CreditCardInvoiceDTO;
import br.project.mywallet.application.dto.CreditCardLimitRequest;
import br.project.mywallet.application.dto.TransactionDTO;
import br.project.mywallet.application.dto.UnassignedCreditExpensesDTO;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/credit-card")
public class CreditCardController {
    private final CreditCardInvoicePaymentUseCase payments;
    private final CreditCardQuery query;
    private final CreditCardUseCase useCase;

    public CreditCardController(CreditCardQuery query, CreditCardUseCase useCase,
            CreditCardInvoicePaymentUseCase payments) {
        this.payments = payments;
        this.query = query;
        this.useCase = useCase;
    }

    @PostMapping
    public ResponseEntity<CreditCardDTO> create(@RequestBody CreditCardDTO dto) {
        return ResponseEntity.ok(useCase.create(dto));
    }

    @PutMapping("/{uuid}")
    public ResponseEntity<CreditCardDTO> update(@PathVariable UUID uuid, @RequestBody CreditCardDTO dto) {
        return ResponseEntity.ok(useCase.update(uuid, dto));
    }

    @DeleteMapping("/{uuid}")
    public ResponseEntity<Void> delete(@PathVariable UUID uuid) {
        useCase.delete(uuid);
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/{uuid}/limit")
    public ResponseEntity<CreditCardDTO> updateLimit(@PathVariable UUID uuid, @RequestBody CreditCardLimitRequest request) {
        return ResponseEntity.ok(useCase.updateLimit(uuid, request.creditLimit()));
    }

    @PostMapping("/{uuid}/expenses")
    public ResponseEntity<List<TransactionDTO>> createExpense(@PathVariable UUID uuid,
            @RequestBody CreditCardExpenseRequest request) {
        return ResponseEntity.ok(useCase.createExpense(uuid, request));
    }

    @DeleteMapping("/{uuid}/installment-group/{groupUuid}")
    public ResponseEntity<Void> deleteInstallmentGroup(@PathVariable UUID uuid, @PathVariable UUID groupUuid) {
        useCase.deleteInstallmentGroup(uuid, groupUuid);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/unassigned")
    public ResponseEntity<UnassignedCreditExpensesDTO> findUnassignedExpenses(@RequestParam UUID walletUuid) {
        return ResponseEntity.ok(query.findUnassignedExpenses(walletUuid));
    }

    @PostMapping("/{uuid}/assign-expenses")
    public ResponseEntity<CreditCardDTO> assignExpenses(@PathVariable UUID uuid,
            @RequestBody AssignCreditCardExpensesRequest request) {
        return ResponseEntity.ok(useCase.assignExpenses(uuid, request));
    }

    @GetMapping
    public ResponseEntity<List<CreditCardDTO>> findAll(@RequestParam UUID walletUuid) {
        return ResponseEntity.ok(query.findAll(walletUuid));
    }

    @GetMapping("/{uuid}")
    public ResponseEntity<CreditCardDTO> findByUuid(@PathVariable UUID uuid) {
        return ResponseEntity.ok(query.findByUuid(uuid));
    }

    @PutMapping("/invoice/{invoiceUuid}/payment")
    public ResponseEntity<CreditCardInvoiceDTO> payInvoiceByUuid(@PathVariable UUID invoiceUuid,
            @RequestBody InvoicePaymentRequest request) {
        return ResponseEntity.ok(payments.payByUuid(invoiceUuid, request.status()));
    }

    @PutMapping("/{uuid}/invoice/payment")
    public ResponseEntity<CreditCardInvoiceDTO> payInvoice(@PathVariable UUID uuid,
            @RequestParam int year, @RequestParam int month,
            @RequestBody InvoicePaymentRequest request) {
        return ResponseEntity.ok(payments.pay(uuid, YearMonth.of(year, month), request.status()));
    }

    @GetMapping("/{uuid}/invoice")
    public ResponseEntity<CreditCardInvoiceDTO> findInvoice(@PathVariable UUID uuid,
            @RequestParam int year, @RequestParam int month) {
        return ResponseEntity.ok(query.findInvoice(uuid, YearMonth.of(year, month)));
    }
}
