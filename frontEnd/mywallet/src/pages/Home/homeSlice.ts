import { createAsyncThunk, createSlice, PayloadAction } from "@reduxjs/toolkit";

import { Carteira } from "../../domain/Carteira";
import { MonthBalance } from "../../domain/MonthBalance";
import { Mes } from "../../domain/Mes";
import { Transacao } from "../../domain/Transacao";
import { api } from "../../services/api";

export interface ITransacao {
    id: number;
    uuid?: string;
    descricao: string;
    valor: number;
    data: string;
    banco?: string;
    status?: string;
    tipoGasto?: string;
    recurringCategory?: string | null;
    monthUuid?: string;
    responsavel?: string;
    paymentMethod?: string;
    transactionType?: string;
    installments?: number;
    installmentNumber?: number;
    creditCardUuid?: string | null;
    creditCardInvoiceUuid?: string | null;
    creditCardInvoiceStatus?: 'OPEN' | 'CLOSED' | 'PAID' | null;
    invoicePayment?: boolean;
}

export interface ITransacaoGastos extends ITransacao {
    tipoGasto: string;
    responsavel: string;
    status: string;
    banco: string;
}

interface IDadosMes {
    nomeMes: string;
    balanco: MonthBalance | null;
    planilhas: {
        gastos: ITransacaoGastos[];
        ganhos: ITransacao[];
    };
}

const normalizeDate = (value?: string): string => {
    if (!value) return new Date().toISOString();
    if (/^\d{4}-\d{2}-\d{2}$/.test(value)) {
        return `${value}T00:00:00`;
    }
    return value;
};

const mapBank = (bank?: string): string => {
    if (!bank) return 'Não informado';
    const map: Record<string, string> = {
        ITAU: 'Itau',
        NUBANK: 'Nubank',
        PICPAY: 'Picpay',
    };
    return map[bank.toUpperCase()] ?? bank;
};

const mapStatus = (status?: string): string => {
    if (!status) return 'Nao_Pago';
    const normalized = status.toUpperCase();
    if (normalized === 'PAID' || normalized === 'PAGO') return 'Pago';
    return 'Nao_Pago';
};

const mapTransactionType = (type?: string): string => {
    if (!type) return 'Debito';
    const map: Record<string, string> = {
        DEBIT: 'Debito',
        CREDIT: 'Crédito',
        INVESTMENT: 'Investimento',
    };
    return map[type.toUpperCase()] ?? type;
};

export const transactionToView = (item: Transacao, id: number, monthUuid?: string): ITransacaoGastos => ({
    id,
    uuid: item.uuid,
    data: normalizeDate(item.date),
    descricao: item.description || '',
    valor: Number(item.amount) || 0,
    banco: mapBank(item.bank),
    status: mapStatus(item.status),
    responsavel: item.responsiblePerson || '',
    tipoGasto: item.income ? 'Receita' : mapTransactionType(item.transactionType),
    recurringCategory: item.recurringCategory ?? null,
    creditCardUuid: item.creditCardUuid ?? null,
    creditCardInvoiceUuid: item.creditCardInvoiceUuid ?? null,
    creditCardInvoiceStatus: item.creditCardInvoiceStatus ?? null,
    invoicePayment: item.invoicePayment ?? false,
    installments: item.installments ?? 1,
    installmentNumber: item.installmentNumber ?? 1,
    paymentMethod: item.paymentMethod,
    transactionType: item.transactionType,
    monthUuid: item.month?.uuid || monthUuid,
});

const initialState: IDadosMes = {

    nomeMes: "Janeiro",
    balanco: null,
    planilhas: {
        gastos: [],
        ganhos: []
    }
}

const nextId = (items: { id: number }[]) => {
    const maxId = items.reduce((max, item) => (item.id > max ? item.id : max), 0);
    return maxId + 1;
};

export const getDadosUsuario = createAsyncThunk("getDadosUsuario", async () => {
    return (await api.get<Carteira[]>("/api/wallet")).data;
})

export const homeSlice = createSlice({
    name: "home",
    initialState,
    reducers: {
        carregarBalanco: (state, action: PayloadAction<MonthBalance | null>) => {
            state.balanco = action.payload;
        },
        carregarTransacoesMes: (state: IDadosMes, action: PayloadAction<Pick<Mes, 'name' | 'transactions'> & { uuid?: string }>) => {
            const transactions: Transacao[] = action.payload.transactions || [];
            const ganhos: ITransacao[] = [];
            const gastos: ITransacaoGastos[] = [];

            transactions.forEach((item, index) => {
                const id = index + 1;
                if (item.income) {
                    ganhos.push(transactionToView(item, id, action.payload.uuid));
                } else {
                    gastos.push(transactionToView(item, id, action.payload.uuid));
                }
            });

            return {
                ...state,
                nomeMes: action.payload.name || state.nomeMes,
                planilhas: {
                    ganhos,
                    gastos,
                },
            };
        },
        adicionarEditarGastos: (state: IDadosMes, action: PayloadAction<ITransacaoGastos>) => {
            const auxGastos = [...state.planilhas.gastos];
            const payload = action.payload.id
                ? action.payload
                : { ...action.payload, id: nextId(auxGastos) };

            let indexTransacao = auxGastos.findIndex((transacao) => transacao.id === payload.id);

            if (indexTransacao < 0) {
                auxGastos.push(payload)
            } else {
                auxGastos[indexTransacao] = payload
            }

            return {
                ...state,
                planilhas: {
                    ...state.planilhas,
                    gastos: auxGastos,
                },
            };
        },
        removerGastos: (state, action: PayloadAction<number[]>) => {
            const auxGastos = state.planilhas
                .gastos.filter(item => !action.payload.includes(item.id))

            return {
                ...state,
                planilhas: {
                    ...state.planilhas,
                    gastos: auxGastos,
                },
            };
        },
        adicionarEditarGanhos: (state, action: PayloadAction<ITransacao>) => {
            const auxGanhos = [...state.planilhas.ganhos];
            const payload = action.payload.id
                ? action.payload
                : { ...action.payload, id: nextId(auxGanhos) };

            let indexTransacao = auxGanhos.findIndex((transacao) => transacao.id === payload.id);

            if (indexTransacao < 0) {
                auxGanhos.push(payload)
            } else {
                auxGanhos[indexTransacao] = payload
            }

            return {
                ...state,
                planilhas: {
                    ...state.planilhas,
                    ganhos: auxGanhos,
                },
            };
        },
        removerGanhos: (state, action: PayloadAction<number[]>) => {
            const auxGanhos = state.planilhas
                .ganhos
                .filter(item => !action.payload.includes(item.id))

            return {
                ...state,
                planilhas: {
                    ...state.planilhas,
                    ganhos: auxGanhos,
                },
            };
        },
    },
    extraReducers: (builder) => {
        builder.addCase(getDadosUsuario.fulfilled, (state, action: PayloadAction<Carteira[]>) => {
            console.log("Adicionando/Atualizando Gastos", action.payload)
        })
    }
})

export const {
    carregarBalanco,
    carregarTransacoesMes,
    adicionarEditarGastos,
    removerGastos,
    adicionarEditarGanhos,
    removerGanhos
} = homeSlice.actions;

export default homeSlice.reducer;
