import type { ITransacao } from '../pages/Home/homeSlice';
import type { Transacao } from '../domain/Transacao';

type TransactionPayload = Pick<Transacao,
    'date' | 'description' | 'amount' | 'installments' | 'income' | 'bank' |
    'paymentMethod' | 'transactionType' | 'status' | 'responsiblePerson' | 'creditCardUuid'
> & { month: { uuid: string } };

export function toIsoDate(date: Date): string {
    return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, '0')}-${String(date.getDate()).padStart(2, '0')}`;
}

export function parseTransactionDate(value?: string): Date {
    if (!value) return new Date();
    const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value);
    if (match) return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? new Date() : parsed;
}

export function transactionPayload(item: ITransacao, income: boolean, monthUuid?: string): TransactionPayload {
    const parentUuid = monthUuid || item.monthUuid;
    if (!parentUuid) throw new Error('Não foi possível identificar o mês. Recarregue a página e tente novamente.');
    const bank = (item.banco || '').normalize('NFD').replace(/[\u0300-\u036f]/g, '').trim().toUpperCase();
    if (!['NUBANK', 'ITAU', 'PICPAY'].includes(bank)) {
        throw new Error('Selecione um banco suportado (Nubank, Itaú ou PicPay) ou um cartão de crédito.');
    }
    const transactionType = income
        ? item.transactionType || 'DEBIT'
        : item.tipoGasto === 'Crédito' ? 'CREDIT' : item.tipoGasto === 'Investimento' ? 'INVESTMENT' : 'DEBIT';
    return {
        date: item.data.slice(0, 10),
        description: item.descricao.trim(),
        amount: Number(item.valor.toFixed(2)),
        installments: item.installments ?? 1,
        income,
        bank,
        paymentMethod: !income && transactionType === 'CREDIT' ? 'CARD' : item.paymentMethod || 'PIX',
        transactionType,
        status: item.status === 'Pago' ? 'PAID' : 'UNPAID',
        responsiblePerson: item.responsavel?.trim() || 'Não informado',
        month: { uuid: parentUuid },
        creditCardUuid: !income && transactionType === 'CREDIT' ? item.creditCardUuid ?? null : null,
    };
}
