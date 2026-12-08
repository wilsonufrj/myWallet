import React from 'react';
import '@testing-library/jest-dom';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Provider } from 'react-redux';
import { configureStore } from '@reduxjs/toolkit';
import { MemoryRouter, Route, Routes, useNavigate } from 'react-router-dom';
import homeReducer from '../Home/homeSlice';
import cartoesReducer from '../Cartoes/cartoesSlice';
import authReducer from '../Login/authSlice';
import carteiraReducer from '../Carteira/carteiraSlice';
import { api } from '../../services/api';
import { MonthBalance } from '../../domain/MonthBalance';
import { Transacao } from '../../domain/Transacao';
import Resumo from './Resumo';

jest.mock('../../components/FinancialDashboard', () => () => null);

jest.mock('primereact/chart', () => ({ Chart: ({ type, data }: any) => (
    <div data-testid={`chart-${type}`} data-values={JSON.stringify(data.datasets[0].data)}>
        {data.labels.join(', ')}
    </div>
) }));

const initialBalance: MonthBalance = {
    monthUuid: 'month-1', year: 2026, month: 12, incomeTotal: 1500, receivedIncomeTotal: 1000,
    debitExpenseTotal: 100, creditExpenseTotal: 250, expenseTotal: 350,
    investmentTotal: 50, availableBalance: 1000,
    nextMonth: { year: 2027, month: 1, projectedBalance: -250 },
};
const expense: Transacao = {
    uuid: 'expense', date: '2026-12-04', description: 'Mercado', amount: 100,
    installments: 1, bank: 'NUBANK', paymentMethod: 'PIX', status: 'UNPAID',
    responsiblePerson: 'Ana', transactionType: 'DEBIT', income: false,
};
let balance: MonthBalance;
let transactions: Transacao[];

function Navigation() {
    const navigate = useNavigate();
    return <button onClick={() => navigate('/resumo/month-2')}>Abrir janeiro</button>;
}

async function openBalance() {
    const toggle = await screen.findByText('Planejado e análise de IA');
    if (!toggle.closest('details')!.open) fireEvent.click(toggle);
}

async function renderResumo({ expandPlanning = true } = {}) {
    const store = configureStore({ reducer: {
        home: homeReducer, cartoes: cartoesReducer, auth: authReducer, carteira: carteiraReducer,
    } });
    const view = { store, ...render(<Provider store={store}>
        <MemoryRouter initialEntries={['/resumo/month-1']}>
            <Navigation />
            <Routes><Route path="/resumo/:id" element={<Resumo />} /></Routes>
        </MemoryRouter>
    </Provider>) };
    if (expandPlanning) await openBalance();
    return view;
}
function availableCard() {
    return screen.getByRole('article', { name: 'Sobrou para o mês' });
}
function expectAmount(element: HTMLElement, amount: number) {
    expect(element).toHaveTextContent(amount.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' }).replace(/\s/g, ' '));
}

beforeEach(() => {
    balance = { ...initialBalance };
    transactions = [{ ...expense }];
    const originalError = console.error;
    jest.spyOn(console, 'error').mockImplementation((...args) => {
        if (String(args[0]).includes('Could not parse CSS stylesheet')) return;
        originalError(...args);
    });
    jest.spyOn(api, 'get').mockImplementation((url: string) => Promise.resolve({
        data: url.endsWith('/balance') ? { ...balance } : url.startsWith('/api/month/') ? {
            uuid: url.split('/').pop(), name: 'Dezembro', year: 2026,
            wallet: { uuid: 'wallet' }, transactions: [...transactions],
        } : [],
    }) as any);
    jest.spyOn(api, 'put').mockImplementation((_url: string, payload: any) => {
        transactions = transactions.map(item => ({ ...item, ...payload }));
        balance = { ...balance, availableBalance: payload.status === 'PAID' ? 900 : 1000 };
        return Promise.resolve({ data: transactions[0] }) as any;
    });
    jest.spyOn(api, 'delete').mockResolvedValue({} as any);
});
afterEach(() => jest.restoreAllMocks());

it('keeps all balance cards and charts visible while planning is closed, expanded and closed again', async () => {
    await renderResumo({ expandPlanning: false });
    const available = await screen.findByRole('article', { name: 'Sobrou para o mês' });
    const planning = screen.getByText('Planejado e análise de IA');
    const panel = planning.closest('details')!;
    const assertVisibleBalance = () => {
        expect(available).toBeVisible();
        ['Saldo previsto do mês seguinte', 'Ganhos do mês', 'Gastos', 'Investimentos'].forEach(name => {
            expect(screen.getByRole('article', { name })).toBeVisible();
        });
        expect(screen.getByRole('region', { name: 'Gastos por dia do mês' })).toBeVisible();
        expect(screen.getByRole('region', { name: 'Distribuição do orçamento' })).toBeVisible();
    };
    expect(panel).not.toHaveAttribute('open');
    assertVisibleBalance();
    fireEvent.click(planning);
    expect(panel).toHaveAttribute('open');
    assertVisibleBalance();
    fireEvent.click(planning);
    expect(panel).not.toHaveAttribute('open');
    assertVisibleBalance();
});

it('shows server totals, debit and credit subtitles, received income and a separate future forecast', async () => {
    await renderResumo();
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), 1000);
    const expenses = screen.getByRole('article', { name: 'Gastos' });
    expectAmount(expenses, 350);
    expect(within(expenses).getByText('Gastos no débito')).toBeInTheDocument();
    expect(within(expenses).getByText('Pago com crédito')).toBeInTheDocument();
    expectAmount(expenses, 100);
    expectAmount(expenses, 250);
    expectAmount(screen.getByRole('article', { name: 'Ganhos do mês' }), 1500);
    expect(screen.getByText(/Recebidos:/)).toHaveTextContent('1.000,00');
    const forecast = screen.getByRole('article', { name: 'Saldo previsto do mês seguinte' });
    expectAmount(forecast, -250);
    expect(forecast).toHaveTextContent('01/2027');
    expect(screen.getByTestId('chart-doughnut')).toHaveAttribute('data-values', '[100,250,50]');
});

