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

test('keeps a compact wallet sidebar while switching wallets and opening the mobile menu', async () => {
    const walletA = { uuid: 'wallet-a', name: 'Pessoal', months: [{ uuid: 'month-a', name: 'Janeiro', year: 2026 }] };
    const walletB = { uuid: 'wallet-b', name: 'Família', months: [{ uuid: 'month-b', name: 'Fevereiro', year: 2026 }] };
    (api.get as jest.Mock).mockImplementation((path: string) => Promise.resolve({
        data: path === '/api/wallet' ? [walletA, walletB] : path === '/api/wallet/wallet-a' ? walletA : walletB,
    }));
    store.dispatch(loginUser.fulfilled(user, 'sidebar-session', { username: 'wilson', password: '' }));
    renderApp();
    const navigation = screen.getByRole('navigation', { name: 'Navegação principal' });
    const personalWallet = await within(navigation).findByRole('link', { name: 'Pessoal' });
    expect(within(navigation).queryByText('Janeiro')).not.toBeInTheDocument();
    fireEvent.click(personalWallet);
    expect(await screen.findByRole('region', { name: 'Meses da carteira Pessoal' })).toBeInTheDocument();
    expect(personalWallet).toHaveAttribute('aria-current', 'page');
    fireEvent.click(within(navigation).getByRole('link', { name: 'Família' }));
    expect(await screen.findByRole('region', { name: 'Meses da carteira Família' })).toBeInTheDocument();
    expect(within(navigation).getByRole('link', { name: 'Família' })).toHaveAttribute('aria-current', 'page');
    expect(personalWallet).not.toHaveAttribute('aria-current');
    expect((api.get as jest.Mock).mock.calls.filter(([path]) => path === '/api/wallet')).toHaveLength(1);
    expect(screen.getByRole('link', { name: 'Acessar Fevereiro 2026' })).toHaveAttribute('href', '/resumo/month-b');
    fireEvent.click(within(navigation).getByRole('button', { name: 'Suas carteiras' }));
    expect(within(navigation).queryByRole('link', { name: 'Família' })).not.toBeInTheDocument();
    fireEvent.click(within(navigation).getByRole('button', { name: 'Suas carteiras' }));
    expect(within(navigation).getByRole('link', { name: 'Família' })).toBeInTheDocument();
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
    expect(screen.queryByRole('link', { name: 'Janeiro 2026' })).not.toBeInTheDocument();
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

function setupWalletMonths(months: Array<{ uuid: string; name: string; year: number; transactions?: never[] }>, query = '') {
    const wallet = { uuid: 'wallet-years', name: 'Pessoal', months };
    (api.get as jest.Mock).mockImplementation((path: string) => Promise.resolve({
        data: path === '/api/wallet' ? [wallet] : wallet,
    }));
    window.history.replaceState({}, '', `/mes/wallet-years${query}`);
    store.dispatch(loginUser.fulfilled(user, 'wallet-years-session', { username: 'wilson', password: '' }));
    renderApp();
    return wallet;
}

test('groups months by year, sorts the calendar and restores the selected year from the URL', async () => {
    const year = new Date().getFullYear();
    setupWalletMonths([
        { uuid: 'old-march', name: 'Marco', year: year - 1 },
        { uuid: 'new-december', name: 'Dezembro', year },
        { uuid: 'old-january', name: 'Janeiro', year: year - 1 },
        { uuid: 'new-march', name: 'Março', year },
        { uuid: 'old-february', name: 'Fevereiro', year: year - 1 },
    ], `?ano=${year - 1}`);
    const oldYear = await screen.findByRole('region', { name: `Meses de ${year - 1}` });
    await waitFor(() => expect(oldYear).toHaveAttribute('aria-busy', 'false'));
    expect(within(oldYear).getAllByRole('heading').map(heading => heading.textContent)).toEqual(['Janeiro', 'Fevereiro', 'Marco']);
    expect(screen.queryByRole('heading', { name: 'Dezembro' })).not.toBeInTheDocument();
    const years = screen.getByRole('group', { name: 'Selecionar ano' });
    expect(within(years).getAllByRole('button').map(button => button.textContent)).toEqual([String(year), String(year - 1)]);
    expect(within(years).getByRole('button', { name: String(year - 1) })).toHaveAttribute('aria-pressed', 'true');

    fireEvent.click(within(years).getByRole('button', { name: String(year) }));
    const newYear = screen.getByRole('region', { name: `Meses de ${year}` });
    expect(within(newYear).getAllByRole('heading').map(heading => heading.textContent)).toEqual(['Março', 'Dezembro']);
    expect(window.location.search).toBe(`?ano=${year}`);
    expect(screen.queryByRole('heading', { name: 'Janeiro' })).not.toBeInTheDocument();
    expect(screen.getByRole('link', { name: `Acessar Março ${year}` })).toHaveAttribute('href', '/resumo/new-march');
    expect(within(screen.getByRole('navigation', { name: 'Navegação principal' })).queryByText('Março')).not.toBeInTheDocument();
});

test('opens the current year by default even when future months exist', async () => {
    const year = new Date().getFullYear();
    setupWalletMonths([
        { uuid: 'future', name: 'Janeiro', year: year + 1 },
        { uuid: 'current', name: 'Dezembro', year },
    ]);
    expect(await screen.findByRole('heading', { name: 'Dezembro' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: String(year) })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByRole('heading', { name: 'Janeiro' })).not.toBeInTheDocument();
});

test('falls back to the most recent year when the URL year is missing from the wallet', async () => {
    setupWalletMonths([
        { uuid: 'older', name: 'Janeiro', year: 2021 },
        { uuid: 'latest', name: 'Fevereiro', year: 2022 },
    ], '?ano=invalid');
    expect(await screen.findByRole('heading', { name: 'Fevereiro' })).toBeInTheDocument();
    expect(screen.getByRole('button', { name: '2022' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByRole('heading', { name: 'Janeiro' })).not.toBeInTheDocument();
});

test('creates a month in the chosen year and selects the new year after saving', async () => {
    setupWalletMonths([{ uuid: 'existing', name: 'Dezembro', year: 2025 }]);
    await screen.findByRole('heading', { name: 'Dezembro' });
    await waitFor(() => expect(screen.getByRole('button', { name: 'Novo mês' })).toBeEnabled());
    fireEvent.click(screen.getByRole('button', { name: 'Novo mês' }));
    const dialog = await screen.findByRole('dialog');
    expect(within(dialog).getByLabelText('Ano')).toHaveValue(2025);
    fireEvent.change(within(dialog).getByLabelText('Nome do mês'), { target: { value: '  Janeiro  ' } });
    fireEvent.change(within(dialog).getByLabelText('Ano'), { target: { value: '' } });
    expect(within(dialog).getByRole('button', { name: 'Criar mês' })).toBeDisabled();
    fireEvent.change(within(dialog).getByLabelText('Ano'), { target: { value: '2027' } });
    (api.post as jest.Mock).mockResolvedValue({ data: {
        uuid: 'created', name: 'Janeiro', year: 2027, transactions: [], wallet: { uuid: 'wallet-years' },
    } });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Criar mês' }));
    await waitFor(() => expect(api.post).toHaveBeenCalledWith('/api/month', {
        name: 'Janeiro', year: 2027, wallet: { uuid: 'wallet-years' },
    }));
    expect(await screen.findByRole('heading', { name: 'Janeiro' })).toBeInTheDocument();
    expect(window.location.search).toBe('?ano=2027');
    expect(screen.getByRole('button', { name: '2027' })).toHaveAttribute('aria-pressed', 'true');
    expect(screen.queryByRole('heading', { name: 'Dezembro' })).not.toBeInTheDocument();
});

test('removes an empty year after deleting its last month and opens the remaining year', async () => {
    setupWalletMonths([
        { uuid: 'last-in-year', name: 'Janeiro', year: 2025 },
        { uuid: 'remaining', name: 'Dezembro', year: 2024 },
    ], '?ano=2025');
    (api.delete as jest.Mock).mockResolvedValue({});
    fireEvent.click(await screen.findByRole('button', { name: 'Excluir Janeiro 2025' }));
    const dialog = await screen.findByRole('dialog');
    fireEvent.click(within(dialog).getByRole('button', { name: 'Excluir' }));
    expect(await screen.findByRole('heading', { name: 'Dezembro' })).toBeInTheDocument();
    expect(screen.queryByRole('button', { name: '2025' })).not.toBeInTheDocument();
    expect(screen.getByRole('button', { name: '2024' })).toHaveAttribute('aria-pressed', 'true');
});


test.each([
    ['English API names', ['JANUARY', 'FEBRUARY', 'MARCH', 'APRIL', 'MAY', 'JUNE',
        'JULY', 'AUGUST', 'SEPTEMBER', 'OCTOBER', 'NOVEMBER', 'DECEMBER']],
    ['mixed Portuguese and English names', ['Janeiro', 'FEBRUARY', 'março', 'APRIL', 'Maio', 'JUNE',
        'Julho', 'AUGUST', 'Setembro', 'OCTOBER', 'Novembro', 'DECEMBER']],
])('orders canonical months chronologically for %s', async (_label, names) => {
    const year = new Date().getFullYear();
    const monthNames = names as string[];
    setupWalletMonths(monthNames.map((name, index) => ({ uuid: `calendar-month-${index}`, name, year }))
        .sort((a, b) => a.name.localeCompare(b.name, 'pt-BR')));

    const months = await screen.findByRole('region', { name: `Meses de ${year}` });
    await waitFor(() => expect(months).toHaveAttribute('aria-busy', 'false'));
    expect(within(months).getAllByRole('heading').map(heading => heading.textContent)).toEqual(monthNames);
});
