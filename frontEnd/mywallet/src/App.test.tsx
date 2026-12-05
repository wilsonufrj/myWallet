import React from 'react';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import '@testing-library/jest-dom';
import { Provider } from 'react-redux';
import { configureStore } from '@reduxjs/toolkit';
import authReducer from './pages/Login/authSlice';
import carteiraReducer from './pages/Carteira/carteiraSlice';
import homeReducer from './pages/Home/homeSlice';
import App from './App';
import { store } from './redux/store';
import { loginUser, sessionExpired } from './pages/Login/authSlice';
import { api, apiErrorMessage, endSession, login, register, restoreSession } from './services/api';

jest.mock('./services/api', () => ({
    login: jest.fn(),
    register: jest.fn(),
    restoreSession: jest.fn(),
    endSession: jest.fn(),
    setSessionExpiredHandler: jest.fn(),
    apiErrorMessage: jest.fn(() => 'Usuário ou senha inválidos.'),
    api: { get: jest.fn(), post: jest.fn(), put: jest.fn(), delete: jest.fn() },
}));

const user = { uuid: 'c33bf611-e0ae-4d6f-889b-9c40657e5a69', username: 'wilson', name: 'Wilson', email: 'test@example.com', birthDate: null };

beforeEach(() => {
    jest.clearAllMocks();
    (apiErrorMessage as jest.Mock).mockReturnValue('Usuário ou senha inválidos.');
    // CRA's jsdom predates CSS layers used by PrimeReact. Keep other errors visible.
    const originalError = console.error;
    jest.spyOn(console, 'error').mockImplementation((...args) => {
        if (String(args[0]).includes('Could not parse CSS stylesheet')) return;
        originalError(...args);
    });
    store.dispatch(sessionExpired());
    window.history.replaceState({}, '', '/carteira');
    (api.get as jest.Mock).mockResolvedValue({ data: [] });
});

afterEach(() => { jest.restoreAllMocks(); });

function renderApp() {
    return render(<Provider store={store}><App /></Provider>);
}

function submitLogin() {
    fireEvent.change(screen.getByLabelText('Usuário'), { target: { value: 'wilson' } });
    fireEvent.change(screen.getByLabelText('Senha'), { target: { value: 'secret' } });
    fireEvent.submit(screen.getByRole('button', { name: 'Entrar' }).closest('form')!);
}

test('redirects anonymous access to a protected page to the login form', async () => {
    renderApp();
    expect(await screen.findByRole('button', { name: 'Entrar' })).toBeDisabled();
    expect(window.location.pathname).toBe('/login');
    expect(api.get).not.toHaveBeenCalled();
});

test('shows credential errors without authenticating the user', async () => {
    (login as jest.Mock).mockRejectedValue(new Error('Unauthorized'));
    renderApp();
    submitLogin();
    expect(await screen.findByRole('alert')).toHaveTextContent('Usuário ou senha inválidos.');
    expect(store.getState().auth.isAuthenticated).toBe(false);
    expect(window.location.pathname).toBe('/login');
});

test('blocks duplicate submits, then opens wallets and performs server logout', async () => {
    let complete!: (value: typeof user) => void;
    (login as jest.Mock).mockImplementation(() => new Promise(resolve => { complete = resolve; }));
    (endSession as jest.Mock).mockResolvedValue(undefined);
    (api.get as jest.Mock).mockResolvedValue({ data: [{ uuid: 'wallet-uuid', name: 'Minha carteira', months: [] }] });
    renderApp();
    submitLogin();
    expect(screen.getByLabelText('Usuário')).toBeDisabled();
    fireEvent.submit(screen.getByRole('button', { name: 'Entrar' }).closest('form')!);
    expect(login).toHaveBeenCalledTimes(1);
    expect(login).toHaveBeenCalledWith('wilson', 'secret');
    complete(user);
    expect(await screen.findByRole('link', { name: 'Minha carteira' })).toBeInTheDocument();
    expect(window.location.pathname).toBe('/carteira');
    expect(api.get).toHaveBeenCalledWith('/api/wallet');
    expect(store.getState().auth.user?.uuid).toBe(user.uuid);
    fireEvent.click(screen.getByRole('button', { name: 'Sair' }));
    expect(await screen.findByRole('button', { name: 'Entrar' })).toBeInTheDocument();
    expect(endSession).toHaveBeenCalledTimes(1);
    expect(store.getState().carteira.carteiras).toEqual([]);
    expect(store.getState().auth.user).toBeNull();
    expect(window.location.pathname).toBe('/login');
});

