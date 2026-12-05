import { CategoriaRecorrente } from './TransacaoRecorrente';

export interface Transacao {
    uuid: string;
    date: string;
    description: string;
    amount: number;
    installments: number;
    installmentNumber?: number;
    installmentGroupUuid?: string | null;
    bank: string;
    paymentMethod: string;
    status: string;
    responsiblePerson: string;
    transactionType: string;
    income: boolean;
    month?: { uuid: string; name?: string; year?: number };
    creditCardUuid?: string | null;
    creditCardInvoiceUuid?: string | null;
    creditCardInvoiceStatus?: 'OPEN' | 'CLOSED' | 'PAID' | null;
    invoicePayment?: boolean;
    recurringTransactionUuid?: string | null;
    recurringCategory?: CategoriaRecorrente | null;
}