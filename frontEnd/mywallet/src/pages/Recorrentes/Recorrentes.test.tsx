import React from 'react';
import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { Provider } from 'react-redux';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { configureStore } from '@reduxjs/toolkit';
import homeReducer from '../Home/homeSlice';
import authReducer, { loginUser } from '../Login/authSlice';
import carteiraReducer from '../Carteira/carteiraSlice';
import metasReducer from '../Metas/metasSlice';
import recorrentesReducer from './recorrentesSlice';
import AuthenticatedLayout from '../../components/AuthenticatedLayout';
import Recorrentes from './Recorrentes';
import Mes from '../Mes/Mes';
import { api } from '../../services/api';
import { TransacaoRecorrente } from '../../domain/TransacaoRecorrente';

const sampleWallets = [
    { uuid: 'wallet-1', name: 'Pessoal', months: [] },
    { uuid: 'wallet-2', name: 'Casa', months: [] },
];

const sampleRecurring: TransacaoRecorrente[] = [
    {
        uuid: 'rec-1',
        wallet: { uuid: 'wallet-1', name: 'Pessoal' },
        description: 'Aluguel',
        amount: 2200,
        category: 'FIXED_EXPENSE',
        dayOfMonth: 5,
        bank: 'ITAU',
        paymentMethod: 'PIX',
        transactionType: 'DEBIT',
        responsiblePerson: 'Wilson',
        income: false,
    },
    {
        uuid: 'rec-2',
        wallet: { uuid: 'wallet-1', name: 'Pessoal' },
        description: 'Academia',
        amount: 150,
        category: 'NON_NEGOTIABLE_LUXURY',
        dayOfMonth: 10,
        bank: 'NUBANK',
        paymentMethod: 'CARD',
        transactionType: 'CREDIT',
        responsiblePerson: 'Wilson',
        income: false,
    },
    {
        uuid: 'rec-3',
        wallet: { uuid: 'wallet-1', name: 'Pessoal' },
        description: 'Salário',
        amount: 8000,
        category: 'RECURRING_INCOME',
        dayOfMonth: 1,
        bank: 'NUBANK',
        paymentMethod: 'PIX',
        transactionType: 'DEBIT',
        responsiblePerson: 'Wilson',
        income: true,
    },
];

function renderApp(initialPath = '/recorrentes') {
    const testStore = configureStore({
        reducer: {
            home: homeReducer,
            auth: authReducer,
            carteira: carteiraReducer,
            metas: metasReducer,
            recorrentes: recorrentesReducer,
        },
    });

    testStore.dispatch(
        loginUser.fulfilled(
            {
                uuid: 'user-1',
                username: 'wilson',
                name: 'Wilson',
                email: 'wilson@example.com',
                birthDate: null,
            },
            'req-1',
            { username: 'wilson', password: '' }
        )
    );

    return render(
        <Provider store={testStore}>
            <MemoryRouter initialEntries={[initialPath]}>
                <Routes>
                    <Route element={<AuthenticatedLayout />}>
                        <Route path="/carteira" element={<div>Carteiras</div>} />
                        <Route path="/recorrentes" element={<Recorrentes />} />
                        <Route path="/mes/:id" element={<Mes />} />
                    </Route>
                </Routes>
            </MemoryRouter>
        </Provider>
    );
}