it('refreshes the balance after paying and reversing a debit, and retains it when reopening the page', async () => {
    const view = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    for (const [status, expected] of [['Pago', 900], ['Não Pago', 1000]] as const) {
        fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
        fireEvent.click(screen.getByRole('button', { name: `Alterar status de Mercado para ${status}` }));
        await waitFor(() => expect(view.store.getState().home.balanco?.availableBalance).toBe(expected));
        fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
        await openBalance();
        expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), expected);
    }
    view.unmount();
    await renderResumo();
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), 1000);
    expect(api.get).toHaveBeenCalledWith('/api/month/month-1/balance');
});

it('refreshes credit expenses and available balance after settling and reopening an invoice', async () => {
    transactions = [{ ...expense, uuid: 'payment', description: 'Invoice payment', amount: 250,
        invoicePayment: true, creditCardInvoiceUuid: 'invoice', creditCardInvoiceStatus: 'CLOSED' }];
    (api.put as jest.Mock).mockImplementation((_url: string, payload: any) => {
        const paid = payload.status === 'PAID';
        transactions = [{ ...transactions[0], status: payload.status, creditCardInvoiceStatus: paid ? 'PAID' : 'CLOSED' }];
        balance = { ...balance, availableBalance: paid ? 750 : 1000 };
        return Promise.resolve({ data: {} });
    });
    const { store } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    for (const [label, expected] of [['Pagar fatura', 750], ['Desfazer quitação', 1000]] as const) {
        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        fireEvent.click(await screen.findByRole('button', { name: label }));
        await waitFor(() => expect(store.getState().home.balanco?.availableBalance).toBe(expected));
        fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
        await openBalance();
        expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), expected);
        expectAmount(screen.getByRole('article', { name: 'Gastos' }), 350);
    }
    expect(api.put).toHaveBeenLastCalledWith('/api/credit-card/invoice/invoice/payment', { status: 'UNPAID' });
});

it('shows a balance error and retries without displaying an invented zero balance', async () => {
    const originalGet = (api.get as jest.Mock).getMockImplementation()!;
    let failed = false;
    (api.get as jest.Mock).mockImplementation((url: string) => {
        if (url.endsWith('/balance') && !failed) {
            failed = true;
            return Promise.reject(new Error('offline'));
        }
        return originalGet(url);
    });
    await renderResumo();
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível atualizar o balanço.');
    expect(screen.queryByRole('article', { name: 'Sobrou para o mês' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), 1000);
});

it('ignores an old balance response after navigating to another month', async () => {
    let finishOld!: (value: any) => void;
    const originalGet = (api.get as jest.Mock).getMockImplementation()!;
    (api.get as jest.Mock).mockImplementation((url: string) => {
        if (url === '/api/month/month-1/balance') return new Promise(resolve => { finishOld = resolve; });
        if (url === '/api/month/month-2/balance') return Promise.resolve({ data: {
            ...initialBalance, monthUuid: 'month-2', availableBalance: 4321,
        } });
        return originalGet(url);
    });
    const { store } = await renderResumo();
    await screen.findByRole('heading', { name: 'Dezembro' });
    expect(screen.getByRole('status')).toHaveTextContent('Atualizando balanço');
    fireEvent.click(screen.getByRole('button', { name: 'Abrir janeiro' }));
    await openBalance();
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), 4321);
    await act(async () => { finishOld({ data: initialBalance }); });
    expect(store.getState().home.balanco?.monthUuid).toBe('month-2');
    expectAmount(availableCard(), 4321);
});

