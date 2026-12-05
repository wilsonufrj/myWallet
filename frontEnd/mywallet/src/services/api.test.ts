import { AxiosError, AxiosRequestConfig } from 'axios';
import { api, apiErrorMessage, endSession, login, register, restoreSession, setSessionExpiredHandler } from './api';

const mockAdapter = jest.fn();

jest.mock('axios', () => {
    const actual = jest.requireActual('axios');
    const create = actual.default.create;
    actual.default.create = (config: AxiosRequestConfig) => create({
        ...config,
        adapter: (request: AxiosRequestConfig) => mockAdapter(request),
    });
    return actual;
});

const user = { uuid: 'c33bf611-e0ae-4d6f-889b-9c40657e5a69', username: 'wilson', name: 'Wilson', email: 'test@example.com', birthDate: null };
const expired = jest.fn();
let tokenNumber = 0;
let requests: AxiosRequestConfig[];
let responder: (request: AxiosRequestConfig) => unknown;

function response(request: AxiosRequestConfig, data: unknown, status = 200) {
    const result = { config: request, data, status, statusText: String(status), headers: {} };
    if (status >= 400) throw new AxiosError('Request failed', undefined, request, undefined, result);
    return result;
}

function normalResponse(request: AxiosRequestConfig) {
    if (request.url === '/api/auth/csrf') return response(request, { token: 'csrf-token', headerName: 'X-XSRF-TOKEN' });
    if (request.url === '/api/auth/register') return response(request, user, 201);
    if (request.url === '/api/auth/login' || request.url === '/api/auth/refresh') {
        return response(request, { accessToken: `access-${++tokenNumber}`, tokenType: 'Bearer', expiresIn: 900 });
    }
    if (request.url === '/api/auth/me') return response(request, user);
    if (request.url === '/api/auth/logout') return response(request, null, 204);
    return response(request, []);
}

beforeEach(() => {
    tokenNumber = 0;
    requests = [];
    responder = normalResponse;
    expired.mockClear();
    setSessionExpiredHandler(expired);
    mockAdapter.mockImplementation(async request => {
        requests.push(request);
        return responder(request);
    });
});

afterEach(async () => {
    responder = normalResponse;
    await endSession();
    jest.restoreAllMocks();
});

test('logs in with backend field names, CSRF, cookies, and the Bearer profile request', async () => {
    await expect(login('wilson', 'secret')).resolves.toEqual(user);
    expect(requests.map(request => request.url)).toEqual(['/api/auth/csrf', '/api/auth/login', '/api/auth/me']);
    expect(JSON.parse(requests[1].data)).toEqual({ username: 'wilson', password: 'secret' });
    expect(requests[1].headers?.['X-XSRF-TOKEN']).toBe('csrf-token');
    expect(requests.every(request => request.withCredentials)).toBe(true);
    expect(requests[2].headers?.Authorization).toBe('Bearer access-1');
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
});

test('rejects invalid credentials without fetching the profile', async () => {
    responder = request => request.url === '/api/auth/login'
        ? response(request, { detail: 'Invalid credentials or token' }, 401) : normalResponse(request);
    await expect(login('wilson', 'wrong')).rejects.toMatchObject({ response: { status: 401 } });
    expect(requests.some(request => request.url === '/api/auth/me')).toBe(false);
});

test('restores the profile using the refresh cookie and CSRF', async () => {
    await expect(restoreSession()).resolves.toEqual(user);
    expect(requests.map(request => request.url)).toEqual(['/api/auth/csrf', '/api/auth/refresh', '/api/auth/me']);
    expect(requests[1].headers?.['X-XSRF-TOKEN']).toBe('csrf-token');
    expect(requests[2].headers?.Authorization).toBe('Bearer access-1');
});

test('shares one refresh when concurrent protected requests return 401', async () => {
    await login('wilson', 'secret');
    requests = [];
    responder = request => request.url === '/api/wallet' && request.headers?.Authorization === 'Bearer access-1'
        ? response(request, {}, 401) : normalResponse(request);
    await Promise.all([api.get('/api/wallet'), api.get('/api/wallet')]);
    expect(requests.filter(request => request.url === '/api/auth/refresh')).toHaveLength(1);
    expect(requests.filter(request => request.url === '/api/wallet' && request.headers?.Authorization === 'Bearer access-2')).toHaveLength(2);
});

