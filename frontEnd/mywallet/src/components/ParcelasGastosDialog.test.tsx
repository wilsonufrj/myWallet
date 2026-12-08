import React from 'react';
import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { Provider } from 'react-redux';
import { MemoryRouter } from 'react-router-dom';
import { configureStore } from '@reduxjs/toolkit';
import homeReducer from '../pages/Home/homeSlice';
import { api } from '../services/api';
import { Transacao } from '../domain/Transacao';
import GastoCartaoDialog from './GastoCartaoDialog';
import TransacaoGastosDialog from './TransacaoGastosDialog';

const card = {
    uuid: 'card-1', name: 'Nubank Principal', bank: 'NUBANK' as const,
    paymentDay: 10, closingDaysBeforePayment: 7,
    creditLimit: 5000, usedLimit: 0, availableLimit: 5000,
};

const expense: Transacao = {
    uuid: 'tx-1', date: '2026-12-01', description: 'Notebook', amount: 200,
    installments: 6, installmentNumber: 2, installmentGroupUuid: 'group-1',
    bank: 'NUBANK', paymentMethod: 'CARD', transactionType: 'CREDIT',
    status: 'UNPAID', responsiblePerson: 'Wilson', income: false,
    creditCardUuid: card.uuid, month: { uuid: 'month-1' },
};

function changeNumber(input: HTMLElement, value: string) {
    fireEvent.focus(input);
    fireEvent.change(input, { target: { value } });
    fireEvent.blur(input);
}

afterEach(() => jest.restoreAllMocks());

it('permite escolher parcelas ao criar gasto no crédito pelas Planilhas e usa a API que gera as parcelas', async () => {
    const post = jest.spyOn(api, 'post').mockResolvedValue({ data: [] });
    const onSaved = jest.fn();
    const onClose = jest.fn();
    const store = configureStore({ reducer: { home: homeReducer } });
    render(
        <Provider store={store}><MemoryRouter>
            <TransacaoGastosDialog transacao={null} dialogState setDialogState={onClose}
                monthUuid="month-1" cartoes={[card]} onTransactionSaved={onSaved} />
        </MemoryRouter></Provider>
    );

    expect(screen.queryByLabelText('Parcelas')).not.toBeInTheDocument();
    fireEvent.click(screen.getByText('Débito', { selector: 'span' }));
    fireEvent.click(await screen.findByText('Crédito', { selector: 'span' }));
    expect(screen.getByLabelText('Parcelas')).toHaveValue('1');
    changeNumber(screen.getByLabelText('Parcelas'), '3');
    fireEvent.click(screen.getByText('Selecione um cartão de crédito', { selector: 'span' }));
    fireEvent.click(await screen.findByText('Nubank Principal (Nubank)'));
    fireEvent.change(screen.getByLabelText(/Responsável/), { target: { value: 'Wilson' } });
    fireEvent.change(screen.getByLabelText(/Descrição/), { target: { value: 'Notebook' } });
    changeNumber(screen.getByLabelText(/Valor total/), '600');
    fireEvent.click(screen.getByRole('button', { name: 'Salvar gasto' }));

    await waitFor(() => expect(post).toHaveBeenCalledWith('/api/credit-card/card-1/expenses',
        expect.objectContaining({ installments: 3, amount: 600 })));
    expect(post).toHaveBeenCalledTimes(1);
    expect(onSaved).toHaveBeenCalledTimes(1);
    expect(onClose).toHaveBeenCalledWith(false);
});

