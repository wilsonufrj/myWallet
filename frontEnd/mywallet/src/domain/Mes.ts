import { Transacao } from './Transacao';

export interface Mes {
    uuid: string;
    name: string;
    year: number;
    transactions: Transacao[];
    wallet: { uuid: string };
}
