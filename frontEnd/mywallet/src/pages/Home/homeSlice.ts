import { createAsyncThunk, createSlice, PayloadAction } from "@reduxjs/toolkit";

import { Carteira } from "../../domain/Carteira";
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
}

export interface ITransacaoGastos extends ITransacao {
    tipoGasto: string;
    responsavel: string;
    status: string;
    banco: string;
}

export interface IBalanco {
    saldoAtual: number;
    saldoInvestimentoMes: number;
    saldoMesSeguinte: number;
    gasto: number;
    ganhosMes: number;
}

interface IDadosMes {
    nomeMes: string;
    balanco: IBalanco;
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

const somaValor = (lista: ITransacao[]) => {
    return lista.reduce((total: number, transacao) => total + (transacao.valor ?? 0), 0);
}

const somaValorGastos = (lista: ITransacaoGastos[], filtro: string, pago?: boolean) => {
    if (pago) {
        return lista
            .filter(item => item.tipoGasto === filtro)
            .filter(item => item.status !== "Pago")
            .reduce((total: number, transacao) => total + (transacao.valor ?? 0), 0);
    }
    if (pago === false) {
        return lista
            .filter(item => item.tipoGasto === filtro)
            .filter(item => item.status === "Pago")
            .reduce((total: number, transacao) => total + (transacao.valor ?? 0), 0);
    }

    return lista
        .filter(item => item.tipoGasto === filtro)
        .reduce((total: number, transacao) => total + (transacao.valor ?? 0), 0);
}

const atualizaBalanco = (estadoAtual: IDadosMes,
    listaGanhos: ITransacao[],
    listaGastos: ITransacaoGastos[]): IBalanco => {

    let auxBalanco = { ...estadoAtual.balanco }

    let somaGanhos = somaValor(listaGanhos);
    let somaDebito = somaValorGastos(listaGastos, "Debito");
    let somaCreditoNaoPagos = somaValorGastos(listaGastos, "Crédito", true);
    let somaCreditosPagos = somaValorGastos(listaGastos, "Crédito", false);
    let somaInvestimento = somaValorGastos(listaGastos, "Investimento");

    auxBalanco.saldoAtual = somaGanhos - somaInvestimento - somaDebito - somaCreditosPagos;
    auxBalanco.saldoInvestimentoMes = somaInvestimento
    auxBalanco.saldoMesSeguinte = somaGanhos - somaCreditoNaoPagos
    auxBalanco.gasto = somaDebito + somaCreditoNaoPagos + somaInvestimento
    auxBalanco.ganhosMes = somaGanhos


    return auxBalanco;
}

const initialState: IDadosMes = {

    nomeMes: "Janeiro",
    balanco: {
        saldoAtual: 0,
        saldoInvestimentoMes: 0,
        saldoMesSeguinte: 0,
        gasto: 0,
        ganhosMes: 0,
    },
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
        carregarTransacoesMes: (state: IDadosMes, action: PayloadAction<Pick<Mes, 'name' | 'transactions'>>) => {
            const transactions: Transacao[] = action.payload.transactions || [];
            const ganhos: ITransacao[] = [];
            const gastos: ITransacaoGastos[] = [];

            transactions.forEach((item, index) => {
                const id = index + 1;
                if (item.income) {
                    ganhos.push({
                        id,
                        uuid: item.uuid,
                        data: normalizeDate(item.date),
                        descricao: item.description || '',
                        valor: Number(item.amount) || 0,
                        banco: mapBank(item.bank),
                        status: mapStatus(item.status),
                        tipoGasto: 'Receita',
                    });
                } else {
                    gastos.push({
                        id,
                        uuid: item.uuid,
                        data: normalizeDate(item.date),
                        descricao: item.description || '',
                        valor: Number(item.amount) || 0,
                        banco: mapBank(item.bank),
                        status: mapStatus(item.status),
                        responsavel: item.responsiblePerson || '',
                        tipoGasto: mapTransactionType(item.transactionType),
                    });
                }
            });

            return {
                ...state,
                nomeMes: action.payload.name || state.nomeMes,
                balanco: atualizaBalanco(state, ganhos, gastos),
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
                balanco: atualizaBalanco(state, state.planilhas.ganhos, auxGastos),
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
                balanco: atualizaBalanco(state, state.planilhas.ganhos, auxGastos),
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
                balanco: atualizaBalanco(state, auxGanhos, state.planilhas.gastos),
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
                balanco: atualizaBalanco(state, auxGanhos, state.planilhas.gastos),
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
    carregarTransacoesMes,
    adicionarEditarGastos,
    removerGastos,
    adicionarEditarGanhos,
    removerGanhos
} = homeSlice.actions;

export default homeSlice.reducer;