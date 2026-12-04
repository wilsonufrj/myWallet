import React from 'react';
import '@testing-library/jest-dom';
import { render, screen, fireEvent, waitFor, within } from '@testing-library/react';
import { Provider } from 'react-redux';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { configureStore } from '@reduxjs/toolkit';
import homeReducer from '../Home/homeSlice';
import authReducer from '../Login/authSlice';
import carteiraReducer from '../Carteira/carteiraSlice';
import { api } from '../../services/api';
import Resumo from './Resumo';

jest.mock('primereact/chart', () => ({
    Chart: () => <div data-testid="mock-chart" />,
}));

function renderResumo() {
    const testStore = configureStore({
        reducer: {
            home: homeReducer,
            auth: authReducer,
            carteira: carteiraReducer,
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

describe('Resumo (Balanço, Planilhas e Rateio)', () => {
    beforeEach(() => {
        jest.spyOn(api, 'get').mockResolvedValue({
            data: {
                uuid: 'month-1',
                name: 'Janeiro',
                year: 2026,
                transactions: [],
                wallet: { uuid: 'wallet-1' },
            },
        } as any);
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
        expect(store.getState().home.balanco.ganhosMes).toBe(5000);
        expect(store.getState().home.balanco.gasto).toBe(950);
        expect(store.getState().home.balanco.saldoInvestimentoMes).toBe(600);
        expect(store.getState().home.balanco.saldoAtual).toBe(4050);

        fireEvent.click(screen.getByRole('tab', { name: /Planilhas/i }));
        const ganhosSection = screen.getByRole('region', { name: 'Ganhos' });
        const gastosSection = screen.getByRole('region', { name: 'Gastos' });
        expect(within(ganhosSection).getByText('Salary')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Groceries')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Savings')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Admin')).toBeInTheDocument();
        expect(within(gastosSection).getByText('Gabrielle')).toBeInTheDocument();
    });

    it('requires confirmation before deleting ganhos and gastos transactions', async () => {
        (api.get as jest.Mock).mockResolvedValueOnce({
            data: {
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
            },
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
    });
});
