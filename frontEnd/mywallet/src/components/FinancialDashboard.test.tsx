import React from 'react';
import '@testing-library/jest-dom';
import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import FinancialDashboard, { AnnualFinancialChart, FinancialAnalysisPanel } from './FinancialDashboard';
import { FinancialAnalysis, FinancialSummary, FinancialTotals, YearBalance } from '../domain/FinancialSummary';
import { api } from '../services/api';

jest.mock('../services/api', () => ({ api: { get: jest.fn(), post: jest.fn() },
    apiErrorMessage: (_error: unknown, fallback: string) => fallback }));
jest.mock('primereact/chart', () => ({ Chart: ({ data }: any) => <div data-testid="annual-chart" data-values={JSON.stringify(data)} /> }));

const totals = (grossIncome: number, expenses = 0, investments = 0): FinancialTotals =>
    ({ grossIncome, expenses, investments, netIncome: grossIncome - expenses - investments });
const period = (month = 1): FinancialSummary => ({
    monthUuid: `month-${month}`, year: 2026, month, completed: month < 6,
    planned: totals(1000, 300, 200), actual: totals(900, 250, 100),
    effective: month < 6 ? totals(900, 250, 100) : totals(1000, 300, 200), categories: {},
});
const year: YearBalance = {
    walletYearUuid: 'year-1', year: 2026, referenceMonth: '2026-06',
    months: Array.from({ length: 12 }, (_, index) => period(index + 1)),
    planned: totals(12000, 3600, 2400), estimated: totals(11500, 3350, 1900), completedActual: totals(4500, 1250, 500),
};
const advice: FinancialAnalysis = {
    summary: 'Acompanhe os gastos fixos.', alerts: [{ severity: 'WARNING', message: 'Consumo elevado.' }],
    recommendations: [{ title: 'Ajustar assinaturas', description: 'Reveja serviços sem uso.' }],
    generatedAt: '2026-06-15T12:00:00Z', sourceFingerprint: 'hash', cached: false,
};

beforeEach(() => {
    jest.resetAllMocks();
    (api.get as jest.Mock).mockResolvedValue({ data: year });
    (api.post as jest.Mock).mockResolvedValue({ data: advice });
});

it('shows annual estimates and completed totals in cards and keeps chart and advice details available', async () => {
    render(<FinancialDashboard scope="year" uuid="year-1" />);
    const estimated = await screen.findByRole('region', { name: 'Estimativa atualizada do ano' });
    const actual = screen.getByRole('region', { name: 'Realizado dos meses encerrados' });
    expect(within(estimated).getAllByRole('article')).toHaveLength(4);
    expect(within(actual).getAllByRole('article')).toHaveLength(4);
    expect(within(estimated).getByRole('article', { name: 'Ganho bruto' })).toHaveTextContent('11.500,00');
    expect(within(estimated).getByRole('article', { name: 'Ganho líquido' })).toHaveTextContent('6.250,00');
    expect(within(actual).getByRole('article', { name: 'Ganho líquido' })).toHaveTextContent('2.750,00');
    const chartToggle = screen.getByText('Evolução por mês');
    expect(chartToggle.closest('details')).not.toHaveAttribute('open');
    fireEvent.click(chartToggle);
    expect(chartToggle.closest('details')).toHaveAttribute('open');
    const chart = JSON.parse(screen.getByTestId('annual-chart').getAttribute('data-values')!);
    expect(chart.labels).toHaveLength(12);
    expect(chart.datasets.map((item: any) => item.label)).toEqual(['Ganhos', 'Gastos', 'Investimentos']);
    expect(chart.datasets[0].data).toEqual([900, 900, 900, 900, 900, 1000, 1000, 1000, 1000, 1000, 1000, 1000]);
    expect(chart.datasets[0].backgroundColor[0]).not.toEqual(chart.datasets[0].backgroundColor[5]);
    expect(screen.getByText('Ver valores do gráfico em tabela')).toBeInTheDocument();
    expect(await screen.findByText(advice.summary)).toBeInTheDocument();
    const adviceToggle = screen.getByText('Ver alertas e recomendações');
    expect(adviceToggle.closest('details')).not.toHaveAttribute('open');
    fireEvent.click(adviceToggle);
    expect(adviceToggle.closest('details')).toHaveAttribute('open');
    expect(screen.getByText('Ajustar assinaturas')).toBeVisible();
    expect(screen.getByText(/Consumo elevado/)).toBeVisible();
    expect(api.post).toHaveBeenCalledWith('/api/wallet-year/year-1/analysis', undefined, { timeout: 40000 });
});

