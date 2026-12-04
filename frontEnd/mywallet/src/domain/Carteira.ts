import { Mes } from './Mes';

export interface Carteira {
    uuid: string;
    name: string;
    months: Mes[];
}
