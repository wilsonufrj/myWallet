import React from 'react';
import '@testing-library/jest-dom';
import { fireEvent, render, screen } from '@testing-library/react';
import CollapsibleBalance from './CollapsibleBalance';

it.each(['Balanço do mês', 'Balanço do ano 2026'])('%s starts closed and can be reopened without losing its contents', title => {
    render(<CollapsibleBalance title={title}>
        <p>Saldo: R$ 1.000,00</p>
        <button type="button">Ver detalhes</button>
    </CollapsibleBalance>);
    const toggle = screen.getByText(title);
    const balance = screen.getByText('Saldo: R$ 1.000,00');
    expect(balance).not.toBeVisible();
    expect(screen.getByRole('button', { name: 'Ver detalhes' })).not.toBeVisible();
    fireEvent.click(toggle);
    expect(balance).toBeVisible();
    expect(screen.getByRole('button', { name: 'Ver detalhes' })).toBeVisible();
    fireEvent.click(toggle);
    expect(balance).not.toBeVisible();
    fireEvent.click(toggle);
    expect(balance).toBeVisible();
});
