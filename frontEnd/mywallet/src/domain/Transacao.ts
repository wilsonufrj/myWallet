export interface Transacao {
    uuid: string;
    date: string;
    description: string;
    amount: number;
    installments: number;
    bank: string;
    paymentMethod: string;
    status: string;
    responsiblePerson: string;
    transactionType: string;
    income: boolean;
    month?: { uuid: string };
}