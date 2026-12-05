import { Transacao } from './Transacao';
import { TransacaoRecorrente } from './TransacaoRecorrente';

export type BancoCartao = 'NUBANK' | 'ITAU' | 'PICPAY';

export type StatusTransacao = 'PAID' | 'UNPAID';

export interface CartaoCredito {
    uuid: string;
    name: string;
    bank: BancoCartao;
    paymentDay: number;
    closingDaysBeforePayment: number;
    creditLimit: number | null;
    usedLimit: number;
    availableLimit: number | null;
    wallet?: {
        uuid: string;
        name?: string;
    };
}

export interface CartaoCreditoPayload {
    name: string;
    bank: BancoCartao;
    paymentDay: number;
    creditLimit: number;
    wallet?: {
        uuid: string;
    };
}

export interface FaturaCartaoCredito {
    uuid?: string | null;
    status?: 'OPEN' | 'CLOSED' | 'PAID';
    paymentTransactionUuid?: string | null;
    creditCardUuid: string;
    cardName: string;
    bank: BancoCartao;
    periodStart: string;
    closingDate: string;
    paymentDate: string;
    total: number;
    paidTotal: number;
    unpaidTotal: number;
    transactions: Transacao[];
}

export interface GastoCartaoCreditoPayload {
    date: string;
    description: string;
    amount: number;
    installments: number;
    responsiblePerson: string;
    status: StatusTransacao;
}

export interface GastosSemCartao {
    transactions: Transacao[];
    recurringTransactions: TransacaoRecorrente[];
}

export interface AssociarGastosCartaoPayload {
    transactionUuids: string[];
    recurringTransactionUuids: string[];
}
