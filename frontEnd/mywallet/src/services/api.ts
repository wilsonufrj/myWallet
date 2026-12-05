import axios, { AxiosRequestConfig, CanceledError } from 'axios';

export interface AccessTokenResponse {
    accessToken: string;
    tokenType: string;
    expiresIn: number;
}

export interface CurrentUser {
    uuid: string;
    username: string;
    name: string;
    email: string;
    birthDate: string | null;
}

export interface RegisterUserRequest {
    username: string;
    name: string;
    email: string;
    password: string;
    birthDate: string | null;
}

const config = {
    baseURL: (process.env.REACT_APP_API_URL || 'http://localhost:8082').replace(/\/$/, ''),
    withCredentials: true,
    timeout: 15000,
};
const authApi = axios.create(config);
export const api = axios.create(config);

// Refresh tokens stay in HttpOnly cookies; access tokens live only in memory.
let accessToken: string | null = null;
let expiresAt = 0;
let refreshRequest: Promise<void> | null = null;
let sessionVersion = 0;
let onSessionExpired = () => {};

export function setSessionExpiredHandler(handler: () => void) {
    onSessionExpired = handler;
}

function clearSession() {
    accessToken = null;
    expiresAt = 0;
    sessionVersion += 1;
}

function saveSession(session: AccessTokenResponse) {
    accessToken = session.accessToken;
    expiresAt = Date.now() + session.expiresIn * 1000;
}

async function authPost<T>(path: string, body?: unknown) {
    const { data: csrf } = await authApi.get<{ token: string; headerName: string }>('/api/auth/csrf');
    return authApi.post<T>(`/api/auth/${path}`, body, {
        headers: { [csrf.headerName]: csrf.token },
    });
}

export function refreshSession(): Promise<void> {
    // Rotation requires concurrent requests to share a single refresh.
    if (!refreshRequest) {
        const version = sessionVersion;
        refreshRequest = authPost<AccessTokenResponse>('refresh')
            .then(({ data }) => {
                if (version !== sessionVersion) throw new Error('Session changed');
                saveSession(data);
            })
            .catch(error => {
                if (version === sessionVersion) {
                    clearSession();
                    onSessionExpired();
                }
                throw error;
            })
            .finally(() => { refreshRequest = null; });
    }
    return refreshRequest;
}

type SessionRequest = AxiosRequestConfig & { retried?: boolean; sessionVersion?: number };

api.interceptors.request.use(async (request: SessionRequest) => {
    if (accessToken && Date.now() >= expiresAt) await refreshSession();
    request.sessionVersion = sessionVersion;
    if (accessToken) {
        request.headers = { ...request.headers, Authorization: `Bearer ${accessToken}` };
    }
    return request;
});

api.interceptors.response.use(response => {
    if ((response.config as SessionRequest).sessionVersion !== sessionVersion) {
        return Promise.reject(new CanceledError('Session changed'));
    }
    return response;
}, async error => {
    const request: SessionRequest | undefined = error.config;
    if (request && request.sessionVersion !== sessionVersion) return Promise.reject(error);
    if (error.response?.status !== 401 || !request || request.retried || !accessToken) {
        return Promise.reject(error);
    }
    request.retried = true;
    try {
        // A concurrent response may already have refreshed this request's token.
        if (request.headers?.Authorization === `Bearer ${accessToken}`) await refreshSession();
        return await api.request(request);
    } catch (refreshError) {
        if (accessToken && axios.isAxiosError(refreshError) && refreshError.response?.status === 401) {
            clearSession();
            onSessionExpired();
        }
        return Promise.reject(refreshError);
    }
});

export async function register(payload: RegisterUserRequest): Promise<CurrentUser> {
    const { data } = await authPost<CurrentUser>('register', payload);
    return data;
}

export async function login(username: string, password: string): Promise<CurrentUser> {
    clearSession();
    try {
        const { data } = await authPost<AccessTokenResponse>('login', { username, password });
        saveSession(data);
        return (await api.get<CurrentUser>('/api/auth/me')).data;
    } catch (error) {
        clearSession();
        throw error;
    }
}

export async function restoreSession(): Promise<CurrentUser> {
    await refreshSession();
    return (await api.get<CurrentUser>('/api/auth/me')).data;
}

export async function endSession() {
    try {
        if (refreshRequest) await refreshRequest.catch(() => {});
        await authPost('logout');
    } finally {
        clearSession();
    }
}

export function apiErrorMessage(error: unknown, fallback: string): string {
    if (!axios.isAxiosError(error)) return fallback;
    if (!error.response) return 'Não foi possível conectar ao servidor. Tente novamente.';
    if (error.response.status === 401) {
        return error.config?.url === '/api/auth/login'
            ? 'Usuário ou senha inválidos.' : 'Sessão expirada. Entre novamente.';
    }
    if (error.response.status === 403) return 'Não foi possível validar a requisição. Tente novamente.';
    if (error.response.status === 409 && error.config?.url === '/api/auth/register') {
        return 'Usuário ou e-mail já cadastrado.';
    }
    const problem = error.response.data as { detail?: string } | undefined;
    return typeof problem?.detail === 'string' ? problem.detail : fallback;
}
