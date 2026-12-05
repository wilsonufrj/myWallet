import React from 'react';
import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import CloneTransactionsButton from './CloneTransactionsButton';
import { api } from '../services/api';

const wallets = [
    { uuid: 'source', name: 'Origem', months: [{ uuid: 'source-month', name: 'Janeiro', year: 2026 }] },
    { uuid: 'target', name: 'Pessoal', months: [{ uuid: 'target-month', name: 'Fevereiro', year: 2027 }] },
    { uuid: 'empty', name: 'Sem meses', months: [] },
];

function renderClone(recurring = false, multiple = false) {
    return render(
        <CloneTransactionsButton
            items={multiple
                ? [{ uuid: 'tx-1', description: 'Salário' }, { uuid: 'tx-2', description: 'Aluguel' }]
                : [{ uuid: 'tx-1', description: 'Salário' }]}
            sourceWalletUuid="source"
            recurring={recurring}
            ariaLabel="Clonar seleção"
        />
    );
}

async function openAndSelectWallet(uuid = 'target') {
    fireEvent.click(screen.getByRole('button', { name: 'Clonar seleção' }));
    await screen.findByRole('option', { name: 'Pessoal' });
    fireEvent.change(screen.getByLabelText('Carteira de destino'), { target: { value: uuid } });
}

describe('Clone de transações', () => {
    beforeEach(() => {
        jest.spyOn(api, 'get').mockImplementation((url: string) => Promise.resolve({ data: url === '/api/credit-card' ? [] : wallets }) as any);
        jest.spyOn(api, 'post').mockResolvedValue({ data: [] });
    });

    afterEach(() => jest.restoreAllMocks());

    it('clona o lote para um mês de outra carteira e impede um segundo envio após sucesso', async () => {
        renderClone(false, true);
        await openAndSelectWallet();
        expect(screen.queryByRole('option', { name: 'Origem' })).not.toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Clonar transações' })).toBeDisabled();
        fireEvent.change(screen.getByLabelText('Mês de destino'), { target: { value: 'target-month' } });
        fireEvent.click(screen.getByRole('button', { name: 'Clonar transações' }));
        await waitFor(() => expect(api.post).toHaveBeenCalledWith('/api/transaction/clone', {
            transactionUuids: ['tx-1', 'tx-2'], targetMonthUuid: 'target-month', targetCreditCardUuid: undefined,
        }));
        expect(await screen.findByRole('status')).toHaveTextContent('Transações clonadas com sucesso para Pessoal · Fevereiro / 2027');
        expect(within(screen.getByRole('dialog')).queryByRole('button', { name: 'Clonar transações' })).not.toBeInTheDocument();
        expect(api.post).toHaveBeenCalledTimes(1);
    });

    it('clona uma recorrência para uma carteira mesmo sem meses cadastrados', async () => {
        renderClone(true);
        await openAndSelectWallet('empty');
        expect(screen.queryByLabelText('Mês de destino')).not.toBeInTheDocument();
        fireEvent.click(screen.getByRole('button', { name: 'Clonar recorrência' }));
        await waitFor(() => expect(api.post).toHaveBeenCalledWith('/api/recurring-transaction/clone', {
            recurringTransactionUuids: ['tx-1'], targetWalletUuid: 'empty', targetCreditCardUuid: undefined,
        }));
        expect(await screen.findByRole('status')).toHaveTextContent('Recorrência clonada com sucesso');
    });

    it('limpa o mês selecionado ao trocar de carteira e explica a ausência de meses', async () => {
        renderClone();
        await openAndSelectWallet();
        fireEvent.change(screen.getByLabelText('Mês de destino'), { target: { value: 'target-month' } });
        fireEvent.change(screen.getByLabelText('Carteira de destino'), { target: { value: 'empty' } });
        expect(screen.getByLabelText('Mês de destino')).toHaveValue('');
        expect(screen.getByRole('status')).toHaveTextContent('Crie um mês');
        expect(screen.getByRole('button', { name: 'Clonar transações' })).toBeDisabled();
        expect(api.post).not.toHaveBeenCalled();
    });

    it('mantém o destino selecionado após erro e permite tentar novamente', async () => {
        (api.post as jest.Mock).mockRejectedValueOnce(new Error('offline'));
        renderClone();
        await openAndSelectWallet();
        fireEvent.change(screen.getByLabelText('Mês de destino'), { target: { value: 'target-month' } });
        fireEvent.click(screen.getByRole('button', { name: 'Clonar transações' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível clonar');
        expect(screen.getByLabelText('Mês de destino')).toHaveValue('target-month');
        fireEvent.click(screen.getByRole('button', { name: 'Clonar transações' }));
        expect(await screen.findByRole('status')).toHaveTextContent('Transações clonadas com sucesso');
    });

    it('bloqueia novo envio e fechamento enquanto o clone está sendo salvo', async () => {
        let finish!: (value: any) => void;
        (api.post as jest.Mock).mockImplementation(() => new Promise(resolve => { finish = resolve; }));
        renderClone();
        await openAndSelectWallet();
        fireEvent.change(screen.getByLabelText('Mês de destino'), { target: { value: 'target-month' } });
        const submit = screen.getByRole('button', { name: 'Clonar transações' });
        fireEvent.click(submit);
        expect(submit).toBeDisabled();
        expect(screen.getByRole('button', { name: 'Cancelar' })).toBeDisabled();
        expect(screen.getByLabelText('Carteira de destino')).toBeDisabled();
        fireEvent.click(submit);
        expect(api.post).toHaveBeenCalledTimes(1);
        finish({ data: [] });
        expect(await screen.findByRole('status')).toHaveTextContent('Transações clonadas com sucesso');
    });

    it('informa que é necessária outra carteira e não permite enviar', async () => {
        (api.get as jest.Mock).mockResolvedValue({ data: [wallets[0]] });
        renderClone();
        fireEvent.click(screen.getByRole('button', { name: 'Clonar seleção' }));
        expect(await screen.findByText('Crie outra carteira para receber o clone.')).toBeInTheDocument();
        expect(screen.getByRole('button', { name: 'Clonar transações' })).toBeDisabled();
        expect(api.post).not.toHaveBeenCalled();
    });

    it('permite recarregar os destinos após falha e cancelar sem criar cópias', async () => {
        (api.get as jest.Mock).mockRejectedValueOnce(new Error('offline'));
        renderClone();
        fireEvent.click(screen.getByRole('button', { name: 'Clonar seleção' }));
        expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar');
        fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente' }));
        await screen.findByRole('option', { name: 'Pessoal' });
        fireEvent.click(screen.getByRole('button', { name: 'Cancelar' }));
        await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument());
        expect(api.post).not.toHaveBeenCalled();
    });
});
