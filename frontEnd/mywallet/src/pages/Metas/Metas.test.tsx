import React from 'react';
import '@testing-library/jest-dom';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { Provider } from 'react-redux';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { configureStore } from '@reduxjs/toolkit';
import homeReducer from '../Home/homeSlice';
import authReducer from '../Login/authSlice';
import carteiraReducer from '../Carteira/carteiraSlice';
import metasReducer from './metasSlice';
import AuthenticatedLayout from '../../components/AuthenticatedLayout';
import Metas from './Metas';
import { api } from '../../services/api';
import { Meta } from '../../domain/Meta';

const currentYear = new Date().getFullYear();

const sampleGoals: Meta[] = [
    {
        uuid: 'goal-annual-1',
        title: 'Reserva de emergência',
        description: 'Guardar 6 meses de despesas',
        year: currentYear,
        period: 'ANNUAL',
        targetAmount: 12000,
        currentAmount: 6000,
        status: 'IN_PROGRESS',
        walletUuid: null,
        walletName: null,
    },
    {
        uuid: 'goal-q1-1',
        title: 'Aporte inicial Q1',
        description: 'Investir em renda fixa',
        year: currentYear,
        period: 'Q1',
        targetAmount: 3000,
        currentAmount: 3000,
        status: 'COMPLETED',
        walletUuid: 'wallet-1',
        walletName: 'Investimentos',
    },
];

function renderWithLayout(initialPath = '/metas') {
    const testStore = configureStore({
        reducer: {
            home: homeReducer,
            auth: authReducer,
            carteira: carteiraReducer,
            metas: metasReducer,
        },
    });

    return render(
        <Provider store={testStore}>
            <MemoryRouter initialEntries={[initialPath]}>
                <Routes>
                    <Route element={<AuthenticatedLayout />}>
                        <Route path="/carteira" element={<div>Carteiras</div>} />
                        <Route path="/metas" element={<Metas />} />
                    </Route>
                </Routes>
            </MemoryRouter>
        </Provider>
    );
}

describe('Planejamento de metas (Anual e Trimestral)', () => {
    beforeEach(() => {
        jest.spyOn(api, 'get').mockImplementation((url: string) => {
            if (url === '/api/wallet') {
                return Promise.resolve({
                    data: [{ uuid: 'wallet-1', name: 'Investimentos', months: [] }],
                } as any);
            }
            if (url === '/api/goal') {
                return Promise.resolve({ data: sampleGoals } as any);
            }
            return Promise.resolve({ data: [] } as any);
        });
    });

    afterEach(() => {
        jest.restoreAllMocks();
    });

    it('exibe a aba Planejamento de metas no menu lateral e renderiza metas anuais e trimestrais', async () => {
        renderWithLayout('/metas');

        expect(screen.getByRole('link', { name: /Planejamento de metas/i })).toBeInTheDocument();
        expect(await screen.findByText('Reserva de emergência')).toBeInTheDocument();
        expect(screen.getByText('Aporte inicial Q1')).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: /1º Trimestre/i })).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: /2º Trimestre/i })).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: /3º Trimestre/i })).toBeInTheDocument();
        expect(screen.getByRole('heading', { name: /4º Trimestre/i })).toBeInTheDocument();
    });

    it('filtra metas por trimestre e por carteira', async () => {
        renderWithLayout('/metas');
        await screen.findByText('Reserva de emergência');

        fireEvent.click(screen.getByRole('tab', { name: /1º Trimestre/i }));
        expect(screen.getByText('Aporte inicial Q1')).toBeInTheDocument();
        expect(screen.queryByText('Reserva de emergência')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('tab', { name: /Visão geral/i }));
        fireEvent.change(screen.getByLabelText('Filtrar por carteira'), { target: { value: 'GENERAL' } });
        expect(screen.getByText('Reserva de emergência')).toBeInTheDocument();
        expect(screen.queryByText('Aporte inicial Q1')).not.toBeInTheDocument();
    });

    it('permite criar uma nova meta trimestral', async () => {
        const postSpy = jest.spyOn(api, 'post').mockResolvedValue({
            data: {
                uuid: 'goal-q2-1',
                title: 'Férias em família',
                description: 'Passagens e hotel',
                year: currentYear,
                period: 'Q2',
                targetAmount: 5000,
                currentAmount: 1000,
                status: 'IN_PROGRESS',
                walletUuid: 'wallet-1',
                walletName: 'Investimentos',
            },
        } as any);

        renderWithLayout('/metas');
        await screen.findByText('Reserva de emergência');

        fireEvent.click(screen.getByRole('button', { name: /Nova meta no 2º Trimestre/i }));
        fireEvent.change(screen.getByLabelText('Título da meta'), { target: { value: 'Férias em família' } });
        fireEvent.change(screen.getByLabelText('Descrição (opcional)'), { target: { value: 'Passagens e hotel' } });
        fireEvent.change(screen.getByLabelText('Valor alvo (R$)'), { target: { value: '5000' } });
        fireEvent.change(screen.getByLabelText('Valor atual (R$)'), { target: { value: '1000' } });
        fireEvent.change(screen.getByLabelText('Status'), { target: { value: 'IN_PROGRESS' } });
        fireEvent.change(screen.getByLabelText('Carteira (opcional)'), { target: { value: 'wallet-1' } });

        fireEvent.click(screen.getByRole('button', { name: /Criar meta/i }));

        await waitFor(() => {
            expect(postSpy).toHaveBeenCalledWith('/api/goal', {
                title: 'Férias em família',
                description: 'Passagens e hotel',
                year: currentYear,
                period: 'Q2',
                targetAmount: 5000,
                currentAmount: 1000,
                status: 'IN_PROGRESS',
                walletUuid: 'wallet-1',
            });
        });

        expect(await screen.findByText('Férias em família')).toBeInTheDocument();
    });

    it('permite excluir uma meta após confirmação', async () => {
        const deleteSpy = jest.spyOn(api, 'delete').mockResolvedValue({} as any);

        renderWithLayout('/metas');
        await screen.findByText('Reserva de emergência');

        fireEvent.click(screen.getByRole('button', { name: 'Excluir meta Reserva de emergência' }));
        fireEvent.click(screen.getByRole('button', { name: 'Excluir' }));

        await waitFor(() => {
            expect(deleteSpy).toHaveBeenCalledWith('/api/goal/goal-annual-1');
        });
        await waitFor(() => {
            expect(screen.queryByText('Reserva de emergência')).not.toBeInTheDocument();
        });
    });
});