test('refreshes an expired access token before sending the financial request', async () => {
    const now = Date.now();
    jest.spyOn(Date, 'now').mockReturnValue(now);
    await login('wilson', 'secret');
    requests = [];
    jest.spyOn(Date, 'now').mockReturnValue(now + 901000);
    await api.get('/api/wallet');
    expect(requests.map(request => request.url)).toEqual(['/api/auth/csrf', '/api/auth/refresh', '/api/wallet']);
    expect(requests[2].headers?.Authorization).toBe('Bearer access-2');
});

test('expires the local session when the refresh cookie is rejected, with no retry loop', async () => {
    await login('wilson', 'secret');
    requests = [];
    responder = request => ['/api/wallet', '/api/auth/refresh'].includes(request.url || '')
        ? response(request, {}, 401) : normalResponse(request);
    await expect(api.get('/api/wallet')).rejects.toMatchObject({ response: { status: 401 } });
    expect(expired).toHaveBeenCalledTimes(1);
    expect(requests.filter(request => request.url === '/api/auth/refresh')).toHaveLength(1);
    expect(requests.filter(request => request.url === '/api/wallet')).toHaveLength(1);
});

test('invalidates the session if a new access token is also rejected', async () => {
    await login('wilson', 'secret');
    requests = [];
    responder = request => request.url === '/api/wallet' ? response(request, {}, 401) : normalResponse(request);
    await expect(api.get('/api/wallet')).rejects.toMatchObject({ response: { status: 401 } });
    expect(expired).toHaveBeenCalledTimes(1);
    expect(requests.filter(request => request.url === '/api/auth/refresh')).toHaveLength(1);
    expect(requests.filter(request => request.url === '/api/wallet')).toHaveLength(2);
});

test('revokes the server session on logout and clears the Bearer token', async () => {
    await login('wilson', 'secret');
    requests = [];
    await endSession();
    await api.get('/api/wallet');
    expect(requests.map(request => request.url)).toEqual(['/api/auth/csrf', '/api/auth/logout', '/api/wallet']);
    expect(requests[1].headers?.['X-XSRF-TOKEN']).toBe('csrf-token');
    expect(requests[2].headers?.Authorization).toBeUndefined();
});

test('discards responses from requests sent before logout', async () => {
    await login('wilson', 'secret');
    let complete!: () => void;
    let started!: () => void;
    const sent = new Promise<void>(resolve => { started = resolve; });
    responder = request => request.url === '/api/wallet'
        ? new Promise(resolve => {
            complete = () => resolve(response(request, [{ uuid: 'private-wallet' }]));
            started();
        }) : normalResponse(request);
    const pending = api.get('/api/wallet');
    await sent;
    await endSession();
    complete();
    await expect(pending).rejects.toMatchObject({ code: 'ERR_CANCELED' });
});

test('registers a new user with CSRF and cookies', async () => {
    const payload = {
        username: 'wilson',
        name: 'Wilson',
        email: 'test@example.com',
        password: 'strong-password-123',
        birthDate: '1990-05-10',
    };
    await expect(register(payload)).resolves.toEqual(user);
    expect(requests.map(request => request.url)).toEqual(['/api/auth/csrf', '/api/auth/register']);
    expect(JSON.parse(requests[1].data)).toEqual(payload);
    expect(requests[1].headers?.['X-XSRF-TOKEN']).toBe('csrf-token');
    expect(requests.every(request => request.withCredentials)).toBe(true);
});

test('maps 409 registration conflicts to a Portuguese error message', async () => {
    responder = request => request.url === '/api/auth/register'
        ? response(request, { detail: 'Username or email is already registered' }, 409) : normalResponse(request);
    let caughtError: unknown;
    try {
        await register({
            username: 'wilson',
            name: 'Wilson',
            email: 'test@example.com',
            password: 'strong-password-123',
            birthDate: null,
        });
    } catch (error) {
        caughtError = error;
    }
    expect(caughtError).toBeDefined();
    expect(apiErrorMessage(caughtError, 'Erro')).toBe('Usuário ou e-mail já cadastrado.');
});
