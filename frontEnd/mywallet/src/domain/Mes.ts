import { Transacao } from './Transacao';

export interface Mes {
    uuid: string;
    name: string;
    walletYearUuid?: string;
    year: number;
    transactions: Transacao[];
    wallet: { uuid: string };
}