it('keeps the balance and expense when the confirmed deletion fails', async () => {
    (api.delete as jest.Mock).mockRejectedValue(new Error('offline'));
    const { store } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Excluir gasto Mercado' }));
    const dialog = await screen.findByRole('dialog', { name: 'Excluir gasto' });
    fireEvent.click(within(dialog).getByRole('button', { name: 'Excluir' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível excluir todos os lançamentos.');
    expect(store.getState().home.planilhas.gastos).toHaveLength(1);
    expect(store.getState().home.balanco?.availableBalance).toBe(1000);
    expect(api.delete).toHaveBeenCalledWith('/api/transaction/expense');
});

it('persists a confirmed deletion and refreshes both the list and expense totals', async () => {
    (api.delete as jest.Mock).mockImplementation(() => {
        transactions = [];
        balance = { ...balance, debitExpenseTotal: 0, expenseTotal: 250 };
        return Promise.resolve({});
    });
    const { store, unmount } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Excluir gasto Mercado' }));
    const dialog = await screen.findByRole('dialog', { name: 'Excluir gasto' });
    expect(api.delete).not.toHaveBeenCalled();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Excluir' }));
    await waitFor(() => expect(store.getState().home.balanco?.debitExpenseTotal).toBe(0));
    expect(store.getState().home.planilhas.gastos).toHaveLength(0);
    fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
    await openBalance();
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), 250);
    unmount();
    const { store: reopenedStore } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    expect(reopenedStore.getState().home.planilhas.gastos).toHaveLength(0);
    expectAmount(screen.getByRole('article', { name: 'Gastos' }), 250);
});

it('refreshes the balance from the server after editing an expense amount', async () => {
    (api.put as jest.Mock).mockImplementation((_url: string, payload: any) => {
        transactions = [{ ...transactions[0], ...payload }];
        balance = { ...balance, debitExpenseTotal: payload.amount, expenseTotal: payload.amount + 250 };
        return Promise.resolve({ data: transactions[0] });
    });
    const { store } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Editar gasto Mercado' }));
    const editor = await screen.findByRole('complementary', { name: 'Editar gasto' });
    const amount = within(editor).getByLabelText(/Valor/);
    fireEvent.focus(amount);
    fireEvent.change(amount, { target: { value: '200' } });
    fireEvent.blur(amount);
    fireEvent.click(within(editor).getByRole('button', { name: 'Salvar alterações' }));
    await waitFor(() => expect(store.getState().home.balanco?.debitExpenseTotal).toBe(200));
    fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
    await openBalance();
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), 450);
});

