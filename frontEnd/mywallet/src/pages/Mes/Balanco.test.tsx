import React from 'react';
import '@testing-library/jest-dom';
import { render, screen } from '@testing-library/react';
import Balanco from './Balanco';
import { MonthBalance } from '../../domain/MonthBalance';
import { ITransacaoGastos } from '../Home/homeSlice';

jest.mock('primereact/chart', () => ({ Chart: ({ type, data }: any) => (
    <div data-testid={`chart-${type}`} data-values={JSON.stringify(data.datasets)} />
) }));

const balance: MonthBalance = {
    monthUuid: 'month', year: 2026, month: 12, incomeTotal: 1000, receivedIncomeTotal: 1000,
    debitExpenseTotal: 40, creditExpenseTotal: 75, investmentTotal: 60, expenseTotal: 175,
    availableBalance: 900, nextMonth: { year: 2027, month: 1, projectedBalance: -75 },
};
const expense: ITransacaoGastos = {
    id: 1, descricao: 'Paid debit', valor: 40, data: '2026-12-04T00:00:00',
    tipoGasto: 'Debito', status: 'Pago', banco: 'Nubank', responsavel: 'Ana',
};

it('shows the server balance with paid investments already deducted and only paid values in the charts', () => {
    render(<Balanco balance={balance} dadosGastos={[
        expense,
        { ...expense, id: 2, valor: 1000, status: 'Nao_Pago' },
        { ...expense, id: 3, valor: 75, tipoGasto: 'Crédito', creditCardUuid: 'card' },
        { ...expense, id: 4, valor: 60, tipoGasto: 'Investimento' },
        { ...expense, id: 5, valor: 500, tipoGasto: 'Investimento', status: 'Nao_Pago' },
        { ...expense, id: 6, valor: 999, invoicePayment: true },
    ]} />);

    expect(screen.getByRole('article', { name: 'Sobrou para o mês' })).toHaveTextContent('900,00');
    expect(screen.getByRole('article', { name: 'Sobrou para o mês' }))
        .toHaveTextContent('Ganhos do mês menos gastos no débito e investimentos pagos');
    expect(screen.getByRole('article', { name: 'Investimentos' }))
        .toHaveTextContent('Somente investimentos pagos');
    expect(screen.getByRole('article', { name: 'Sobrou para o mês' })).toBeVisible();
    expect(screen.getByRole('region', { name: 'Gastos por dia do mês' })).toBeVisible();
    expect(screen.getByRole('region', { name: 'Distribuição do orçamento' })).toBeVisible();
    const dailyDatasets = JSON.parse(screen.getByTestId('chart-bar').getAttribute('data-values')!);
    expect(dailyDatasets.map((dataset: { data: number[] }) => dataset.data.reduce((a, b) => a + b, 0)))
        .toEqual([40, 75, 60]);
    const distribution = JSON.parse(screen.getByTestId('chart-doughnut').getAttribute('data-values')!);
    expect(distribution[0].data).toEqual([40, 75, 60]);
});

it('shows an empty daily chart when all expenses and investments are pending', () => {
    render(<Balanco balance={balance} dadosGastos={[
        { ...expense, status: 'Nao_Pago' },
        { ...expense, id: 2, tipoGasto: 'Investimento', status: 'Nao_Pago' },
    ]} />);
    expect(screen.getByRole('heading', { name: 'Sem gastos pagos' })).toBeInTheDocument();
    expect(screen.queryByTestId('chart-bar')).not.toBeInTheDocument();
});
