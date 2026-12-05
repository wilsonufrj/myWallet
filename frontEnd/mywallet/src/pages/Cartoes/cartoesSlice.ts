import { createAsyncThunk, createSlice, isAnyOf } from '@reduxjs/toolkit';
import {
    AssociarGastosCartaoPayload,
    CartaoCredito,
    CartaoCreditoPayload,
    FaturaCartaoCredito,
    GastoCartaoCreditoPayload,
    GastosSemCartao,
} from '../../domain/CartaoCredito';
import { Transacao } from '../../domain/Transacao';
import { TransacaoRecorrente, TransacaoRecorrentePayload } from '../../domain/TransacaoRecorrente';
import { api, apiErrorMessage } from '../../services/api';

export interface CartoesState {
    cartoes: CartaoCredito[];
    faturaAtual: FaturaCartaoCredito | null;
    gastosSemCartao: GastosSemCartao;
    walletUuid: string | null;
    loading: boolean;
    invoiceLoading: boolean;
    saving: boolean;
    error: string | null;
}

const initialState: CartoesState = {
    cartoes: [],
    faturaAtual: null,
    gastosSemCartao: { transactions: [], recurringTransactions: [] },
    walletUuid: null,
    loading: false,
    invoiceLoading: false,
    saving: false,
    error: null,
};

export const fetchCartoes = createAsyncThunk<
    { walletUuid: string; items: CartaoCredito[] },
    string,
    { rejectValue: string }
>(
    'cartoes/fetchCartoes',
    async (walletUuid, { rejectWithValue }) => {
        try {
            const { data } = await api.get<CartaoCredito[]>('/api/credit-card', {
                params: { walletUuid },
            });
            return { walletUuid, items: data };
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível carregar os cartões de crédito.'));
        }
    }
);

export const criarCartao = createAsyncThunk<
    CartaoCredito,
    CartaoCreditoPayload,
    { rejectValue: string }
>(
    'cartoes/criarCartao',
    async (payload, { rejectWithValue }) => {
        try {
            const { data } = await api.post<CartaoCredito>('/api/credit-card', payload);
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível cadastrar o cartão de crédito.'));
        }
    }
);

export const editarCartao = createAsyncThunk<
    CartaoCredito,
    { uuid: string; payload: CartaoCreditoPayload },
    { rejectValue: string }
>(
    'cartoes/editarCartao',
    async ({ uuid, payload }, { rejectWithValue }) => {
        try {
            const { data } = await api.put<CartaoCredito>(`/api/credit-card/${uuid}`, payload);
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível atualizar o cartão de crédito.'));
        }
    }
);

export const deletarCartao = createAsyncThunk<string, string, { rejectValue: string }>(
    'cartoes/deletarCartao',
    async (uuid, { rejectWithValue }) => {
        try {
            await api.delete(`/api/credit-card/${uuid}`);
            return uuid;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível excluir o cartão de crédito.'));
        }
    }
);

export const fetchFaturaCartao = createAsyncThunk<
    FaturaCartaoCredito,
    { creditCardUuid: string; year: number; month: number },
    { rejectValue: string }
>(
    'cartoes/fetchFaturaCartao',
    async ({ creditCardUuid, year, month }, { rejectWithValue }) => {
        try {
            const { data } = await api.get<FaturaCartaoCredito>(`/api/credit-card/${creditCardUuid}/invoice`, {
                params: { year, month },
            });
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível carregar os gastos do cartão.'));
        }
    }
);

export const criarGastoCartao = createAsyncThunk<
    Transacao[],
    { creditCardUuid: string; payload: GastoCartaoCreditoPayload },
    { rejectValue: string }
>(
    'cartoes/criarGastoCartao',
    async ({ creditCardUuid, payload }, { rejectWithValue }) => {
        try {
            const { data } = await api.post<Transacao[]>(`/api/credit-card/${creditCardUuid}/expenses`, payload);
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível cadastrar o gasto no cartão.'));
        }
    }
);

export const criarGastoRecorrenteCartao = createAsyncThunk<
    TransacaoRecorrente,
    TransacaoRecorrentePayload,
    { rejectValue: string }
>(
    'cartoes/criarGastoRecorrenteCartao',
    async (payload, { rejectWithValue }) => {
        try {
            const { data } = await api.post<TransacaoRecorrente>('/api/recurring-transaction', payload);
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível cadastrar o gasto recorrente no cartão.'));
        }
    }
);

export const atualizarGastoCartao = createAsyncThunk<
    Transacao,
    { uuid: string; payload: Partial<Transacao> },
    { rejectValue: string }
>(
    'cartoes/atualizarGastoCartao',
    async ({ uuid, payload }, { rejectWithValue }) => {
        try {
            const { data } = await api.put<Transacao>(`/api/transaction/${uuid}`, payload);
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível atualizar o gasto do cartão.'));
        }
    }
);

export const deletarGastoCartao = createAsyncThunk<string, string, { rejectValue: string }>(
    'cartoes/deletarGastoCartao',
    async (uuid, { rejectWithValue }) => {
        try {
            await api.delete(`/api/transaction/${uuid}`);
            return uuid;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível excluir o gasto do cartão.'));
        }
    }
);

export const deletarGrupoParcelas = createAsyncThunk<
    string,
    { creditCardUuid: string; groupUuid: string },
    { rejectValue: string }
>(
    'cartoes/deletarGrupoParcelas',
    async ({ creditCardUuid, groupUuid }, { rejectWithValue }) => {
        try {
            await api.delete(`/api/credit-card/${creditCardUuid}/installment-group/${groupUuid}`);
            return groupUuid;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível excluir as parcelas da compra.'));
        }
    }
);

