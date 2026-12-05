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

function renderResumo() {
    const store = configureStore({ reducer: {
        home: homeReducer, cartoes: cartoesReducer, auth: authReducer, carteira: carteiraReducer,
    } });
    return { store, ...render(<Provider store={store}>
        <MemoryRouter initialEntries={['/resumo/month-1']}>
            <Navigation />
            <Routes><Route path="/resumo/:id" element={<Resumo />} /></Routes>
        </MemoryRouter>
    </Provider>) };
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

it('shows server totals, debit and credit subtitles, received income and a separate future forecast', async () => {
    renderResumo();
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), 1000);
    const expenses = screen.getByRole('article', { name: 'Gastos' });
    expectAmount(expenses, 350);
    expect(within(expenses).getByText('Gastos no débito')).toBeInTheDocument();
    expect(within(expenses).getByText('Gastos no crédito')).toBeInTheDocument();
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
    const view = renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    for (const [status, expected] of [['Pago', 900], ['Não Pago', 1000]] as const) {
        fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
        fireEvent.click(screen.getByRole('button', { name: `Alterar status de Mercado para ${status}` }));
        await waitFor(() => expect(view.store.getState().home.balanco?.availableBalance).toBe(expected));
        fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
        expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), expected);
    }
    view.unmount();
    renderResumo();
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
    const { store } = renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    for (const [label, expected] of [['Pagar fatura', 750], ['Desfazer quitação', 1000]] as const) {
        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        fireEvent.click(await screen.findByRole('button', { name: label }));
        await waitFor(() => expect(store.getState().home.balanco?.availableBalance).toBe(expected));
        fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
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
    renderResumo();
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
    const { store } = renderResumo();
    await screen.findByRole('heading', { name: 'Dezembro' });
    expect(screen.getByRole('status')).toHaveTextContent('Atualizando balanço');
    fireEvent.click(screen.getByRole('button', { name: 'Abrir janeiro' }));
    expectAmount(await screen.findByRole('article', { name: 'Sobrou para o mês' }), 4321);
    await act(async () => { finishOld({ data: initialBalance }); });
    expect(store.getState().home.balanco?.monthUuid).toBe('month-2');
    expectAmount(availableCard(), 4321);
});

it('keeps the balance and expense when the confirmed deletion fails', async () => {
    (api.delete as jest.Mock).mockRejectedValue(new Error('offline'));
    const { store } = renderResumo();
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
    const { store, unmount } = renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
    fireEvent.click(screen.getByRole('button', { name: 'Excluir gasto Mercado' }));
    const dialog = await screen.findByRole('dialog', { name: 'Excluir gasto' });
    expect(api.delete).not.toHaveBeenCalled();
    fireEvent.click(within(dialog).getByRole('button', { name: 'Excluir' }));
    await waitFor(() => expect(store.getState().home.balanco?.debitExpenseTotal).toBe(0));
    expect(store.getState().home.planilhas.gastos).toHaveLength(0);
    fireEvent.click(screen.getByRole('tab', { name: /Balanço/i }));
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), 250);
    unmount();
    const reopened = renderResumo();
    await screen.findByRole('article', { name: 'Sobrou para o mês' });
    expect(reopened.store.getState().home.planilhas.gastos).toHaveLength(0);
    expectAmount(screen.getByRole('article', { name: 'Gastos' }), 250);
});

it('refreshes the balance from the server after editing an expense amount', async () => {
    (api.put as jest.Mock).mockImplementation((_url: string, payload: any) => {
        transactions = [{ ...transactions[0], ...payload }];
        balance = { ...balance, debitExpenseTotal: payload.amount, expenseTotal: payload.amount + 250 };
        return Promise.resolve({ data: transactions[0] });
    });
    const { store } = renderResumo();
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
    expectAmount(await screen.findByRole('article', { name: 'Gastos' }), 450);
});
