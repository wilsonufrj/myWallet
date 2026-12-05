import { createAsyncThunk, createSlice, isAnyOf } from '@reduxjs/toolkit';
import { TransacaoRecorrente, TransacaoRecorrentePayload } from '../../domain/TransacaoRecorrente';
import { api, apiErrorMessage } from '../../services/api';

export interface RecorrentesState {
    recorrentes: TransacaoRecorrente[];
    walletUuid: string | null;
    loading: boolean;
    saving: boolean;
    error: string | null;
}

const initialState: RecorrentesState = {
    recorrentes: [],
    walletUuid: null,
    loading: false,
    saving: false,
    error: null,
};

export const fetchRecorrentes = createAsyncThunk<
    { walletUuid: string; items: TransacaoRecorrente[] },
    string,
    { rejectValue: string }
>(
    'recorrentes/fetchRecorrentes',
    async (walletUuid, { rejectWithValue }) => {
        try {
            const { data } = await api.get<TransacaoRecorrente[]>('/api/recurring-transaction', {
                params: { walletUuid },
            });
            return { walletUuid, items: data };
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível carregar as transações recorrentes.'));
        }
    }
);

export const criarRecorrente = createAsyncThunk<
    TransacaoRecorrente,
    TransacaoRecorrentePayload,
    { rejectValue: string }
>(
    'recorrentes/criarRecorrente',
    async (payload, { rejectWithValue }) => {
        try {
            const { data } = await api.post<TransacaoRecorrente>('/api/recurring-transaction', payload);
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível criar a transação recorrente.'));
        }
    }
);

export const editarRecorrente = createAsyncThunk<
    TransacaoRecorrente,
    { uuid: string; payload: TransacaoRecorrentePayload },
    { rejectValue: string }
>(
    'recorrentes/editarRecorrente',
    async ({ uuid, payload }, { rejectWithValue }) => {
        try {
            const { data } = await api.put<TransacaoRecorrente>(`/api/recurring-transaction/${uuid}`, payload);
            return data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível salvar as alterações da transação recorrente.'));
        }
    }
);

export const deletarRecorrente = createAsyncThunk<string, string, { rejectValue: string }>(
    'recorrentes/deletarRecorrente',
    async (uuid, { rejectWithValue }) => {
        try {
            await api.delete(`/api/recurring-transaction/${uuid}`);
            return uuid;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível excluir a transação recorrente.'));
        }
    }
);

const recorrentesSlice = createSlice({
    name: 'recorrentes',
    initialState,
    reducers: {
        limparErroRecorrentes: state => {
            state.error = null;
        },
        limparRecorrentes: state => {
            state.recorrentes = [];
            state.walletUuid = null;
            state.error = null;
        },
    },
    extraReducers: builder => {
        builder
            .addCase(fetchRecorrentes.pending, state => {
                state.loading = true;
                state.error = null;
            })
            .addCase(fetchRecorrentes.fulfilled, (state, action) => {
                state.loading = false;
                state.walletUuid = action.payload.walletUuid;
                state.recorrentes = action.payload.items;
            })
            .addCase(fetchRecorrentes.rejected, (state, action) => {
                state.loading = false;
                state.error = action.payload || 'Não foi possível carregar as transações recorrentes.';
            })
            .addCase(criarRecorrente.fulfilled, (state, action) => {
                state.saving = false;
                if (!state.walletUuid || action.payload.wallet?.uuid === state.walletUuid) {
                    state.recorrentes.push(action.payload);
                }
            })
            .addCase(editarRecorrente.fulfilled, (state, action) => {
                state.saving = false;
                const index = state.recorrentes.findIndex(item => item.uuid === action.payload.uuid);
                if (index >= 0) state.recorrentes[index] = action.payload;
                else state.recorrentes.push(action.payload);
            })
            .addCase(deletarRecorrente.fulfilled, (state, action) => {
                state.saving = false;
                state.recorrentes = state.recorrentes.filter(item => item.uuid !== action.payload);
            })
            .addMatcher(isAnyOf(criarRecorrente.pending, editarRecorrente.pending, deletarRecorrente.pending), state => {
                state.saving = true;
                state.error = null;
            })
            .addMatcher(isAnyOf(criarRecorrente.rejected, editarRecorrente.rejected, deletarRecorrente.rejected), (state, action) => {
                state.saving = false;
                state.error = action.payload || 'Não foi possível concluir a operação.';
            });
    },
});

export const { limparErroRecorrentes, limparRecorrentes } = recorrentesSlice.actions;
export default recorrentesSlice.reducer;
