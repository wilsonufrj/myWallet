import React from 'react';
import '@testing-library/jest-dom';
import { act, render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { Provider } from 'react-redux';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { configureStore } from '@reduxjs/toolkit';
import homeReducer from '../Home/homeSlice';
import authReducer from '../Login/authSlice';
import carteiraReducer from '../Carteira/carteiraSlice';
import cartoesReducer from '../Cartoes/cartoesSlice';
import { api } from '../../services/api';
import Resumo from './Resumo';
import { Transacao } from '../../domain/Transacao';

jest.mock('../../components/FinancialDashboard', () => () => null);

jest.mock('primereact/chart', () => ({
    Chart: () => <div data-testid="mock-chart" />,
}));

const testBalance = {
    monthUuid: 'month-1', year: 2026, month: 2,
    incomeTotal: 5000, receivedIncomeTotal: 5000,
    debitExpenseTotal: 350, creditExpenseTotal: 0, expenseTotal: 350,
    investmentTotal: 600, availableBalance: 4650,
    nextMonth: { year: 2026, month: 3, projectedBalance: -100 },
};

function renderResumo() {
    const testStore = configureStore({
        reducer: {
            home: homeReducer,
            auth: authReducer,
            carteira: carteiraReducer,
            cartoes: cartoesReducer,
        },
    });

    return {
        store: testStore,
        ...render(
            <Provider store={testStore}>
                <MemoryRouter initialEntries={['/resumo/month-1']}>
                    <Routes>
                        <Route path="/resumo/:id" element={<Resumo />} />
                    </Routes>
                </MemoryRouter>
            </Provider>
        ),
    };
}

function mockPersistedTransaction(income: boolean) {
    let transaction: Transacao = {
        uuid: 'tx-persisted', date: '2026-12-01', description: 'Original', amount: 100,
        bank: 'ITAU', status: 'UNPAID', responsiblePerson: 'Wilson',
        income, transactionType: 'DEBIT', paymentMethod: 'CASH', installments: 1,
        recurringCategory: income ? 'RECURRING_INCOME' : 'FIXED_EXPENSE',
    };
    (api.get as jest.Mock).mockImplementation((url: string) => Promise.resolve({
        data: url.endsWith('/balance') ? testBalance : url.startsWith('/api/month/') ? {
            uuid: 'month-1', name: 'Dezembro', year: 2026,
            wallet: { uuid: 'wallet-1' }, transactions: [transaction],
        } : [],
    }));
    (api.put as jest.Mock).mockImplementation((_url: string, payload: any) => {
        transaction = { ...transaction, ...payload };
        return Promise.resolve({ data: transaction });
    });
}

describe('Resumo (Balanço, Planilhas e Rateio)', () => {
    beforeEach(() => {
        const originalError = console.error;
        jest.spyOn(console, 'error').mockImplementation((...args) => {
            if (String(args[0]).includes('Could not parse CSS stylesheet')) return;
            originalError(...args);
        });
        jest.spyOn(api, 'delete').mockResolvedValue({} as any);
        let transactions: Transacao[] = [];
        jest.spyOn(api, 'get').mockImplementation((url: string) => Promise.resolve({
            data: url.endsWith('/balance') ? testBalance : url.startsWith('/api/month/') ? {
                uuid: 'month-1',
                name: 'Janeiro',
                year: 2026,
                transactions,
                wallet: { uuid: 'wallet-1' },
            } : [],
        }) as any);
        jest.spyOn(api, 'post').mockImplementation((_url: string, payload: any) => {
            const saved = { ...payload, uuid: `tx-${transactions.length + 1}` };
            transactions = [...transactions, saved];
            return Promise.resolve({ data: saved }) as any;
        });
        jest.spyOn(api, 'put').mockImplementation((url: string, payload: any) => {
            const uuid = url.split('/').pop();
            const saved = { ...payload, uuid };
            transactions = transactions.map(item => item.uuid === uuid ? saved : item);
            return Promise.resolve({ data: saved }) as any;
        });
    });

    afterEach(() => {
        jest.restoreAllMocks();
    });

    it('renders header, tabs, and allows adding ganhos/gastos and toggling rateio status', async () => {
        const { store } = renderResumo();

        expect(await screen.findByRole('heading', { name: 'Janeiro' })).toBeInTheDocument();
        expect(screen.getByText('2026')).toBeInTheDocument();

        // Switch to Planilhas tab
        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        expect(screen.getByRole('heading', { name: 'Ganhos' })).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: 'Gastos' })).toBeInTheDocument();

        // Add a ganho via Sidebar
        fireEvent.click(screen.getAllByRole('button', { name: 'Novo ganho' })[0]);
        expect(await screen.findByRole('heading', { name: 'Novo ganho' })).toBeInTheDocument();

        fireEvent.change(screen.getByLabelText(/Descrição/i), { target: { value: 'Salário' } });
        const ganhoValorInput = screen.getByLabelText(/Valor/i);
        fireEvent.focus(ganhoValorInput);
        fireEvent.change(ganhoValorInput, { target: { value: '5000' } });
        fireEvent.blur(ganhoValorInput);
        fireEvent.click(screen.getByText('Selecione o banco', { selector: 'span' }));
        fireEvent.click(await screen.findByText('Nubank', { selector: 'span' }));

        fireEvent.click(screen.getByRole('button', { name: 'Salvar ganho' }));

        await waitFor(() => {
            expect(store.getState().home.planilhas.ganhos).toHaveLength(1);
        });
        const ganhosSection = screen.getByRole('region', { name: 'Ganhos' });
        expect(within(ganhosSection).getByText('Salário')).toBeInTheDocument();

        // Add a gasto via Sidebar
        const gastosSection = screen.getByRole('region', { name: 'Gastos' });
        fireEvent.click(within(gastosSection).getAllByRole('button', { name: 'Novo gasto' })[0]);
        expect(await screen.findByRole('heading', { name: 'Novo gasto' })).toBeInTheDocument();

        const gastoDialog = screen.getByRole('complementary', { name: 'Novo gasto' });
        const responsavelInput = within(gastoDialog).getByLabelText(/Responsável/i);
        expect(responsavelInput.tagName).toBe('INPUT');
        fireEvent.change(responsavelInput, { target: { value: 'Maria' } });
        fireEvent.change(within(gastoDialog).getByLabelText(/Descrição/i), { target: { value: 'Supermercado' } });
        const gastoValorInput = within(gastoDialog).getByLabelText(/Valor/i);
        fireEvent.focus(gastoValorInput);
        fireEvent.change(gastoValorInput, { target: { value: '450' } });
        fireEvent.blur(gastoValorInput);
        fireEvent.click(within(gastoDialog).getByText('Selecione', { selector: 'span' }));
        fireEvent.click(await screen.findByText('Nubank', { selector: 'span' }));

        fireEvent.click(within(gastoDialog).getByRole('button', { name: 'Salvar gasto' }));

        await waitFor(() => {
            expect(store.getState().home.planilhas.gastos).toHaveLength(1);
        });
        expect(store.getState().home.planilhas.gastos[0].responsavel).toBe('Maria');
        expect(within(gastosSection).getByText('Supermercado')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Maria')).toBeInTheDocument();

        // Switch to Rateio tab and toggle payment status
        fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
        const rateioSection = screen.getByRole('region', { name: 'Lançamentos do rateio' });
        expect(within(rateioSection).getByText('Supermercado')).toBeInTheDocument();

        const statusBtn = within(rateioSection).getByRole('button', {
            name: /Alterar status de Supermercado para Pago/i,
        });
        fireEvent.click(statusBtn);

        await waitFor(() => {
            expect(store.getState().home.planilhas.gastos[0].status).toBe('Pago');
        });
        expect(api.put).toHaveBeenCalledWith('/api/transaction/tx-2', expect.objectContaining({
            status: 'PAID', month: { uuid: 'month-1' }, income: false,
        }));
    });

    it('loads month transactions from API into Balanço, Planilhas, and Rateio', async () => {
        (api.get as jest.Mock).mockResolvedValueOnce({
            data: {
                uuid: 'month-2',
                name: 'Fevereiro',
                year: 2026,
                wallet: { uuid: 'wallet-1' },
                transactions: [
                    {
                        uuid: 'tx-1',
                        date: '2026-02-05',
                        description: 'Salary',
                        amount: 5000,
                        installments: 1,
                        income: true,
                        bank: 'ITAU',
                        paymentMethod: 'PIX',
                        status: 'PAID',
                        responsiblePerson: 'Admin',
                        transactionType: 'CREDIT',
                    },
                    {
                        uuid: 'tx-2',
                        date: '2026-02-08',
                        description: 'Groceries',
                        amount: 350,
                        installments: 1,
                        income: false,
                        bank: 'NUBANK',
                        paymentMethod: 'CARD',
                        status: 'PAID',
                        responsiblePerson: 'Admin',
                        transactionType: 'DEBIT',
                    },
                    {
                        uuid: 'tx-3',
                        date: '2026-02-12',
                        description: 'Savings',
                        amount: 600,
                        installments: 1,
                        income: false,
                        bank: 'ITAU',
                        paymentMethod: 'PIX',
                        status: 'UNPAID',
                        responsiblePerson: 'Gabrielle',
                        transactionType: 'INVESTMENT',
                    },
                ],
            },
        });

        const { store } = renderResumo();

        expect(await screen.findByRole('heading', { name: 'Fevereiro' })).toBeInTheDocument();
        expect(screen.getByText('3 lançamentos registrados')).toBeInTheDocument();

        expect(store.getState().home.planilhas.ganhos).toHaveLength(1);
        expect(store.getState().home.planilhas.gastos).toHaveLength(2);
        expect(store.getState().home.balanco?.incomeTotal).toBe(5000);
        expect(store.getState().home.balanco?.expenseTotal).toBe(350);
        expect(store.getState().home.balanco?.investmentTotal).toBe(600);
        expect(store.getState().home.balanco?.availableBalance).toBe(4650);

        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        const ganhosSection = screen.getByRole('region', { name: 'Ganhos' });
        const gastosSection = screen.getByRole('region', { name: 'Gastos' });
        expect(within(ganhosSection).getByText('Salary')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Groceries')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Savings')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Admin')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Gabrielle')).toBeInTheDocument();
        expect(within(ganhosSection).getByRole('button', { name: 'Clonar ganho Salary' })).toBeEnabled();
        expect(within(gastosSection).getByRole('button', { name: 'Clonar gasto Groceries' })).toBeEnabled();
        expect(within(gastosSection).getByRole('button', { name: 'Clonar gasto Savings' })).toBeEnabled();

        fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
        expect(screen.getByRole('button', { name: 'Clonar gasto Groceries' })).toBeEnabled();
    });

    it('requires confirmation before deleting ganhos and gastos transactions', async () => {
        const persistedMonth = {
                uuid: 'month-3',
                name: 'Março',
                year: 2026,
                wallet: { uuid: 'wallet-1' },
                transactions: [
                    {
                        uuid: 'tx-1',
                        date: '2026-03-05',
                        description: 'Freelance',
                        amount: 1200,
                        installments: 1,
                        income: true,
                        bank: 'ITAU',
                        paymentMethod: 'PIX',
                        status: 'PAID',
                        responsiblePerson: 'Admin',
                        transactionType: 'CREDIT',
                    },
                    {
                        uuid: 'tx-2',
                        date: '2026-03-08',
                        description: 'Aluguel',
                        amount: 1800,
                        installments: 1,
                        income: false,
                        bank: 'NUBANK',
                        paymentMethod: 'PIX',
                        status: 'UNPAID',
                        responsiblePerson: 'Admin',
                        transactionType: 'DEBIT',
                    },
                ],
        };
        (api.get as jest.Mock).mockImplementation((url: string) => Promise.resolve({
            data: url.endsWith('/balance') ? testBalance : url.startsWith('/api/month/') ? persistedMonth : [],
        }));
        (api.delete as jest.Mock).mockImplementation((url: string) => {
            persistedMonth.transactions = persistedMonth.transactions.filter(item => item.uuid !== url.split('/').pop());
            return Promise.resolve({});
        });

        const { store } = renderResumo();
        expect(await screen.findByRole('heading', { name: 'Março' })).toBeInTheDocument();

        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));

        // Ganho: cancel then confirm
        fireEvent.click(screen.getByRole('button', { name: 'Excluir ganho Freelance' }));
        let dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText('Excluir ganho')).toBeInTheDocument();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        expect(store.getState().home.planilhas.ganhos).toHaveLength(1);

        fireEvent.click(screen.getByRole('button', { name: 'Excluir ganho Freelance' }));
        dialog = await screen.findByRole('dialog');
        fireEvent.click(within(dialog).getByRole('button', { name: 'Excluir' }));
        await waitFor(() => expect(store.getState().home.planilhas.ganhos).toHaveLength(0));

        // Gasto: cancel then confirm
        fireEvent.click(screen.getByRole('button', { name: 'Excluir gasto Aluguel' }));
        dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText('Excluir gasto')).toBeInTheDocument();
        fireEvent.click(within(dialog).getByRole('button', { name: 'Cancelar' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        expect(store.getState().home.planilhas.gastos).toHaveLength(1);

        fireEvent.click(screen.getByRole('button', { name: 'Excluir gasto Aluguel' }));
        dialog = await screen.findByRole('dialog');
        fireEvent.click(within(dialog).getByRole('button', { name: 'Excluir' }));
        await waitFor(() => expect(store.getState().home.planilhas.gastos).toHaveLength(0));
        expect(api.delete).toHaveBeenCalledWith('/api/transaction/tx-1');
        expect(api.delete).toHaveBeenCalledWith('/api/transaction/tx-2');
    });

    it('leva o usuário sem cartões do cadastro de gasto no crédito até o cadastro de cartão', async () => {
        renderResumo();
        await screen.findByRole('heading', { name: 'Janeiro' });
        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        fireEvent.click(screen.getAllByRole('button', { name: 'Novo gasto' })[0]);
        const expenseSidebar = await screen.findByRole('complementary', { name: 'Novo gasto' });
        fireEvent.click(within(expenseSidebar).getByText('Débito', { selector: 'span' }));
        fireEvent.click(await screen.findByText('Crédito', { selector: 'span' }));
        expect(within(expenseSidebar).getByRole('status')).toHaveTextContent('Nenhum cartão de crédito cadastrado.');
        fireEvent.click(within(expenseSidebar).getByRole('link', { name: 'Cadastrar cartão de crédito' }));

        expect(screen.getByRole('tab', { name: /Cartões de crédito/i })).toHaveAttribute('aria-selected', 'true');
        await waitFor(() => expect(screen.queryByRole('complementary', { name: 'Novo gasto' })).not.toBeInTheDocument());
        const newCardButton = await screen.findByRole('button', { name: 'Novo cartão' });
        await waitFor(() => expect(newCardButton).toBeEnabled());
        fireEvent.click(newCardButton);
        const cardSidebar = await screen.findByRole('complementary', { name: 'Novo cartão de crédito' });
        expect(within(cardSidebar).getByRole('button', { name: 'Cadastrar cartão' })).toBeInTheDocument();
        expect(api.get).toHaveBeenCalledWith('/api/credit-card', { params: { walletUuid: 'wallet-1' } });
        expect(api.post).not.toHaveBeenCalled();
    });

    it('permite selecionar o cartão em Novo gasto do tipo Crédito nas Planilhas e salva o vínculo', async () => {
        const card = {
            uuid: 'card-nu', name: 'Nubank Principal', bank: 'NUBANK',
            paymentDay: 10, closingDaysBeforePayment: 7,
            creditLimit: 5000, usedLimit: 0, availableLimit: 5000,
            wallet: { uuid: 'wallet-1' },
        };
        let transactions: Transacao[] = [];
        (api.get as jest.Mock).mockImplementation((url: string) => Promise.resolve({
            data: url.endsWith('/balance') ? testBalance
                : url === '/api/month/month-1' ? {
                    uuid: 'month-1', name: 'Janeiro', year: 2026,
                    wallet: { uuid: 'wallet-1' }, transactions,
                } : url === '/api/credit-card' ? [card] : [],
        }));
        (api.post as jest.Mock).mockImplementation((_url: string, payload: any) => {
            const saved = { ...payload, uuid: 'tx-card' };
            transactions = [saved];
            return Promise.resolve({ data: saved });
        });

        const { store } = renderResumo();
        await screen.findByRole('heading', { name: 'Janeiro' });
        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        fireEvent.click(screen.getAllByRole('button', { name: 'Novo gasto' })[0]);
        const sidebar = await screen.findByRole('complementary', { name: 'Novo gasto' });

        expect(within(sidebar).queryByLabelText('Cartão de crédito')).not.toBeInTheDocument();
        fireEvent.click(within(sidebar).getByText('Débito', { selector: 'span' }));
        fireEvent.click(await screen.findByText('Crédito', { selector: 'span' }));
        expect(within(sidebar).getByLabelText('Cartão de crédito')).toBeInTheDocument();
        fireEvent.click(within(sidebar).getByText('Selecione um cartão de crédito', { selector: 'span' }));
        fireEvent.click(await screen.findByText('Nubank Principal (Nubank)'));
        expect(within(sidebar).getByText('Crédito', { selector: 'span' })).toBeInTheDocument();
        expect(within(sidebar).getByLabelText('Banco')).toBeDisabled();
        expect(within(sidebar).getByLabelText('Status')).toBeDisabled();
        expect(within(sidebar).getByLabelText('Parcelas')).toHaveValue('1');

        fireEvent.change(within(sidebar).getByLabelText(/Responsável/), { target: { value: 'Wilson' } });
        fireEvent.change(within(sidebar).getByLabelText(/Descrição/), { target: { value: 'Compra no cartão' } });
        const amount = within(sidebar).getByLabelText(/Valor/);
        fireEvent.focus(amount);
        fireEvent.change(amount, { target: { value: '150' } });
        fireEvent.blur(amount);
        fireEvent.click(within(sidebar).getByRole('button', { name: 'Salvar gasto' }));

        await waitFor(() => expect(api.post).toHaveBeenCalledWith('/api/transaction', expect.objectContaining({
            creditCardUuid: 'card-nu', bank: 'NUBANK', transactionType: 'CREDIT',
            paymentMethod: 'CARD', status: 'PAID', installments: 1,
            amount: 150, month: { uuid: 'month-1' },
        })));
        await waitFor(() => expect(store.getState().home.planilhas.gastos[0]?.creditCardUuid).toBe('card-nu'));
        expect(await screen.findByText('Nubank Principal', { selector: '.cc-card-badge' })).toBeInTheDocument();
    });

    it('allows associating an existing credit expense in Planilhas to a registered credit card', async () => {
        (api.get as jest.Mock).mockImplementation((url: string) => {
            if (url.endsWith('/balance')) return Promise.resolve({ data: testBalance });
            if (url === '/api/month/month-1') {
                return Promise.resolve({
                    data: {
                        uuid: 'month-1',
                        name: 'Dezembro',
                        year: 2026,
                        wallet: { uuid: 'wallet-1' },
                        transactions: [
                            {
                                uuid: 'tx-credit-1',
                                date: '2026-12-04',
                                description: 'Farmácia Crédito',
                                amount: 120,
                                installments: 1,
                                income: false,
                                bank: 'ITAU',
                                paymentMethod: 'CARD',
                                status: 'UNPAID',
                                responsiblePerson: 'Wilson',
                                transactionType: 'CREDIT',
                                creditCardUuid: null,
                            },
                        ],
                    },
                });
            }
            if (url === '/api/credit-card') {
                return Promise.resolve({
                    data: [
                        {
                            uuid: 'card-nu',
                            name: 'Nubank Principal',
                            bank: 'NUBANK',
                            paymentDay: 10,
                            closingDaysBeforePayment: 7,
                            creditLimit: 5000,
                            usedLimit: 0,
                            availableLimit: 5000,
                            wallet: { uuid: 'wallet-1' },
                        },
                    ],
                });
            }
            return Promise.resolve({ data: [] });
        });

        const putSpy = jest.spyOn(api, 'put').mockResolvedValue({
            data: {
                uuid: 'tx-credit-1',
                date: '2026-12-04',
                description: 'Farmácia Crédito',
                amount: 120,
                installments: 1,
                income: false,
                bank: 'NUBANK',
                paymentMethod: 'CARD',
                status: 'UNPAID',
                responsiblePerson: 'Wilson',
                transactionType: 'CREDIT',
                creditCardUuid: 'card-nu',
            },
        } as any);

        renderResumo();
        expect(await screen.findByRole('heading', { name: 'Dezembro' })).toBeInTheDocument();

        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        expect(await screen.findByText('Farmácia Crédito')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Editar gasto Farmácia Crédito' }));
        const sidebar = await screen.findByRole('complementary', { name: 'Editar gasto' });

        // Select the credit card in the PrimeReact dropdown
        const cardDropdown = within(sidebar).getAllByText('Selecione um cartão de crédito').find(
            el => el.tagName === 'SPAN'
        )!;
        fireEvent.click(cardDropdown);
        fireEvent.click(await screen.findByText('Nubank Principal (Nubank)'));

        fireEvent.click(within(sidebar).getByRole('button', { name: 'Salvar alterações' }));

        await waitFor(() => {
            expect(putSpy).toHaveBeenCalledWith(
                '/api/transaction/tx-credit-1',
                expect.objectContaining({
                    creditCardUuid: 'card-nu',
                    bank: 'NUBANK',
                    paymentMethod: 'CARD',
                    transactionType: 'CREDIT',
                })
            );
        });
    });

    it.each([true, false])('persiste duas edições pelo PUT e mantém os dados ao reabrir a tela (receita: %s)', async income => {
        mockPersistedTransaction(income);
        const { store, unmount } = renderResumo();
        await screen.findByRole('heading', { name: 'Dezembro' });
        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        const kind = income ? 'ganho' : 'gasto';

        for (const [before, after] of [['Original', 'Primeira edição'], ['Primeira edição', 'Segunda edição']]) {
            fireEvent.click(await screen.findByRole('button', { name: `Editar ${kind} ${before}` }));
            const editor = await screen.findByRole('complementary', { name: `Editar ${kind}` });
            fireEvent.change(within(editor).getByLabelText(/Descrição/), { target: { value: after } });
            const amountInput = within(editor).getByLabelText(/Valor/);
            fireEvent.focus(amountInput);
            fireEvent.change(amountInput, { target: { value: '250' } });
            fireEvent.blur(amountInput);
            fireEvent.click(within(editor).getByRole('button', { name: 'Salvar alterações' }));
            await waitFor(() => expect(api.put).toHaveBeenLastCalledWith('/api/transaction/tx-persisted',
                expect.objectContaining({
                    description: after, amount: 250, income, status: 'UNPAID',
                    bank: 'ITAU', date: '2026-12-01', month: { uuid: 'month-1' },
                    responsiblePerson: 'Wilson', paymentMethod: 'CASH', transactionType: 'DEBIT',
                })));
            await screen.findByRole('button', { name: `Editar ${kind} ${after}` });
        }
        expect(api.put).toHaveBeenCalledTimes(2);
        const list = income ? store.getState().home.planilhas.ganhos : store.getState().home.planilhas.gastos;
        expect(list[0].uuid).toBe('tx-persisted');
        expect(list[0].recurringCategory).toBe(income ? 'RECURRING_INCOME' : 'FIXED_EXPENSE');

        unmount();
        renderResumo();
        await screen.findByRole('heading', { name: 'Dezembro' });
        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        expect(await screen.findByRole('button', { name: `Editar ${kind} Segunda edição` })).toBeInTheDocument();
    });

    it.each([true, false])('mantém a transação original e o formulário aberto quando o PUT falha (receita: %s)', async income => {
        mockPersistedTransaction(income);
        let rejectSave!: (error: Error) => void;
        (api.put as jest.Mock).mockImplementation(() => new Promise((_resolve, reject) => { rejectSave = reject; }));
        const { store } = renderResumo();
        await screen.findByRole('heading', { name: 'Dezembro' });
        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        const kind = income ? 'ganho' : 'gasto';
        fireEvent.click(screen.getByRole('button', { name: `Editar ${kind} Original` }));
        const editor = await screen.findByRole('complementary', { name: `Editar ${kind}` });
        fireEvent.change(within(editor).getByLabelText(/Descrição/), { target: { value: 'Não salva' } });
        fireEvent.click(within(editor).getByRole('button', { name: 'Salvar alterações' }));
        expect(within(editor).getByRole('button', { name: 'Salvar alterações' })).toBeDisabled();
        expect(within(editor).getByLabelText(/Descrição/)).toBeDisabled();
        const getList = () => income ? store.getState().home.planilhas.ganhos : store.getState().home.planilhas.gastos;
        expect(getList()[0].descricao).toBe('Original');

        await act(async () => rejectSave(new Error('Falha no servidor')));
        expect(await within(editor).findByRole('alert')).toHaveTextContent(`Não foi possível salvar o ${kind}.`);
        expect(getList()[0].descricao).toBe('Original');
        expect(within(editor).getByLabelText(/Descrição/)).toHaveValue('Não salva');
        expect(within(editor).getByRole('button', { name: 'Salvar alterações' })).toBeEnabled();
    });

    it('mantém o status e mostra o erro se o PUT do rateio falhar', async () => {
        mockPersistedTransaction(false);
        (api.put as jest.Mock).mockRejectedValue(new Error('Falha no servidor'));
        const { store } = renderResumo();
        await screen.findByRole('heading', { name: 'Dezembro' });
        fireEvent.click(screen.getByRole('tab', { name: /Rateio/i }));
        fireEvent.click(screen.getByRole('button', { name: 'Alterar status de Original para Pago' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível atualizar o status do gasto.');
        expect(store.getState().home.planilhas.gastos[0].status).toBe('Nao_Pago');
        expect(screen.getByRole('button', { name: 'Alterar status de Original para Pago' })).toBeEnabled();
    });
});
