import { CartaoCredito } from './CartaoCredito';
import { Mes } from './Mes';

export interface Carteira {
    uuid: string;
    name: string;
    months: Mes[];
    years?: { uuid: string; year: number }[];
    creditCards?: CartaoCredito[];
}
