import React from 'react';
import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Provider } from 'react-redux';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { configureStore } from '@reduxjs/toolkit';
import authReducer from '../pages/Login/authSlice';
import carteiraReducer from '../pages/Carteira/carteiraSlice';
import cartoesReducer from '../pages/Cartoes/cartoesSlice';
import homeReducer from '../pages/Home/homeSlice';
import { api } from '../services/api';
import CartoesCreditoTab from './CartoesCreditoTab';
import Mes from '../pages/Mes/Mes';

function makeStore() {
    return configureStore({
        reducer: {
            auth: authReducer,
            carteira: carteiraReducer,
            cartoes: cartoesReducer,
            home: homeReducer,
        },
        preloadedState: {
            auth: {
                isAuthenticated: true,
                initialized: true,
                loading: false,
                user: { uuid: 'user-1', name: 'Wilson', username: 'wilson', email: 'w@test.com', birthDate: null },
                error: null,
            },
        },
    });
}

const sampleCard = {
    uuid: 'card-1',
    name: 'Nubank Principal',
    bank: 'NUBANK' as const,
    paymentDay: 10,
    closingDaysBeforePayment: 7,
    creditLimit: 5000,
    usedLimit: 400,
    availableLimit: 4600,
    wallet: { uuid: 'wallet-1' },
};

const sampleInvoice = {
    uuid: 'invoice-1',
    status: 'CLOSED',
    paymentTransactionUuid: 'payment-1',
    creditCardUuid: 'card-1',
    cardName: 'Nubank Principal',
    bank: 'NUBANK' as const,
    periodStart: '2026-11-04',
    closingDate: '2026-12-03',
    paymentDate: '2026-12-10',
    total: 400,
    paidTotal: 0,
    unpaidTotal: 400,
    transactions: [
        {
            uuid: 'tx-1',
            date: '2026-11-20',
            description: 'Streaming',
            amount: 150,
            installments: 1,
            installmentNumber: 1,
            bank: 'NUBANK',
            paymentMethod: 'CARD',
            status: 'PAID',
            responsiblePerson: 'Wilson',
            transactionType: 'CREDIT',
            income: false,
            month: { uuid: 'month-nov' },
            creditCardUuid: 'card-1',
            recurringTransactionUuid: 'rec-1',
            recurringCategory: 'NON_NEGOTIABLE_LUXURY',
        },
        {
            uuid: 'tx-2',
            date: '2026-11-25',
            description: 'Notebook',
            amount: 250,
            installments: 6,
            installmentNumber: 2,
            installmentGroupUuid: 'grp-1',
            bank: 'NUBANK',
            paymentMethod: 'CARD',
            status: 'PAID',
            responsiblePerson: 'Wilson',
            transactionType: 'CREDIT',
            income: false,
            month: { uuid: 'month-nov' },
            creditCardUuid: 'card-1',
        },
    ],
};