// These tests verify HTTP synchronization, not the backend's balance calculation.
// Server snapshots deliberately differ from the sum of the visible transactions.
it.each(['DEBIT', 'CREDIT'])('waits for the persisted %s status and fetches the selected month and balance once', async transactionType => {
    transactions = [{ ...expense, transactionType,
        paymentMethod: transactionType === 'CREDIT' ? 'CARD' : 'PIX' }];
    let finishSave!: (value: { data: Transacao }) => void;
    (api.put as jest.Mock).mockImplementation(() => new Promise(resolve => { finishSave = resolve; }));
    const { store, unmount } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });

    for (const paid of [true, false]) {
        (api.get as jest.Mock).mockClear();
        fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
        const toggle = screen.getByRole('button', { name: `Alterar status de Mercado para ${paid ? 'Pago' : 'Não Pago'}` });
        const previousBalance = store.getState().home.balanco;
        fireEvent.click(toggle);
        fireEvent.click(toggle);
        expect(toggle).toBeDisabled();
        expect(store.getState().home.planilhas.gastos[0].status).toBe(paid ? 'Nao_Pago' : 'Pago');
        expect(store.getState().home.balanco).toEqual(previousBalance);
        expect(api.get).not.toHaveBeenCalled();
        expect(api.put).toHaveBeenLastCalledWith('/api/transaction/expense', expect.objectContaining({
            status: paid ? 'PAID' : 'UNPAID', transactionType,
            month: { uuid: 'month-1' },
        }));

        const savedTransaction = { ...transactions[0], status: paid ? 'PAID' : 'UNPAID' };
        const serverBalance = { ...initialBalance, expenseTotal: paid ? 450 : 350,
            availableBalance: paid ? 900 : 1000 };
        transactions = [savedTransaction];
        balance = serverBalance;
        const completeSave = finishSave;
        await act(async () => completeSave({ data: savedTransaction }));
        await waitFor(() => expect(store.getState().home.balanco).toEqual(serverBalance));
        expect(store.getState().home.planilhas.gastos[0].status).toBe(paid ? 'Pago' : 'Nao_Pago');
        const monthCalls = (api.get as jest.Mock).mock.calls.filter(([url]: [string]) => url.startsWith('/api/month/'));
        expect(monthCalls).toEqual([['/api/month/month-1'], ['/api/month/month-1/balance']]);
        fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
        await openBalance();
        expectAmount(await screen.findByRole('article', { name: 'Gastos' }), balance.expenseTotal);
        expectAmount(availableCard(), balance.availableBalance);
        expectAmount(screen.getByRole('article', { name: 'Investimentos' }), initialBalance.investmentTotal);
        expectAmount(screen.getByRole('article', { name: 'Saldo previsto do mês seguinte' }), initialBalance.nextMonth.projectedBalance);
    }
    expect(api.put).toHaveBeenCalledTimes(2);
    unmount();
    await renderResumo();
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), balance.expenseTotal);
    expectAmount(availableCard(), balance.availableBalance);
    fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
    expect(within(screen.getByRole('region', { name: 'Gastos' })).getByText('Mercado')).toBeInTheDocument();
});

it.each(['UNPAID', 'PAID'])('preserves the %s status and all server indicators when the status request fails', async status => {
    transactions = [{ ...expense, status }];
    (api.put as jest.Mock).mockRejectedValue(new Error('offline'));
    const { store } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    const previousState = store.getState().home;
    (api.get as jest.Mock).mockClear();
    fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
    const toggleName = `Alterar status de Mercado para ${status === 'PAID' ? 'Não Pago' : 'Pago'}`;
    fireEvent.click(screen.getByRole('button', { name: toggleName }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível atualizar o status do gasto.');
    expect(screen.getByRole('button', { name: toggleName })).toBeEnabled();
    expect(store.getState().home).toEqual(previousState);
    expect(api.get).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
    await openBalance();
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), initialBalance.expenseTotal);
    expectAmount(availableCard(), initialBalance.availableBalance);
});

it('retries a failed balance refresh after a successful status change without sending the mutation again', async () => {
    const { store } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    const originalGet = (api.get as jest.Mock).getMockImplementation()!;
    (api.get as jest.Mock).mockImplementation((url: string) => url.endsWith('/balance')
        ? Promise.reject(new Error('offline')) : originalGet(url));
    fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Alterar status de Mercado para Pago' }));
    await waitFor(() => expect(store.getState().home.planilhas.gastos[0].status).toBe('Pago'));
    fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
    await openBalance();
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível atualizar o balanço.');
    expect(store.getState().home.balanco).toBeNull();
    expect(screen.queryByRole('article', { name: 'Sobrou para o mês' })).not.toBeInTheDocument();

    (api.get as jest.Mock).mockImplementation(originalGet);
    fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), balance.availableBalance);
    expect(api.put).toHaveBeenCalledTimes(1);
    expect(store.getState().home.planilhas.gastos[0].status).toBe('Pago');
});

it('uses the returned status and balance when the server does not accept the requested paid status', async () => {
    (api.put as jest.Mock).mockResolvedValue({ data: expense });
    const { store } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    (api.get as jest.Mock).mockClear();
    fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Alterar status de Mercado para Pago' }));
    await waitFor(() => expect(api.get).toHaveBeenCalledWith('/api/month/month-1/balance'));
    expect(store.getState().home.planilhas.gastos[0].status).toBe('Nao_Pago');
    fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
    await openBalance();
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), initialBalance.expenseTotal);
    expectAmount(availableCard(), initialBalance.availableBalance);
});

