import { createSlice, createAsyncThunk } from '@reduxjs/toolkit';
import { apiErrorMessage, CurrentUser, endSession, login, restoreSession } from '../../services/api';

export interface AuthState {
    isAuthenticated: boolean;
    initialized: boolean;
    loading: boolean;
    user: CurrentUser | null;
    error: string | null;
}

const initialState: AuthState = {
    isAuthenticated: false,
    initialized: false,
    loading: false,
    user: null,
    error: null,
};

export const loginUser = createAsyncThunk<CurrentUser, { username: string; password: string }, { rejectValue: string }>(
    'auth/loginUser',
    async ({ username, password }, { rejectWithValue }) => {
        try {
            return await login(username, password);
        } catch (error) {
            return rejectWithValue(apiErrorMessage(error, 'Não foi possível entrar. Tente novamente.'));
        }
    }
);

export const restoreUser = createAsyncThunk('auth/restoreUser', restoreSession, {
    condition: (_, { getState }) => {
        const { auth } = getState() as { auth: AuthState };
        return !auth.initialized && !auth.loading;
    },
});

export const logout = createAsyncThunk<void, void, { rejectValue: string }>(
    'auth/logout',
    async (_, { rejectWithValue }) => {
        try {
            await endSession();
        } catch (error) {
            return rejectWithValue('Você saiu neste navegador, mas não foi possível encerrar a sessão no servidor.');
        }
    }
);

const authSlice = createSlice({
    name: 'auth',
    initialState,
    reducers: {
        sessionExpired: () => ({ ...initialState, initialized: true }),
    },
    extraReducers: builder => {
        builder
            .addCase(loginUser.pending, state => {
                state.loading = true;
                state.error = null;
            })
            .addCase(loginUser.fulfilled, (state, action) => {
                state.isAuthenticated = true;
                state.initialized = true;
                state.loading = false;
                state.user = action.payload;
            })
            .addCase(loginUser.rejected, (state, action) => {
                state.isAuthenticated = false;
                state.user = null;
                state.loading = false;
                state.error = action.payload || 'Não foi possível entrar.';
            })
            .addCase(restoreUser.pending, state => { state.loading = true; })
            .addCase(restoreUser.fulfilled, (state, action) => {
                state.isAuthenticated = true;
                state.initialized = true;
                state.loading = false;
                state.user = action.payload;
            })
            .addCase(restoreUser.rejected, () => ({ ...initialState, initialized: true }))
            .addCase(logout.pending, state => {
                state.loading = true;
                state.error = null;
            })
            .addCase(logout.fulfilled, () => ({ ...initialState, initialized: true }))
            .addCase(logout.rejected, (_, action) => ({
                ...initialState,
                initialized: true,
                error: action.payload || 'Não foi possível encerrar a sessão no servidor.',
            }));
    },
});

export const { sessionExpired } = authSlice.actions;
export default authSlice.reducer;
