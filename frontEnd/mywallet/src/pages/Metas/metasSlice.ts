import { createAsyncThunk, createSlice, isAnyOf } from '@reduxjs/toolkit';
import { Meta, MetaPayload } from '../../domain/Meta';
import { api, apiErrorMessage } from '../../services/api';

export interface MetasState {
    metas: Meta[];
    loading: boolean;
    error: string | null;
}

const initialState: MetasState = {
    metas: [],
    loading: false,
    error: null,
};

export const fetchMetas = createAsyncThunk<Meta[], number | undefined, { rejectValue: string }>(
    'metas/fetchMetas',
    async (year, { rejectWithValue }) => {
        try {
            const params = year !== undefined ? { year } : undefined;
            return (await api.get<Meta[]>('/api/goal', { params })).data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível carregar as metas.'));
        }
    }
);

export const criarMeta = createAsyncThunk<Meta, MetaPayload, { rejectValue: string }>(
    'metas/criarMeta',
    async (payload, { rejectWithValue }) => {
        try {
            return (await api.post<Meta>('/api/goal', payload)).data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível criar a meta.'));
        }
    }
);

export const editarMeta = createAsyncThunk<Meta, { uuid: string; payload: MetaPayload }, { rejectValue: string }>(
    'metas/editarMeta',
    async ({ uuid, payload }, { rejectWithValue }) => {
        try {
            return (await api.put<Meta>(`/api/goal/${uuid}`, payload)).data;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível salvar as alterações da meta.'));
        }
    }
);

export const deletarMeta = createAsyncThunk<string, string, { rejectValue: string }>(
    'metas/deletarMeta',
    async (uuid, { rejectWithValue }) => {
        try {
            await api.delete(`/api/goal/${uuid}`);
            return uuid;
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível excluir a meta.'));
        }
    }
);

const metasSlice = createSlice({
    name: 'metas',
    initialState,
    reducers: {
        limparErroMetas: state => {
            state.error = null;
        },
    },
    extraReducers: builder => {
        builder
            .addCase(fetchMetas.fulfilled, (state, action) => {
                state.metas = action.payload;
            })
            .addCase(criarMeta.fulfilled, (state, action) => {
                state.metas.push(action.payload);
            })
            .addCase(editarMeta.fulfilled, (state, action) => {
                const index = state.metas.findIndex(meta => meta.uuid === action.payload.uuid);
                if (index >= 0) state.metas[index] = action.payload;
                else state.metas.push(action.payload);
            })
            .addCase(deletarMeta.fulfilled, (state, action) => {
                state.metas = state.metas.filter(meta => meta.uuid !== action.payload);
            })
            .addMatcher(isAnyOf(fetchMetas.pending, criarMeta.pending, editarMeta.pending, deletarMeta.pending), state => {
                state.loading = true;
                state.error = null;
            })
            .addMatcher(isAnyOf(fetchMetas.fulfilled, criarMeta.fulfilled, editarMeta.fulfilled, deletarMeta.fulfilled), state => {
                state.loading = false;
            })
            .addMatcher(isAnyOf(fetchMetas.rejected, criarMeta.rejected, editarMeta.rejected, deletarMeta.rejected), (state, action) => {
                state.loading = false;
                state.error = action.payload || 'Não foi possível concluir a operação.';
            });
    },
});

export const { limparErroMetas } = metasSlice.actions;
export default metasSlice.reducer;