test('waits for session restoration before rendering a protected deep link', async () => {
    let complete!: (value: typeof user) => void;
    (restoreSession as jest.Mock).mockImplementation(() => new Promise(resolve => { complete = resolve; }));
    const startupStore = configureStore({ reducer: { auth: authReducer, carteira: carteiraReducer, home: homeReducer } });
    render(<Provider store={startupStore}><App /></Provider>);
    expect(screen.getByRole('status')).toHaveTextContent('Verificando sessão...');
    expect(screen.queryByRole('button', { name: 'Entrar' })).not.toBeInTheDocument();
    expect(api.get).not.toHaveBeenCalled();
    complete(user);
    await screen.findByRole('region', { name: 'Carteiras' });
    await waitFor(() => expect(api.get).toHaveBeenCalledWith('/api/wallet'));
    expect(window.location.pathname).toBe('/carteira');
});

test('opens the login form when startup has no valid refresh session', async () => {
    (restoreSession as jest.Mock).mockRejectedValue(new Error('No refresh cookie'));
    const startupStore = configureStore({ reducer: { auth: authReducer, carteira: carteiraReducer, home: homeReducer } });
    render(<Provider store={startupStore}><App /></Provider>);
    expect(await screen.findByRole('button', { name: 'Entrar' })).toBeInTheDocument();
    expect(startupStore.getState().auth.isAuthenticated).toBe(false);
    expect(window.location.pathname).toBe('/login');
    expect(api.get).not.toHaveBeenCalled();
});