describe('CartoesCreditoTab e integração em Mes', () => {
    afterEach(() => {
        jest.restoreAllMocks();
    });

    it('renders paid credit purchases separately and settles the invoice', async () => {
        const updatedInvoice = {
            ...sampleInvoice,
            status: 'PAID',
            paidTotal: 400,
            unpaidTotal: 0,
            transactions: sampleInvoice.transactions.map(t =>
                t.uuid === 'tx-2' ? { ...t, status: 'PAID' } : t
            ),
        };
        const updatedCard = {
            ...sampleCard,
            usedLimit: 0,
            availableLimit: 5000,
        };

        let toggled = false;
        jest.spyOn(api, 'get').mockImplementation((url: string) => {
            if (url === '/api/credit-card') {
                return Promise.resolve({ data: [toggled ? updatedCard : sampleCard] }) as any;
            }
            if (url === '/api/credit-card/card-1/invoice') {
                return Promise.resolve({ data: toggled ? updatedInvoice : sampleInvoice }) as any;
            }
            return Promise.resolve({ data: {} }) as any;
        });

        const putSpy = jest.spyOn(api, 'put').mockImplementation((_url: string, body: any) => {
            toggled = true;
            return Promise.resolve({ data: { ...updatedInvoice, status: body.status } }) as any;
        });

        const onChanged = jest.fn();
        const store = makeStore();

        render(
            <Provider store={store}>
                <CartoesCreditoTab
                    walletUuid="wallet-1"
                    competenceYear={2026}
                    competenceMonth={12}
                    onTransactionsChanged={onChanged}
                />
            </Provider>
        );

        expect(await screen.findByRole('heading', { name: 'Nubank Principal' })).toBeInTheDocument();
        expect(screen.getByText(/R\$\s*5\.000,00/)).toBeInTheDocument();
        expect(screen.getByText(/R\$\s*4\.600,00/)).toBeInTheDocument();

        // Expenses table shows recurring & installment badges
        expect(await screen.findByText('Streaming')).toBeInTheDocument();
        expect(screen.getByText('Recorrente')).toBeInTheDocument();
        expect(screen.getByText('Notebook')).toBeInTheDocument();
        expect(screen.getByText('2/6')).toBeInTheDocument();

        // Toggle status directly in table
        expect(screen.getByRole('button', { name: 'Clonar gasto Streaming' })).toBeEnabled();
        expect(screen.getByRole('button', { name: 'Clonar gasto Notebook' })).toBeEnabled();
        expect(screen.queryByRole('button', { name: /Alterar status de Notebook/i })).not.toBeInTheDocument();
        expect(screen.getAllByText('Paga com crédito')).toHaveLength(2);
        const toggleBtn = screen.getByRole('button', { name: 'Pagar fatura' });
        fireEvent.click(toggleBtn);

        await waitFor(() => {
            expect(putSpy).toHaveBeenCalledWith(
                '/api/credit-card/invoice/invoice-1/payment',
                { status: 'PAID' }
            );
        });

        await waitFor(() => {
            expect(onChanged).toHaveBeenCalled();
        });
        expect(await screen.findByText('Fatura paga')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Desfazer quitação' })).toBeInTheDocument();
    });

    it('creates a new credit card and registers an installment expense', async () => {
        let cards: any[] = [];
        jest.spyOn(api, 'get').mockImplementation((url: string) => {
            if (url === '/api/credit-card') {
                return Promise.resolve({ data: cards }) as any;
            }
            if (url.includes('/invoice')) {
                return Promise.resolve({
                    data: {
                        creditCardUuid: 'card-new',
                        cardName: 'Itaú Black',
                        bank: 'ITAU',
                        periodStart: '2026-11-09',
                        closingDate: '2026-12-08',
                        paymentDate: '2026-12-15',
                        total: 0,
                        paidTotal: 0,
                        unpaidTotal: 0,
                        transactions: [],
                    },
                }) as any;
            }
            return Promise.resolve({ data: {} }) as any;
        });

        const postSpy = jest.spyOn(api, 'post').mockImplementation((url: string, payload: any) => {
            if (url === '/api/credit-card') {
                const created = {
                    uuid: 'card-new',
                    ...payload,
                    closingDaysBeforePayment: 7,
                    usedLimit: 0,
                    availableLimit: payload.creditLimit,
                };
                cards = [created];
                return Promise.resolve({ data: created }) as any;
            }
            if (url === '/api/credit-card/card-new/expenses') {
                return Promise.resolve({ data: [] }) as any;
            }
            return Promise.resolve({ data: {} }) as any;
        });

        const store = makeStore();
        render(
            <Provider store={store}>
                <CartoesCreditoTab walletUuid="wallet-1" competenceYear={2026} competenceMonth={12} />
            </Provider>
        );

        expect(await screen.findByText('Nenhum cartão de crédito cadastrado')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Novo cartão' }));
        const sidebar = await screen.findByRole('complementary', { name: 'Novo cartão de crédito' });

        fireEvent.change(within(sidebar).getByLabelText(/Nome do cartão/i), {
            target: { value: 'Itaú Black' },
        });
        const limitInput = within(sidebar).getByLabelText(/Limite total/i);
        fireEvent.focus(limitInput);
        fireEvent.change(limitInput, { target: { value: '3000' } });
        fireEvent.blur(limitInput);

        fireEvent.click(within(sidebar).getByRole('button', { name: 'Cadastrar cartão' }));

        await waitFor(() => {
            expect(postSpy).toHaveBeenCalledWith(
                '/api/credit-card',
                expect.objectContaining({
                    name: 'Itaú Black',
                    creditLimit: 3000,
                    wallet: { uuid: 'wallet-1' },
                })
            );
        });

        expect(await screen.findByRole('heading', { name: 'Itaú Black' })).toBeInTheDocument();

        // Create an expense on the card
        fireEvent.click(screen.getAllByRole('button', { name: 'Novo gasto' })[0]);
        const expenseSidebar = await screen.findByRole('complementary', { name: 'Novo gasto no cartão' });

        const amountInput = within(expenseSidebar).getByLabelText(/Valor/i);
        fireEvent.focus(amountInput);
        fireEvent.change(amountInput, { target: { value: '600' } });
        fireEvent.blur(amountInput);

        const installmentsInput = within(expenseSidebar).getByLabelText(/Parcelas/i);
        fireEvent.focus(installmentsInput);
        fireEvent.change(installmentsInput, { target: { value: '3' } });
        fireEvent.blur(installmentsInput);

        fireEvent.change(within(expenseSidebar).getByLabelText(/Descrição/i), {
            target: { value: 'Celular' },
        });

        fireEvent.click(within(expenseSidebar).getByRole('button', { name: 'Salvar gasto' }));

        await waitFor(() => {
            expect(postSpy).toHaveBeenCalledWith(
                '/api/credit-card/card-new/expenses',
                expect.objectContaining({
                    description: 'Celular',
                    amount: 600,
                    installments: 3,
                    responsiblePerson: 'Wilson',
                    status: 'PAID',
                })
            );
        });
    });

    it('supports deleting an entire installment group and switching to Cartões de crédito tab in Mes', async () => {
        jest.spyOn(api, 'get').mockImplementation((url: string) => {
            if (url === '/api/wallet/wallet-1') {
                return Promise.resolve({
                    data: { uuid: 'wallet-1', name: 'Pessoal', months: [], creditCards: [sampleCard] },
                }) as any;
            }
            if (url === '/api/credit-card') {
                return Promise.resolve({ data: [sampleCard] }) as any;
            }
            if (url === '/api/credit-card/card-1/invoice') {
                return Promise.resolve({ data: sampleInvoice }) as any;
            }
            return Promise.resolve({ data: {} }) as any;
        });

        const deleteSpy = jest.spyOn(api, 'delete').mockResolvedValue({} as any);
        const store = makeStore();

        render(
            <Provider store={store}>
                <MemoryRouter initialEntries={['/mes/wallet-1']}>
                    <Routes>
                        <Route path="/mes/:id" element={<Mes />} />
                    </Routes>
                </MemoryRouter>
            </Provider>
        );

        const creditTab = await screen.findByRole('tab', { name: /Cartões de crédito/i });
        fireEvent.click(creditTab);

        expect(await screen.findByRole('heading', { name: 'Nubank Principal' })).toBeInTheDocument();
        expect(await screen.findByText('Notebook')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Excluir gasto Notebook' }));
        expect(await screen.findByText(/Deseja excluir apenas esta parcela ou todas as parcelas/i)).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Todas as parcelas' }));

        await waitFor(() => {
            expect(deleteSpy).toHaveBeenCalledWith('/api/credit-card/card-1/installment-group/grp-1');
        });
    });

    it('creates a recurring credit card expense and edits/displays error on blocked card deletion', async () => {
        jest.spyOn(api, 'get').mockImplementation((url: string) => {
            if (url === '/api/credit-card') {
                return Promise.resolve({ data: [sampleCard] }) as any;
            }
            if (url === '/api/credit-card/card-1/invoice') {
                return Promise.resolve({ data: sampleInvoice }) as any;
            }
            return Promise.resolve({ data: {} }) as any;
        });

        const postSpy = jest.spyOn(api, 'post').mockResolvedValue({ data: { uuid: 'rec-new' } } as any);
        jest.spyOn(api, 'delete').mockRejectedValue({
            isAxiosError: true,
            response: { data: { detail: 'Credit card cannot be deleted while it has linked expenses' } },
        });

        const store = makeStore();
        render(
            <Provider store={store}>
                <CartoesCreditoTab walletUuid="wallet-1" competenceYear={2026} competenceMonth={12} />
            </Provider>
        );

        expect(await screen.findByRole('heading', { name: 'Nubank Principal' })).toBeInTheDocument();

        // Create recurring credit card expense
        fireEvent.click(screen.getByRole('button', { name: 'Novo gasto' }));
        const sidebar = await screen.findByRole('complementary', { name: 'Novo gasto no cartão' });
        fireEvent.click(within(sidebar).getByRole('button', { name: /Gasto recorrente/i }));

        const amountInput = within(sidebar).getByLabelText(/Valor mensal/i);
        fireEvent.focus(amountInput);
        fireEvent.change(amountInput, { target: { value: '55' } });
        fireEvent.blur(amountInput);

        fireEvent.change(within(sidebar).getByLabelText(/Descrição/i), {
            target: { value: 'Spotify' },
        });

        fireEvent.click(within(sidebar).getByRole('button', { name: 'Cadastrar recorrente' }));

        await waitFor(() => {
            expect(postSpy).toHaveBeenCalledWith(
                '/api/recurring-transaction',
                expect.objectContaining({
                    description: 'Spotify',
                    amount: 55,
                    category: 'NON_NEGOTIABLE_LUXURY',
                    paymentMethod: 'CARD',
                    transactionType: 'CREDIT',
                    creditCardUuid: 'card-1',
                    bank: 'NUBANK',
                })
            );
        });

        // Attempt to delete card with linked expenses and verify error is shown
        fireEvent.click(screen.getByRole('button', { name: 'Excluir cartão Nubank Principal' }));
        fireEvent.click(await screen.findByRole('button', { name: 'Excluir' }));

        expect(await screen.findByRole('alert')).toHaveTextContent(
            /Credit card cannot be deleted while it has linked expenses/i
        );
    });

    it('associates existing unassigned credit transactions and recurring rules to a credit card', async () => {
        jest.spyOn(api, 'get').mockImplementation((url: string) => {
            if (url === '/api/credit-card') {
                return Promise.resolve({ data: [sampleCard] }) as any;
            }
            if (url === '/api/credit-card/card-1/invoice') {
                return Promise.resolve({ data: sampleInvoice }) as any;
            }
            if (url === '/api/credit-card/unassigned') {
                return Promise.resolve({
                    data: {
                        transactions: [
                            {
                                uuid: 'tx-unassigned',
                                date: '2026-11-28',
                                description: 'Compra Antiga Crédito',
                                amount: 180,
                                installments: 1,
                                bank: 'ITAU',
                                paymentMethod: 'CARD',
                                status: 'UNPAID',
                                responsiblePerson: 'Wilson',
                                transactionType: 'CREDIT',
                                income: false,
                            },
                        ],
                        recurringTransactions: [
                            {
                                uuid: 'rec-unassigned',
                                description: 'Netflix Recorrente',
                                amount: 59.9,
                                category: 'NON_NEGOTIABLE_LUXURY',
                                dayOfMonth: 12,
                                bank: 'ITAU',
                                paymentMethod: 'CARD',
                                transactionType: 'CREDIT',
                                responsiblePerson: 'Wilson',
                                income: false,
                            },
                        ],
                    },
                }) as any;
            }
            return Promise.resolve({ data: {} }) as any;
        });

        const postSpy = jest.spyOn(api, 'post').mockResolvedValue({
            data: { ...sampleCard, usedLimit: 580, availableLimit: 4420 },
        } as any);

        const store = makeStore();
        render(
            <Provider store={store}>
                <CartoesCreditoTab walletUuid="wallet-1" competenceYear={2026} competenceMonth={12} />
            </Provider>
        );

        const assignBtn = await screen.findByRole('button', { name: /Associar existentes \(2\)/i });
        fireEvent.click(assignBtn);

        const sidebar = await screen.findByRole('complementary', { name: 'Associar gastos existentes ao cartão' });
        fireEvent.click(within(sidebar).getByLabelText(/Netflix Recorrente/i));
        fireEvent.click(within(sidebar).getByLabelText(/Compra Antiga Crédito/i));

        fireEvent.click(within(sidebar).getByRole('button', { name: /Associar \(2\)/i }));

        await waitFor(() => {
            expect(postSpy).toHaveBeenCalledWith('/api/credit-card/card-1/assign-expenses', {
                transactionUuids: ['tx-unassigned'],
                recurringTransactionUuids: ['rec-unassigned'],
            });
        });
    });

    it('switches to the target invoice and shows the new expense when purchase date is after closing date', async () => {
        const decInvoice = {
            ...sampleInvoice,
            total: 0,
            paidTotal: 0,
            unpaidTotal: 0,
            transactions: [],
        };
        const janInvoice = {
            creditCardUuid: 'card-1',
            cardName: 'Nubank Principal',
            bank: 'NUBANK' as const,
            periodStart: '2026-12-04',
            closingDate: '2027-01-03',
            paymentDate: '2027-01-10',
            total: 200,
            paidTotal: 0,
            unpaidTotal: 200,
            transactions: [
                {
                    uuid: 'tx-post-closing',
                    date: '2026-12-04',
                    description: 'Compra Pós-Fechamento',
                    amount: 200,
                    installments: 1,
                    installmentNumber: 1,
                    bank: 'NUBANK',
                    paymentMethod: 'CARD',
                    status: 'UNPAID',
                    responsiblePerson: 'Wilson',
                    transactionType: 'CREDIT',
                    income: false,
                    month: { uuid: 'month-dec' },
                    creditCardUuid: 'card-1',
                },
            ],
        };

        let created = false;
        jest.spyOn(api, 'get').mockImplementation((url: string, config?: any) => {
            if (url === '/api/credit-card') {
                return Promise.resolve({
                    data: [{ ...sampleCard, usedLimit: created ? 200 : 0, availableLimit: created ? 4800 : 5000 }],
                }) as any;
            }
            if (url === '/api/credit-card/unassigned') {
                return Promise.resolve({ data: { transactions: [], recurringTransactions: [] } }) as any;
            }
            if (url === '/api/credit-card/card-1/invoice') {
                const { year, month } = config?.params || {};
                if (year === 2027 && month === 1) {
                    return Promise.resolve({ data: janInvoice }) as any;
                }
                return Promise.resolve({ data: decInvoice }) as any;
            }
            return Promise.resolve({ data: {} }) as any;
        });

        jest.spyOn(api, 'post').mockImplementation((url: string) => {
            if (url === '/api/credit-card/card-1/expenses') {
                created = true;
                return Promise.resolve({ data: janInvoice.transactions }) as any;
            }
            return Promise.resolve({ data: {} }) as any;
        });

        const store = makeStore();
        render(
            <Provider store={store}>
                <CartoesCreditoTab walletUuid="wallet-1" competenceYear={2026} competenceMonth={12} />
            </Provider>
        );

        expect(await screen.findByText(/Competência: Dezembro de 2026/i)).toBeInTheDocument();

        fireEvent.click(screen.getAllByRole('button', { name: 'Novo gasto' })[0]);
        const sidebar = await screen.findByRole('complementary', { name: 'Novo gasto no cartão' });

        const amountInput = within(sidebar).getByLabelText(/Valor/i);
        fireEvent.focus(amountInput);
        fireEvent.change(amountInput, { target: { value: '200' } });
        fireEvent.blur(amountInput);

        fireEvent.change(within(sidebar).getByLabelText(/Descrição/i), {
            target: { value: 'Compra Pós-Fechamento' },
        });

        fireEvent.click(within(sidebar).getByRole('button', { name: 'Salvar gasto' }));

        expect(await screen.findByText('Compra Pós-Fechamento')).toBeInTheDocument();
        expect(screen.getByText(/Competência: Janeiro de 2027/i)).toBeInTheDocument();
        expect(screen.getByRole('status')).toHaveTextContent(/fatura de Janeiro de 2027/i);
    });
});
