package br.project.mywallet.domain.enums;

public enum RecurringCategory {
    FIXED_EXPENSE,
    NON_NEGOTIABLE_LUXURY,
    RECURRING_INCOME;

    public boolean isIncome() {
        return this == RECURRING_INCOME;
    }

    public void validate(Boolean income, TransactionType type, PaymentMethod method, Integer installments) {
        if (income == null || income != isIncome()) {
            throw new IllegalArgumentException("Income must match the recurring category");
        }
        if (installments == null || installments != 1) {
            throw new IllegalArgumentException("Recurring transactions must have one installment");
        }
        if (type == null || method == null) {
            throw new IllegalArgumentException("Transaction type and payment method are required");
        }
        if (this == FIXED_EXPENSE && type != TransactionType.DEBIT) {
            throw new IllegalArgumentException("Fixed expenses must use DEBIT");
        }
        if (this == NON_NEGOTIABLE_LUXURY && type != TransactionType.DEBIT && type != TransactionType.CREDIT) {
            throw new IllegalArgumentException("Non-negotiable luxuries must use DEBIT or CREDIT");
        }
        if (isIncome()) {
            if (type != TransactionType.DEBIT || method == PaymentMethod.CARD) {
                throw new IllegalArgumentException("Recurring income must use DEBIT with CASH or PIX");
            }
        } else if (type == TransactionType.CREDIT && method != PaymentMethod.CARD) {
            throw new IllegalArgumentException("Credit expenses must use CARD");
        }
    }
}
