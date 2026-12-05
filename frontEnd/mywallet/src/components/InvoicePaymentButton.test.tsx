import React from 'react';
import '@testing-library/jest-dom';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import InvoicePaymentButton from './InvoicePaymentButton';
import { api } from '../services/api';

afterEach(() => jest.restoreAllMocks());

it('settles the invoice and refreshes its consumer', async () => {
    jest.spyOn(api, 'put').mockResolvedValue({ data: {} });
    const refresh = jest.fn();
    render(<InvoicePaymentButton invoiceUuid="invoice" paid={false} onChanged={refresh} />);
    fireEvent.click(screen.getByRole('button', { name: 'Pagar fatura' }));
    await waitFor(() => expect(refresh).toHaveBeenCalledTimes(1));
    expect(api.put).toHaveBeenCalledWith('/api/credit-card/invoice/invoice/payment', { status: 'PAID' });
});

it('allows reversing settlement and displays failures without refreshing', async () => {
    jest.spyOn(api, 'put').mockRejectedValue(new Error('offline'));
    const refresh = jest.fn();
    render(<InvoicePaymentButton invoiceUuid="invoice" paid onChanged={refresh} />);
    fireEvent.click(screen.getByRole('button', { name: 'Desfazer quitação' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível atualizar');
    expect(api.put).toHaveBeenCalledWith('/api/credit-card/invoice/invoice/payment', { status: 'UNPAID' });
    expect(refresh).not.toHaveBeenCalled();
});