it('separates monthly planned and actual net income and updates both summary and advice after edits', async () => {
    (api.get as jest.Mock).mockResolvedValue({ data: period() });
    const view = render(<FinancialDashboard scope="month" uuid="month-1" refreshVersion={0} />);
    const planned = await screen.findByRole('region', { name: 'Planejado para o mês' });
    const actual = screen.getByRole('region', { name: 'Realizado no mês' });
    expect(within(planned).getByRole('article', { name: 'Ganho líquido' })).toHaveTextContent('500,00');
    expect(within(actual).getByRole('article', { name: 'Ganho líquido' })).toHaveTextContent('550,00');
    await screen.findByText(advice.summary);
    (api.get as jest.Mock).mockResolvedValue({ data: { ...period(), actual: totals(1100, 250, 100) } });
    view.rerender(<FinancialDashboard scope="month" uuid="month-1" refreshVersion={1} />);
    expect(await screen.findByRole('region', { name: 'Realizado no mês' })).toHaveTextContent('750,00');
    await waitFor(() => expect(api.post).toHaveBeenCalledTimes(2));
});

it('keeps financial cards visible when advice fails and retries only the analysis', async () => {
    (api.post as jest.Mock).mockRejectedValueOnce(new Error('unavailable'));
    render(<FinancialDashboard scope="year" uuid="year-1" />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar a análise da IA.');
    expect(screen.getByRole('region', { name: 'Estimativa atualizada do ano' })).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Tentar novamente a análise' }));
    expect(await screen.findByText(advice.summary)).toBeInTheDocument();
    expect(api.get).toHaveBeenCalledTimes(1);
    expect(api.post).toHaveBeenCalledTimes(2);
});

it('ignores a late analysis response after switching periods and renders returned text safely', async () => {
    let finish!: (value: unknown) => void;
    (api.post as jest.Mock).mockImplementationOnce(() => new Promise(resolve => { finish = resolve; }));
    const view = render(<FinancialAnalysisPanel path="/api/month/old/analysis" revision={1} />);
    view.rerender(<FinancialAnalysisPanel path="/api/month/new/analysis" revision={2} />);
    expect(await screen.findByText(advice.summary)).toBeInTheDocument();
    await act(async () => finish({ data: { ...advice, summary: 'Análise antiga' } }));
    expect(screen.queryByText('Análise antiga')).not.toBeInTheDocument();
    (api.post as jest.Mock).mockResolvedValue({ data: { ...advice, summary: '<script>unsafe()</script>' } });
    view.rerender(<FinancialAnalysisPanel path="/api/month/third/analysis" revision={3} />);
    expect(await screen.findByText('<script>unsafe()</script>')).toBeInTheDocument();
    expect(view.container.querySelector('script')).toBeNull();
});

it('refreshes when returning to the page and does not overwrite the selected year with a late summary', async () => {
    let finish!: (value: unknown) => void;
    (api.get as jest.Mock).mockImplementationOnce(() => new Promise(resolve => { finish = resolve; }));
    const view = render(<FinancialDashboard scope="year" uuid="old-year" />);
    view.rerender(<FinancialDashboard scope="year" uuid="new-year" />);
    await screen.findByText(advice.summary);
    await act(async () => finish({ data: { ...year, estimated: totals(999999) } }));
    expect(screen.getByRole('region', { name: 'Estimativa atualizada do ano' })).not.toHaveTextContent('999.999');
    fireEvent(window, new Event('focus'));
    await waitFor(() => expect(api.get).toHaveBeenCalledTimes(3));
    expect(api.get).toHaveBeenLastCalledWith('/api/wallet-year/new-year/balance');
});

it('renders zeros and negative results in an accessible annual table', () => {
    const months = year.months.map(month => ({ ...month, effective: totals(0, 20, 10) }));
    render(<AnnualFinancialChart months={months} />);
    const table = screen.getByRole('table', { hidden: true });
    expect(within(table).getAllByText(/-R\$|R\$.*-30|-.*30,00/).length).toBe(12);
    expect(within(table).getAllByRole('row', { hidden: true })).toHaveLength(13);
});

it('retries a failed financial request without requesting advice for unavailable data', async () => {
    (api.get as jest.Mock).mockRejectedValueOnce(new Error('unavailable'));
    render(<FinancialDashboard scope="year" uuid="year-1" />);
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível carregar os indicadores financeiros.');
    expect(api.post).not.toHaveBeenCalled();
    fireEvent.click(screen.getByRole('button', { name: 'Atualizar indicadores' }));
    expect(await screen.findByText(advice.summary)).toBeInTheDocument();
});