test('keeps the sidebar available while switching wallets and links to their months', async () => {
    const walletA = { uuid: 'wallet-a', name: 'Pessoal', months: [{ uuid: 'month-a', name: 'Janeiro', year: 2026 }] };
    const walletB = { uuid: 'wallet-b', name: 'Família', months: [{ uuid: 'month-b', name: 'Fevereiro', year: 2026 }] };
    (api.get as jest.Mock).mockImplementation((path: string) => Promise.resolve({
        data: path === '/api/wallet' ? [walletA, walletB] : path === '/api/wallet/wallet-a' ? walletA : walletB,
    }));
    store.dispatch(loginUser.fulfilled(user, 'sidebar-session', { username: 'wilson', password: '' }));
    renderApp();
    const navigation = screen.getByRole('navigation', { name: 'Carteiras e meses' });
    const personalWallet = await within(navigation).findByRole('link', { name: 'Pessoal' });
    expect(within(navigation).getByRole('link', { name: 'Janeiro 2026' })).toHaveAttribute('href', '/resumo/month-a');
    fireEvent.click(personalWallet);
    expect(await screen.findByRole('region', { name: 'Meses da carteira Pessoal' })).toBeInTheDocument();
    expect(personalWallet).toHaveAttribute('aria-current', 'page');
    fireEvent.click(within(navigation).getByRole('link', { name: 'Família' }));
    expect(await screen.findByRole('region', { name: 'Meses da carteira Família' })).toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'Família' })).toHaveAttribute('aria-current', 'page');
    expect(personalWallet).not.toHaveAttribute('aria-current');
    expect((api.get as jest.Mock).mock.calls.filter(([path]) => path === '/api/wallet')).toHaveLength(1);
    fireEvent.click(within(navigation).getByRole('button', { name: 'Recolher meses de Família' }));
    expect(within(navigation).queryByRole('link', { name: 'Fevereiro 2026' })).not.toBeInTheDocument();
    fireEvent.click(within(navigation).getByRole('button', { name: 'Expandir meses de Família' }));
    expect(within(navigation).getByRole('link', { name: 'Fevereiro 2026' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Abrir menu' }));
    expect(screen.getByRole('button', { name: 'Fechar menu' })).toHaveAttribute('aria-expanded', 'true');
    fireEvent.click(within(navigation).getByRole('link', { name: 'Todas as carteiras' }));
    expect(await screen.findByRole('region', { name: 'Carteiras' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Abrir menu' })).toHaveAttribute('aria-expanded', 'false');
});

test('prefills the right editor and updates the wallet card and navigation after saving', async () => {
    const month = { uuid: 'month-a', name: 'Janeiro', year: 2026 };
    const wallet = { uuid: 'wallet-a', name: 'Pessoal', months: [month] };
    (api.get as jest.Mock).mockResolvedValue({ data: [wallet] });
    (api.put as jest.Mock).mockResolvedValue({ data: { ...wallet, name: 'Viagens' } });
    store.dispatch(loginUser.fulfilled(user, 'edit-session', { username: 'wilson', password: '' }));
    renderApp();
    fireEvent.click(await screen.findByRole('button', { name: 'Editar Pessoal' }));
    const editor = await screen.findByRole('complementary', { name: 'Editar carteira' });
    expect(within(editor).getByLabelText('Nome da carteira')).toHaveValue('Pessoal');
    expect(within(editor).getByRole('button', { name: 'Salvar alterações' })).toBeDisabled();
    fireEvent.change(within(editor).getByLabelText('Nome da carteira'), { target: { value: '  Viagens  ' } });
    fireEvent.click(within(editor).getByRole('button', { name: 'Salvar alterações' }));
    await waitFor(() => expect(api.put).toHaveBeenCalledWith('/api/wallet/wallet-a', { name: 'Viagens' }));
    expect(await screen.findByRole('heading', { name: 'Viagens' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Viagens' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Janeiro 2026' })).toBeInTheDocument();
    await waitFor(() => expect(screen.queryByRole('complementary', { name: 'Editar carteira' })).not.toBeInTheDocument());
    expect(screen.queryByText('Carteiras Pessoais')).not.toBeInTheDocument();
});

test('keeps changes in the editor when saving fails and lets the user cancel without changing the wallet', async () => {
    const wallet = { uuid: 'wallet-a', name: 'Pessoal', months: [] };
    (api.get as jest.Mock).mockResolvedValue({ data: [wallet] });
    (api.put as jest.Mock).mockRejectedValue(new Error('Server unavailable'));
    (apiErrorMessage as jest.Mock).mockReturnValue('Não foi possível salvar as alterações.');
    store.dispatch(loginUser.fulfilled(user, 'edit-session', { username: 'wilson', password: '' }));
    renderApp();
    fireEvent.click(await screen.findByRole('button', { name: 'Editar Pessoal' }));
    const editor = await screen.findByRole('complementary', { name: 'Editar carteira' });
    fireEvent.change(within(editor).getByLabelText('Nome da carteira'), { target: { value: 'Casa' } });
    fireEvent.click(within(editor).getByRole('button', { name: 'Salvar alterações' }));
    expect(await within(editor).findByRole('alert')).toHaveTextContent('Não foi possível salvar as alterações.');
    expect(within(editor).getByLabelText('Nome da carteira')).toHaveValue('Casa');
    expect(screen.getByRole('heading', { name: 'Pessoal' })).toBeInTheDocument();
    fireEvent.click(within(editor).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() => expect(screen.queryByRole('complementary', { name: 'Editar carteira' })).not.toBeInTheDocument());
    expect(store.getState().carteira.carteiras[0].name).toBe('Pessoal');
    expect(store.getState().carteira.error).toBeNull();
});

test('creates a wallet from the same drawer and adds it to the home and navigation', async () => {
    const wallet = { uuid: 'wallet-new', name: 'Casa', months: [] };
    (api.post as jest.Mock).mockResolvedValue({ data: wallet });
    store.dispatch(loginUser.fulfilled(user, 'create-session', { username: 'wilson', password: '' }));
    renderApp();
    await screen.findByRole('button', { name: 'Criar carteira' });
    fireEvent.click(screen.getByRole('button', { name: 'Adicionar carteira' }));
    const editor = await screen.findByRole('complementary', { name: 'Nova carteira' });
    expect(within(editor).getByLabelText('Nome da carteira')).toHaveValue('');
    fireEvent.change(within(editor).getByLabelText('Nome da carteira'), { target: { value: 'Casa' } });
    fireEvent.click(within(editor).getByRole('button', { name: 'Criar carteira' }));
    await waitFor(() => expect(api.post).toHaveBeenCalledWith('/api/wallet', { name: 'Casa' }));
    expect(await screen.findByRole('heading', { name: 'Casa' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Casa' })).toBeInTheDocument();
});

test('requires confirmation before deleting a wallet', async () => {
    const wallet = { uuid: 'wallet-a', name: 'Pessoal', months: [] };
    (api.get as jest.Mock).mockResolvedValue({ data: [wallet] });
    (api.delete as jest.Mock).mockResolvedValue({});
    store.dispatch(loginUser.fulfilled(user, 'delete-wallet-session', { username: 'wilson', password: '' }));
    renderApp();

    fireEvent.click(await screen.findByRole('button', { name: 'Excluir Pessoal' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('Excluir carteira')).toBeInTheDocument();
    expect(api.delete).not.toHaveBeenCalled();

    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(api.delete).not.toHaveBeenCalled();
    expect(screen.getByRole('heading', { name: 'Pessoal' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Excluir Pessoal' }));
    const confirmDialog = await screen.findByRole('dialog');
    fireEvent.click(within(confirmDialog).getByRole('button', { name: 'Excluir' }));

    await waitFor(() => expect(api.delete).toHaveBeenCalledWith('/api/wallet/wallet-a'));
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Pessoal' })).not.toBeInTheDocument());
});

test('requires confirmation before deleting a month', async () => {
    const month = { uuid: 'month-a', name: 'Janeiro', year: 2026, transactions: [] };
    const wallet = { uuid: 'wallet-a', name: 'Pessoal', months: [month] };
    (api.get as jest.Mock).mockImplementation((path: string) => Promise.resolve({
        data: path === '/api/wallet' ? [wallet] : wallet,
    }));
    (api.delete as jest.Mock).mockResolvedValue({});
    window.history.replaceState({}, '', '/mes/wallet-a');
    store.dispatch(loginUser.fulfilled(user, 'delete-month-session', { username: 'wilson', password: '' }));
    renderApp();

    fireEvent.click(await screen.findByRole('button', { name: 'Excluir Janeiro 2026' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByText('Excluir mês')).toBeInTheDocument();
    expect(api.delete).not.toHaveBeenCalled();

    fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
    expect(api.delete).not.toHaveBeenCalled();
    expect(screen.getByRole('heading', { name: 'Janeiro' })).toBeInTheDocument();

    fireEvent.click(screen.getByRole('button', { name: 'Excluir Janeiro 2026' }));
    const confirmDialog = await screen.findByRole('dialog');
    fireEvent.click(within(confirmDialog).getByRole('button', { name: 'Excluir' }));

    await waitFor(() => expect(api.delete).toHaveBeenCalledWith('/api/month/month-a'));
    await waitFor(() => expect(screen.queryByRole('heading', { name: 'Janeiro' })).not.toBeInTheDocument());
});
