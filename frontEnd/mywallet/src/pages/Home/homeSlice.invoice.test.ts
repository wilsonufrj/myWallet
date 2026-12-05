import reducer, { carregarBalanco, carregarTransacoesMes } from './homeSlice';
import { Transacao } from '../../domain/Transacao';

const base: Transacao = {
    uuid: 'purchase', date: '2026-12-04', description: 'Purchase', amount: 100,
    installments: 1, bank: 'NUBANK', paymentMethod: 'CARD', status: 'PAID',
    responsiblePerson: 'Ana', transactionType: 'CREDIT', income: false,
};
const income: Transacao = { ...base, uuid: 'income', income: true, amount: 1000,
    transactionType: 'DEBIT', paymentMethod: 'PIX' };

it('keeps a paid credit purchase visible without calculating a local balance', () => {
    const state = reducer(undefined, carregarTransacoesMes({ name: 'DECEMBER',
        transactions: [income, { ...base, creditCardUuid: 'card' }] }));
    expect(state.planilhas.gastos).toHaveLength(1);
    expect(state.balanco).toBeNull();
    expect(state.planilhas.gastos[0].creditCardUuid).toBe('card');
});

it('preserves invoice payment metadata while the balance is supplied by the server', () => {
    const payment: Transacao = { ...base, uuid: 'payment', transactionType: 'DEBIT',
        paymentMethod: 'PIX', invoicePayment: true, creditCardInvoiceUuid: 'invoice', status: 'UNPAID' };
    const pending = reducer(undefined, carregarTransacoesMes({ name: 'JANUARY', transactions:
        [income, { ...base, creditCardUuid: 'card' }, payment] }));
    expect(pending.balanco).toBeNull();
    const paid = reducer(undefined, carregarTransacoesMes({ name: 'JANUARY', transactions:
        [income, { ...base, creditCardUuid: 'card' }, { ...payment, status: 'PAID' }] }));
    expect(paid.balanco).toBeNull();
    expect(paid.planilhas.gastos.find(item => item.uuid === 'payment')?.creditCardInvoiceUuid).toBe('invoice');
});

it('uses the server balance and clears it when leaving the month', () => {
    const serverBalance = {
        monthUuid: 'month', year: 2026, month: 12, incomeTotal: 1000,
        receivedIncomeTotal: 1000, debitExpenseTotal: 0, creditExpenseTotal: 100,
        expenseTotal: 100, investmentTotal: 0, availableBalance: 900,
        nextMonth: { year: 2027, month: 1, projectedBalance: -500 },
    };
    const state = reducer(undefined, carregarBalanco(serverBalance));
    expect(state.balanco).toEqual(serverBalance);
    expect(reducer(state, carregarTransacoesMes({ name: 'JANUARY', transactions: [] })).balanco).toEqual(serverBalance);
    expect(reducer(state, carregarBalanco(null)).balanco).toBeNull();
});