describe('Transações recorrentes', () => {
    beforeEach(() => {
        const originalError = console.error;
        jest.spyOn(console, 'error').mockImplementation((...args) => {
            if (String(args[0]).includes('Could not parse CSS stylesheet')) return;
            originalError(...args);
        });

        jest.spyOn(api, 'get').mockImplementation((url: string) => {
            if (url === '/api/wallet') {
                return Promise.resolve({ data: sampleWallets } as any);
            }
            if (url === '/api/wallet/wallet-1') {
                return Promise.resolve({ data: sampleWallets[0] } as any);
            }
            if (url === '/api/recurring-transaction') {
                return Promise.resolve({ data: sampleRecurring } as any);
            }
            return Promise.resolve({ data: [] } as any);
        });
    });

    afterEach(() => {
        jest.restoreAllMocks();
    });

    it('exibe link no menu lateral e lista recorrências com filtros de categoria e busca', async () => {
        renderApp('/recorrentes');

        expect(screen.getByRole('link', { name: /Transações recorrentes/i })).toBeInTheDocument();
        expect(await screen.findByText('Aluguel')).toBeInTheDocument();
        expect(screen.getByText('Academia')).toBeInTheDocument();
        expect(screen.getByText('Salário')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Clonar recorrência Aluguel' })).toBeEnabled();
        expect(screen.getByRole('button', { name: 'Clonar recorrência Academia' })).toBeEnabled();
        expect(screen.getByRole('button', { name: 'Clonar recorrência Salário' })).toBeEnabled();

        fireEvent.click(screen.getByRole('tab', { name: /Despesas fixas/i }));
        expect(screen.getByText('Aluguel')).toBeInTheDocument();
        expect(screen.queryByText('Academia')).not.toBeInTheDocument();
        expect(screen.queryByText('Salário')).not.toBeInTheDocument();

        fireEvent.click(screen.getByRole('tab', { name: /Todas/i }));
        fireEvent.change(screen.getByLabelText('Buscar transação recorrente'), { target: { value: 'Acad' } });
        expect(screen.getByText('Academia')).toBeInTheDocument();
        expect(screen.queryByText('Aluguel')).not.toBeInTheDocument();
    });

    it('permite visualizar os detalhes de uma transação recorrente', async () => {
        renderApp('/recorrentes');
        await screen.findByText('Aluguel');

        fireEvent.click(screen.getByRole('button', { name: 'Visualizar Aluguel' }));
        const dialog = await screen.findByRole('dialog');
        expect(within(dialog).getByText(/Sincronizada automaticamente todo dia/i)).toBeInTheDocument();
        expect(within(dialog).getByText('Itaú')).toBeInTheDocument();
        expect(within(dialog).getByText('PIX')).toBeInTheDocument();
    });

    it('permite criar uma nova transação recorrente com poucos cliques e validação de categoria', async () => {
        const postSpy = jest.spyOn(api, 'post').mockResolvedValue({
            data: {
                uuid: 'rec-4',
                wallet: { uuid: 'wallet-1', name: 'Pessoal' },
                description: 'Internet Fibra',
                amount: 120,
                category: 'FIXED_EXPENSE',
                dayOfMonth: 15,
                bank: 'NUBANK',
                paymentMethod: 'PIX',
                transactionType: 'DEBIT',
                responsiblePerson: 'Wilson',
                income: false,
            },
        } as any);

        renderApp('/recorrentes');
        await screen.findByText('Aluguel');

        fireEvent.click(screen.getByRole('button', { name: /Nova recorrente/i }));

        fireEvent.change(screen.getByLabelText('Descrição'), { target: { value: 'Internet Fibra' } });
        fireEvent.change(screen.getByLabelText('Valor mensal (R$)'), { target: { value: '120' } });
        fireEvent.click(screen.getByRole('button', { name: 'Dia 15' }));
        fireEvent.click(screen.getByRole('button', { name: /Criar recorrente/i }));

        await waitFor(() => {
            expect(postSpy).toHaveBeenCalledWith('/api/recurring-transaction', {
                wallet: { uuid: 'wallet-1' },
                description: 'Internet Fibra',
                amount: 120,
                category: 'FIXED_EXPENSE',
                dayOfMonth: 15,
                bank: 'NUBANK',
                paymentMethod: 'PIX',
                transactionType: 'DEBIT',
                responsiblePerson: 'Wilson',
            });
        });

        expect(await screen.findByText('Internet Fibra')).toBeInTheDocument();
    });

    it('ajusta automaticamente tipo e pagamento ao alternar para Receita recorrente', async () => {
        const postSpy = jest.spyOn(api, 'post').mockResolvedValue({
            data: {
                uuid: 'rec-5',
                wallet: { uuid: 'wallet-1', name: 'Pessoal' },
                description: 'Dividendos',
                amount: 450,
                category: 'RECURRING_INCOME',
                dayOfMonth: 20,
                bank: 'PICPAY',
                paymentMethod: 'PIX',
                transactionType: 'DEBIT',
                responsiblePerson: 'Wilson',
                income: true,
            },
        } as any);

        renderApp('/recorrentes');
        await screen.findByText('Aluguel');

        fireEvent.click(screen.getByRole('button', { name: /Nova recorrente/i }));
        fireEvent.click(screen.getByRole('button', { name: /Receita recorrente/i }));

        expect(screen.queryByRole('button', { name: 'Cartão' })).not.toBeInTheDocument();
        expect(screen.queryByRole('button', { name: 'Crédito' })).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Débito' })).toBeInTheDocument();

        fireEvent.change(screen.getByLabelText('Descrição'), { target: { value: 'Dividendos' } });
        fireEvent.change(screen.getByLabelText('Valor mensal (R$)'), { target: { value: '450' } });
        fireEvent.click(screen.getByRole('button', { name: 'Dia 20' }));
        fireEvent.click(screen.getByRole('button', { name: 'PicPay' }));
        fireEvent.click(screen.getByRole('button', { name: /Criar recorrente/i }));

        await waitFor(() => {
            expect(postSpy).toHaveBeenCalledWith('/api/recurring-transaction', {
                wallet: { uuid: 'wallet-1' },
                description: 'Dividendos',
                amount: 450,
                category: 'RECURRING_INCOME',
                dayOfMonth: 20,
                bank: 'PICPAY',
                paymentMethod: 'PIX',
                transactionType: 'DEBIT',
                responsiblePerson: 'Wilson',
            });
        });
    });

    it('permite editar e excluir uma transação recorrente', async () => {
        const putSpy = jest.spyOn(api, 'put').mockResolvedValue({
            data: {
                ...sampleRecurring[0],
                description: 'Aluguel Apartamento',
                amount: 2350,
            },
        } as any);
        const deleteSpy = jest.spyOn(api, 'delete').mockResolvedValue({} as any);

        renderApp('/recorrentes');
        await screen.findByText('Aluguel');

        fireEvent.click(screen.getByRole('button', { name: 'Editar Aluguel' }));
        fireEvent.change(screen.getByLabelText('Descrição'), { target: { value: 'Aluguel Apartamento' } });
        fireEvent.change(screen.getByLabelText('Valor mensal (R$)'), { target: { value: '2350' } });
        fireEvent.click(screen.getByRole('button', { name: /Salvar alterações/i }));

        await waitFor(() => {
            expect(putSpy).toHaveBeenCalledWith('/api/recurring-transaction/rec-1', expect.objectContaining({
                description: 'Aluguel Apartamento',
                amount: 2350,
            }));
        });

        expect(await screen.findByText('Aluguel Apartamento')).toBeInTheDocument();

        fireEvent.click(screen.getByRole('button', { name: 'Excluir Aluguel Apartamento' }));
        const confirmDialog = await screen.findByRole('dialog');
        fireEvent.click(within(confirmDialog).getByRole('button', { name: /Excluir/i }));

        await waitFor(() => {
            expect(deleteSpy).toHaveBeenCalledWith('/api/recurring-transaction/rec-1');
        });
        await waitFor(() => {
            expect(screen.queryByText('Aluguel Apartamento')).not.toBeInTheDocument();
        });
    });

    it('permite acessar recorrentes diretamente a partir da tela de meses da carteira', async () => {
        renderApp('/mes/wallet-1');
        const recurringButton = await screen.findByRole('button', { name: /Recorrentes/i });
        fireEvent.click(recurringButton);

        expect(await screen.findByRole('heading', { name: 'Transações recorrentes' })).toBeInTheDocument();
        expect(await screen.findByText('Aluguel')).toBeInTheDocument();
    });

    it('permite associar uma recorrência no crédito existente a um cartão de crédito cadastrado', async () => {
        (api.get as jest.Mock).mockImplementation((url: string) => {
            if (url === '/api/wallet') {
                return Promise.resolve({ data: sampleWallets } as any);
            }
            if (url === '/api/recurring-transaction') {
                return Promise.resolve({ data: sampleRecurring } as any);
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
                } as any);
            }
            return Promise.resolve({ data: [] } as any);
        });

        const putSpy = jest.spyOn(api, 'put').mockResolvedValue({
            data: {
                ...sampleRecurring[1],
                creditCardUuid: 'card-nu',
            },
        } as any);

        renderApp('/recorrentes');
        await screen.findByText('Academia');

        fireEvent.click(screen.getByRole('button', { name: 'Editar Academia' }));
        const cardSelect = await screen.findByLabelText(/Cartão de crédito/i);
        fireEvent.change(cardSelect, { target: { value: 'card-nu' } });
        fireEvent.click(screen.getByRole('button', { name: /Salvar alterações/i }));

        await waitFor(() => {
            expect(putSpy).toHaveBeenCalledWith(
                '/api/recurring-transaction/rec-2',
                expect.objectContaining({
                    creditCardUuid: 'card-nu',
                    bank: 'NUBANK',
                    paymentMethod: 'CARD',
                    transactionType: 'CREDIT',
                })
            );
        });
    });
});