export const fetchGastosSemCartao = createAsyncThunk<
    GastosSemCartao,
    string,
    { rejectValue: string }
>(
    'cartoes/fetchGastosSemCartao',
    async (walletUuid, { rejectWithValue }) => {
        try {
            const { data } = await api.get<GastosSemCartao>('/api/credit-card/unassigned', {
                params: { walletUuid },
            });
            return {
                transactions: data?.transactions || [],
                recurringTransactions: data?.recurringTransactions || [],
            };
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível carregar os gastos no crédito sem cartão.'));
        }
    }
);

export const associarGastosAoCartao = createAsyncThunk<
    CartaoCredito,
    { creditCardUuid: string; payload: AssociarGastosCartaoPayload },
    { rejectValue: string }
>(
    'cartoes/associarGastosAoCartao',
    async ({ creditCardUuid, payload }, { rejectWithValue }) => {
        try {
            const { data } = await api.post<CartaoCredito>(
                `/api/credit-card/${creditCardUuid}/assign-expenses`,
                payload
            );
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível associar os gastos ao cartão.'));
        }
    }
);

const cartoesSlice = createSlice({
    name: 'cartoes',
    initialState,
    reducers: {
        limparErroCartoes: state => {
            state.error = null;
        },
        limparFaturaAtual: state => {
            state.faturaAtual = null;
        },
        limparCartoes: state => {
            state.cartoes = [];
            state.faturaAtual = null;
            state.gastosSemCartao = { transactions: [], recurringTransactions: [] };
            state.walletUuid = null;
            state.error = null;
        },
    },
    extraReducers: builder => {
        builder
            .addCase(fetchCartoes.pending, state => {
                state.loading = true;
                state.error = null;
            })
            .addCase(fetchCartoes.fulfilled, (state, action) => {
                state.loading = false;
                state.walletUuid = action.payload.walletUuid;
                state.cartoes = action.payload.items;
            })
            .addCase(fetchCartoes.rejected, (state, action) => {
                state.loading = false;
                state.error = action.payload || 'Não foi possível carregar os cartões de crédito.';
            })
            .addCase(fetchFaturaCartao.pending, state => {
                state.invoiceLoading = true;
                state.error = null;
            })
            .addCase(fetchFaturaCartao.fulfilled, (state, action) => {
                state.invoiceLoading = false;
                state.faturaAtual = action.payload;
            })
            .addCase(fetchFaturaCartao.rejected, (state, action) => {
                state.invoiceLoading = false;
                state.error = action.payload || 'Não foi possível carregar os gastos do cartão.';
            })
            .addCase(criarCartao.fulfilled, (state, action) => {
                state.saving = false;
                if (!state.walletUuid || action.payload.wallet?.uuid === state.walletUuid) {
                    state.cartoes = [...state.cartoes, action.payload].sort((a, b) =>
                        a.name.localeCompare(b.name, 'pt-BR')
                    );
                }
            })
            .addCase(editarCartao.fulfilled, (state, action) => {
                state.saving = false;
                const index = state.cartoes.findIndex(item => item.uuid === action.payload.uuid);
                if (index >= 0) state.cartoes[index] = action.payload;
                else state.cartoes.push(action.payload);
                state.cartoes.sort((a, b) => a.name.localeCompare(b.name, 'pt-BR'));
            })
            .addCase(deletarCartao.fulfilled, (state, action) => {
                state.saving = false;
                state.cartoes = state.cartoes.filter(item => item.uuid !== action.payload);
                if (state.faturaAtual?.creditCardUuid === action.payload) {
                    state.faturaAtual = null;
                }
            })
            .addCase(fetchGastosSemCartao.fulfilled, (state, action) => {
                state.gastosSemCartao = action.payload;
            })
            .addCase(associarGastosAoCartao.fulfilled, (state, action) => {
                state.saving = false;
                const index = state.cartoes.findIndex(item => item.uuid === action.payload.uuid);
                if (index >= 0) state.cartoes[index] = action.payload;
            })
            .addMatcher(
                isAnyOf(
                    criarGastoCartao.fulfilled,
                    criarGastoRecorrenteCartao.fulfilled,
                    atualizarGastoCartao.fulfilled,
                    deletarGastoCartao.fulfilled,
                    deletarGrupoParcelas.fulfilled
                ),
                state => {
                    state.saving = false;
                }
            )
            .addMatcher(
                isAnyOf(
                    criarCartao.pending,
                    editarCartao.pending,
                    deletarCartao.pending,
                    criarGastoCartao.pending,
                    criarGastoRecorrenteCartao.pending,
                    atualizarGastoCartao.pending,
                    deletarGastoCartao.pending,
                    deletarGrupoParcelas.pending,
                    associarGastosAoCartao.pending
                ),
                state => {
                    state.saving = true;
                    state.error = null;
                }
            )
            .addMatcher(
                isAnyOf(
                    criarCartao.rejected,
                    editarCartao.rejected,
                    deletarCartao.rejected,
                    criarGastoCartao.rejected,
                    criarGastoRecorrenteCartao.rejected,
                    atualizarGastoCartao.rejected,
                    deletarGastoCartao.rejected,
                    deletarGrupoParcelas.rejected,
                    associarGastosAoCartao.rejected
                ),
                (state, action) => {
                    state.saving = false;
                    state.error = action.payload || 'Não foi possível concluir a operação.';
                }
            );
    },
});

export const { limparErroCartoes, limparFaturaAtual, limparCartoes } = cartoesSlice.actions;
export default cartoesSlice.reducer;
