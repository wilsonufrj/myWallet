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
        fireEvent.change(within(gastoDialog).getByLabelText(/Descrição/i), { target: { value: 'Supermercado' } });
        const gastoValorInput = within(gastoDialog).getByLabelText(/Valor/i);
        fireEvent.focus(gastoValorInput);
        fireEvent.change(gastoValorInput, { target: { value: '450' } });
        fireEvent.blur(gastoValorInput);

        fireEvent.click(within(gastoDialog).getByRole('button', { name: 'Salvar gasto' }));

        await waitFor(() => {
            expect(store.getState().home.planilhas.gastos).toHaveLength(1);
        });
        expect(within(gastosSection).getByText('Supermercado')).toBeInTheDocument();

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
});
