import { createSlice, createAsyncThunk, isAnyOf, PayloadAction } from '@reduxjs/toolkit';
import { Carteira } from '../../domain/Carteira';
import { Mes } from '../../domain/Mes';
import { api, apiErrorMessage } from '../../services/api';

export interface CarteirasUsuarioState {
    carteiras: Carteira[];
    loading: boolean;
    error: string | null;
}

const initialState: CarteirasUsuarioState = { carteiras: [], loading: false, error: null };

export const fetchCarteiras = createAsyncThunk<Carteira[], void, { rejectValue: string }>(
    'carteira/fetchCarteiras', async (_, { rejectWithValue }) => {
        try {
            return (await api.get<Carteira[]>('/api/wallet')).data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível carregar as carteiras.'));
        }
    }
);

export const criarCarteira = createAsyncThunk<Carteira, { name: string }, { rejectValue: string }>(
    'carteira/criarCarteira', async (carteira, { rejectWithValue }) => {
        try {
            return (await api.post<Carteira>('/api/wallet', carteira)).data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível criar a carteira.'));
        }
    }
);

export const editarCarteira = createAsyncThunk<Carteira, { uuid: string; name: string }, { rejectValue: string }>(
    'carteira/editarCarteira', async ({ uuid, name }, { rejectWithValue }) => {
        try {
            return (await api.put<Carteira>(`/api/wallet/${uuid}`, { name })).data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível salvar as alterações da carteira.'));
        }
    }
);

export const deletarCarteira = createAsyncThunk<string, string, { rejectValue: string }>(
    'carteira/deletarCarteira', async (uuid, { rejectWithValue }) => {
        try {
            await api.delete(`/api/wallet/${uuid}`);
            return uuid;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível excluir a carteira.'));
        }
    }
);

const carteiraSlice = createSlice({
    name: 'carteira',
    initialState,
    reducers: {
        limparErroCarteira: state => { state.error = null; },
        atualizarCarteira: (state, action: PayloadAction<Carteira>) => {
            const index = state.carteiras.findIndex(wallet => wallet.uuid === action.payload.uuid);
            if (index >= 0) state.carteiras[index] = action.payload;
            else state.carteiras.push(action.payload);
        },
        adicionarMes: (state, action: PayloadAction<{ walletUuid: string; month: Mes }>) => {
            const wallet = state.carteiras.find(item => item.uuid === action.payload.walletUuid);
            if (wallet) wallet.months = [...(wallet.months || []), action.payload.month];
        },
        removerMes: (state, action: PayloadAction<{ walletUuid: string; monthUuid: string }>) => {
            const wallet = state.carteiras.find(item => item.uuid === action.payload.walletUuid);
            if (wallet) wallet.months = (wallet.months || []).filter(month => month.uuid !== action.payload.monthUuid);
        },
    },
    extraReducers: builder => {
        builder
            .addCase(fetchCarteiras.fulfilled, (state, action) => { state.carteiras = action.payload; })
            .addCase(criarCarteira.fulfilled, (state, action) => { state.carteiras.push(action.payload); })
            .addCase(editarCarteira.fulfilled, (state, action) => {
                const wallet = state.carteiras.find(item => item.uuid === action.payload.uuid);
                if (wallet) wallet.name = action.payload.name;
            })
            .addCase(deletarCarteira.fulfilled, (state, action) => {
                state.carteiras = state.carteiras.filter(carteira => carteira.uuid !== action.payload);
            })
            .addMatcher(isAnyOf(fetchCarteiras.pending, criarCarteira.pending, editarCarteira.pending, deletarCarteira.pending), state => {
                state.loading = true;
                state.error = null;
            })
            .addMatcher(isAnyOf(fetchCarteiras.fulfilled, criarCarteira.fulfilled, editarCarteira.fulfilled, deletarCarteira.fulfilled), state => {
                state.loading = false;
            })
            .addMatcher(isAnyOf(fetchCarteiras.rejected, criarCarteira.rejected, editarCarteira.rejected, deletarCarteira.rejected), (state, action) => {
                state.loading = false;
                state.error = action.payload || 'Não foi possível concluir a operação.';
            });
    },
});

export const { atualizarCarteira, adicionarMes, removerMes, limparErroCarteira } = carteiraSlice.actions;
export default carteiraSlice.reducer;
