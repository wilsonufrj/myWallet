package br.project.mywallet.support;

import br.project.mywallet.domain.model.*;
import br.project.mywallet.domain.enums.*;
import java.time.LocalDate;
import java.util.ArrayList;

public final class TestData {
    private TestData() {
    }

    public static User user() {
        var user = new User(1L, "Ana", "ana@example.com", null);
        user.setUsername("ana");
        user.setPasswordHash("{bcrypt}fixture-only");
        return user;
    }

    public static Wallet wallet() {
        Wallet wallet = new Wallet(1L, "Personal", new ArrayList<>());
        wallet.setOwner(user());
        return wallet;
    }

    public static Month month() {
        return new Month(2L, "DECEMBER", 2026, wallet(), new ArrayList<>());
    }

    public static Transaction transaction() {
        return new Transaction(3L, LocalDate.of(2026, 12, 3), "Grocery store", 120F, 1, false,
                Bank.NUBANK, PaymentMethod.PIX, Status.UNPAID, "Wilson", month(), TransactionType.DEBIT);
    }

    public static Goal goal() {
        Goal goal = new Goal();
        goal.setId(4L);
        goal.setTitle("Reserva de emergência");
        goal.setDescription("Guardar 6 meses de despesas");
        goal.setYear(2026);
        goal.setPeriod(GoalPeriod.ANNUAL);
        goal.setTargetAmount(new java.math.BigDecimal("12000.00"));
        goal.setCurrentAmount(new java.math.BigDecimal("3000.00"));
        goal.setStatus(GoalStatus.IN_PROGRESS);
        goal.setOwner(user());
        return goal;
    }
}
