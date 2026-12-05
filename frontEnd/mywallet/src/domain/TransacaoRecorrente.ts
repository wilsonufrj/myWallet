export type CategoriaRecorrente =
    | 'FIXED_EXPENSE'
    | 'NON_NEGOTIABLE_LUXURY'
    | 'RECURRING_INCOME';

export type BancoRecorrente = 'NUBANK' | 'ITAU' | 'PICPAY';

export type FormaPagamentoRecorrente = 'PIX' | 'CARD' | 'CASH';

export type TipoTransacaoRecorrente = 'DEBIT' | 'CREDIT';

export interface TransacaoRecorrente {
    uuid: string;
    wallet?: {
        uuid: string;
        name?: string;
    };
    description: string;
    amount: number;
    category: CategoriaRecorrente;
    dayOfMonth: number;
    bank: BancoRecorrente;
    paymentMethod: FormaPagamentoRecorrente;
    transactionType: TipoTransacaoRecorrente;
    responsiblePerson: string;
    creditCardUuid?: string | null;
    income: boolean;
}

export interface TransacaoRecorrentePayload {
    wallet: {
        uuid: string;
    };
    description: string;
    amount: number;
    category: CategoriaRecorrente;
    dayOfMonth: number;
    bank: BancoRecorrente;
    paymentMethod: FormaPagamentoRecorrente;
    transactionType: TipoTransacaoRecorrente;
    responsiblePerson: string;
    creditCardUuid?: string | null;
}