it('mostra o aviso e o link de cadastro sem cartões somente para gastos no crédito', async () => {
    const store = configureStore({ reducer: { home: homeReducer } });
    render(
        <Provider store={store}><MemoryRouter>
            <TransacaoGastosDialog transacao={null} dialogState setDialogState={jest.fn()} monthUuid="month-1" />
        </MemoryRouter></Provider>
    );

    expect(screen.queryByLabelText('Cartão de crédito')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Cadastrar cartão de crédito' })).not.toBeInTheDocument();
    fireEvent.click(screen.getByText('Débito', { selector: 'span' }));
    fireEvent.click(await screen.findByText('Crédito', { selector: 'span' }));
    expect(screen.getByLabelText('Cartão de crédito')).toBeDisabled();
    expect(screen.getByRole('status')).toHaveTextContent('Nenhum cartão de crédito cadastrado.');
    expect(screen.getByRole('link', { name: 'Cadastrar cartão de crédito' })).toHaveAttribute('href', '/resumo/month-1?aba=cartoes');
    fireEvent.click(screen.getByText('Crédito', { selector: 'span.p-dropdown-label' }));
    fireEvent.click(await screen.findByText('Investimento', { selector: 'span' }));
    expect(screen.queryByLabelText('Cartão de crédito')).not.toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Cadastrar cartão de crédito' })).not.toBeInTheDocument();
});

it('remove o vínculo com o cartão ao mudar o gasto para débito', async () => {
    const post = jest.spyOn(api, 'post').mockImplementation(async (_url, payload) => ({
        data: { ...payload as Partial<Transacao>, uuid: 'tx-debit' },
    }));
    const store = configureStore({ reducer: { home: homeReducer } });
    render(
        <Provider store={store}><MemoryRouter>
            <TransacaoGastosDialog transacao={null} dialogState setDialogState={jest.fn()}
                monthUuid="month-1" cartoes={[card]} />
        </MemoryRouter></Provider>
    );

    expect(screen.queryByLabelText('Cartão de crédito')).not.toBeInTheDocument();
    fireEvent.click(screen.getByText('Débito', { selector: 'span' }));
    fireEvent.click(await screen.findByText('Crédito', { selector: 'span' }));
    fireEvent.click(screen.getByText('Selecione um cartão de crédito', { selector: 'span' }));
    fireEvent.click(await screen.findByText('Nubank Principal (Nubank)'));
    fireEvent.click(screen.getByText('Crédito', { selector: 'span.p-dropdown-label' }));
    fireEvent.click(await screen.findByText('Débito', { selector: 'span' }));
    expect(screen.queryByLabelText('Parcelas')).not.toBeInTheDocument();
    expect(screen.queryByLabelText('Cartão de crédito')).not.toBeInTheDocument();
    expect(screen.getByLabelText('Banco')).not.toBeDisabled();
    expect(screen.getByLabelText('Status')).not.toBeDisabled();
    fireEvent.change(screen.getByLabelText(/Responsável/), { target: { value: 'Wilson' } });
    fireEvent.change(screen.getByLabelText(/Descrição/), { target: { value: 'Compra no débito' } });
    changeNumber(screen.getByLabelText(/Valor/), '150');
    fireEvent.click(screen.getByRole('button', { name: 'Salvar gasto' }));

    await waitFor(() => expect(post).toHaveBeenCalledWith('/api/transaction', expect.objectContaining({
        creditCardUuid: null, transactionType: 'DEBIT', installments: 1,
        bank: 'NUBANK', status: 'UNPAID',
    })));
});

it('carrega e salva a quantidade de parcelas na edição pelas Planilhas', async () => {
    const put = jest.spyOn(api, 'put').mockResolvedValue({ data: { ...expense, installments: 8 } });
    const store = configureStore({ reducer: { home: homeReducer } });
    render(
        <Provider store={store}><MemoryRouter>
            <TransacaoGastosDialog dialogState setDialogState={jest.fn()} monthUuid="month-1"
                cartoes={[card]} transacao={{
                    id: 1, uuid: expense.uuid, data: expense.date, descricao: expense.description,
                    valor: expense.amount, responsavel: expense.responsiblePerson, tipoGasto: 'Crédito',
                    banco: 'Nubank', status: 'Nao_Pago', creditCardUuid: card.uuid,
                    installments: 6, installmentNumber: 2,
                }} />
        </MemoryRouter></Provider>
    );

    expect(screen.getByLabelText('Parcelas')).toHaveValue('6');
    changeNumber(screen.getByLabelText('Parcelas'), '8');
    fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    await waitFor(() => expect(put).toHaveBeenCalledWith('/api/transaction/tx-1',
        expect.objectContaining({ installments: 8 })));
    expect(store.getState().home.planilhas.gastos[0].installments).toBe(8);
});

function renderCardEditor(transaction: Transacao = expense) {
    const onUpdate = jest.fn().mockResolvedValue(true);
    render(<GastoCartaoDialog visible card={card} cards={[card]} walletUuid="wallet-1"
        editingTransaction={transaction} competenceYear={2026} competenceMonth={12}
        saving={false} apiError={null} onHide={jest.fn()}
        onCreateExpense={jest.fn()} onCreateRecurring={jest.fn()} onUpdateTransaction={onUpdate} />);
    return onUpdate;
}

it('permite alterar parcelas na edição pela aba de cartões e mantém o valor da parcela', async () => {
    const onUpdate = renderCardEditor();
    expect(screen.getByLabelText('Parcelas')).toHaveValue('6');
    changeNumber(screen.getByLabelText('Parcelas'), '8');
    expect(screen.queryByText(/8x de aprox/)).not.toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    await waitFor(() => expect(onUpdate).toHaveBeenCalledWith('tx-1',
        expect.objectContaining({ installments: 8, amount: 200 })));
});

it('exige a quantidade de parcelas antes de salvar', async () => {
    const onUpdate = renderCardEditor();
    changeNumber(screen.getByLabelText('Parcelas'), '');
    fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('O número de parcelas deve estar entre 2 e 120.');
    expect(onUpdate).not.toHaveBeenCalled();
});

it('mantém parcela única para uma ocorrência de gasto recorrente', () => {
    renderCardEditor({ ...expense, installments: 1, installmentNumber: 1,
        installmentGroupUuid: null, recurringTransactionUuid: 'rec-1' });
    expect(screen.getByLabelText('Parcelas')).toHaveValue('1');
    expect(screen.getByLabelText('Parcelas')).toBeDisabled();
});

it.each([
    { label: 'sem mês', uuid: 'tx-1', monthUuid: undefined, bank: 'Nubank', error: 'Não foi possível identificar o mês.' },
    { label: 'sem UUID', uuid: undefined, monthUuid: 'month-1', bank: 'Nubank', error: 'Este gasto não possui identificação no servidor.' },
    { label: 'banco não suportado', uuid: 'tx-1', monthUuid: 'month-1', bank: 'Bradesco', error: 'Selecione um banco suportado' },
])('não simula salvamento local para uma transação $label', async ({ uuid, monthUuid, bank, error }) => {
    const put = jest.spyOn(api, 'put').mockResolvedValue({ data: expense });
    const post = jest.spyOn(api, 'post').mockResolvedValue({ data: expense });
    const onClose = jest.fn();
    const store = configureStore({ reducer: { home: homeReducer } });
    render(
        <Provider store={store}><MemoryRouter>
            <TransacaoGastosDialog dialogState setDialogState={onClose} monthUuid={monthUuid}
                transacao={{
                    id: 1, uuid, data: expense.date, descricao: expense.description,
                    valor: expense.amount, responsavel: expense.responsiblePerson, tipoGasto: 'Crédito',
                    banco: bank, status: 'Nao_Pago', installments: 6, installmentNumber: 2,
                }} />
        </MemoryRouter></Provider>
    );
    fireEvent.click(screen.getByRole('button', { name: 'Salvar alterações' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(error);
    expect(put).not.toHaveBeenCalled();
    expect(post).not.toHaveBeenCalled();
    expect(onClose).not.toHaveBeenCalled();
    expect(store.getState().home.planilhas.gastos).toHaveLength(0);
});
