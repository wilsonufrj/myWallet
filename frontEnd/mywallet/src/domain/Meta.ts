export type PeriodoMeta = 'ANNUAL' | 'Q1' | 'Q2' | 'Q3' | 'Q4';

export type StatusMeta = 'NOT_STARTED' | 'IN_PROGRESS' | 'COMPLETED';

export interface Meta {
    uuid: string;
    title: string;
    description: string | null;
    year: number;
    period: PeriodoMeta;
    targetAmount: number;
    currentAmount: number;
    status: StatusMeta;
    walletUuid: string | null;
    walletName: string | null;
}

export interface MetaPayload {
    title: string;
    description: string | null;
    year: number;
    period: PeriodoMeta;
    targetAmount: number;
    currentAmount: number;
    status: StatusMeta;
    walletUuid: string | null;
}