it('keeps pending expenses in the table while excluding them from the daily chart and invoice payments from consumption', async () => {
    transactions = [
        { ...expense, status: 'PAID' },
        { ...expense, uuid: 'pending', description: 'Conta pendente', amount: 50 },
        { ...expense, uuid: 'payment', description: 'Pagamento da fatura', amount: 250,
            invoicePayment: true, creditCardInvoiceUuid: 'invoice', creditCardInvoiceStatus: 'CLOSED' },
    ];
    await renderResumo();
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), initialBalance.expenseTotal);
    const dailyDebit: number[] = JSON.parse(screen.getByTestId('chart-bar').getAttribute('data-values')!);
    expect(dailyDebit.reduce((total, value) => total + value, 0)).toBe(100);
    fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
    const table = screen.getByRole('region', { name: 'Gastos' });
    expect(within(table).getByText('Conta pendente')).toBeInTheDocument();
    expect(within(table).getByText('Pagamento da fatura')).toBeInTheDocument();
    const footer = within(table).getByRole('row', { name: /Total de consumo/ });
    expectAmount(footer, 150);
    fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
    expect(screen.getByText('Conta pendente')).toBeInTheDocument();
    expect(screen.queryByText('Pagamento da fatura')).not.toBeInTheDocument();
});

it('preserves the card purchase status controlled by the backend and the invoice lifecycle', async () => {
    transactions = [{ ...expense, status: 'PAID', transactionType: 'CREDIT', paymentMethod: 'CARD',
        creditCardUuid: 'card', creditCardInvoiceUuid: 'invoice', creditCardInvoiceStatus: 'OPEN' }];
    await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
    const toggle = screen.getByRole('button', { name: 'Alterar status de Mercado para Não Pago' });
    expect(toggle).toBeDisabled();
    fireEvent.click(toggle);
    expect(api.put).not.toHaveBeenCalled();
});

it('does not replace unchanged server totals with a local calculation after a confirmed payment', async () => {
    (api.put as jest.Mock).mockImplementation(() => {
        transactions = [{ ...expense, status: 'PAID' }];
        return Promise.resolve({ data: transactions[0] });
    });
    const { store } = await renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    (api.get as jest.Mock).mockClear();
    fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Alterar status de Mercado para Pago' }));
    await waitFor(() => expect(api.get).toHaveBeenCalledWith('/api/month/month-1/balance'));
    expect(store.getState().home.planilhas.gastos[0].status).toBe('Pago');
    fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
    await openBalance();
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), initialBalance.expenseTotal);
    expectAmount(availableCard(), initialBalance.availableBalance);
});


it('refreshes paid investment totals and the remaining balance after payment, reversal and reopening', async () => {
    transactions = [{ ...expense, description: 'Reserva', amount: 200, transactionType: 'INVESTMENT' }];
    balance = { ...initialBalance, incomeTotal: 1000, receivedIncomeTotal: 1000,
        debitExpenseTotal: 0, creditExpenseTotal: 0, investmentTotal: 0, expenseTotal: 0,
        availableBalance: 1000 };
    (api.put as jest.Mock).mockImplementation((_url: string, payload: any) => {
        transactions = [{ ...transactions[0], ...payload }];
        const paidAmount = payload.status === 'PAID' ? 200 : 0;
        balance = { ...balance, investmentTotal: paidAmount, expenseTotal: paidAmount,
            availableBalance: 1000 - paidAmount };
        return Promise.resolve({ data: transactions[0] });
    });

    const view = await renderResumo();
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), 1000);
    expectAmount(screen.getByRole('article', { name: 'Investimentos' }), 0);
    for (const paid of [true, false, true]) {
        fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
        expect(screen.getByText('Reserva')).toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', {
            name: `Alterar status de Reserva para ${paid ? 'Pago' : 'Não Pago'}`,
        }));
        await waitFor(() => expect(view.store.getState().home.balanco?.investmentTotal).toBe(paid ? 200 : 0));
        expect(view.store.getState().home.planilhas.gastos).toHaveLength(1);
        expect(view.store.getState().home.planilhas.gastos[0].status).toBe(paid ? 'Pago' : 'Nao_Pago');
        fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
        await openBalance();
        expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), paid ? 800 : 1000);
        expectAmount(screen.getByRole('article', { name: 'Investimentos' }), paid ? 200 : 0);
        expectAmount(screen.getByRole('article', { name: 'Gastos' }), paid ? 200 : 0);
    }
    expect(api.put).toHaveBeenLastCalledWith('/api/transaction/expense', expect.objectContaining({
        status: 'PAID', transactionType: 'INVESTMENT',
    }));
    view.unmount();
    const reopened = await renderResumo();
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), 800);
    expectAmount(screen.getByRole('article', { name: 'Investimentos' }), 200);
    expect(reopened.store.getState().home.planilhas.gastos).toHaveLength(1);
});
