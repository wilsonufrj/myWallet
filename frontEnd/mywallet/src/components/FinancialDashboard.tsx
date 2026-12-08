import React, { useEffect, useState } from 'react';
import { Chart } from 'primereact/chart';
import { api, apiErrorMessage } from '../services/api';
import { FinancialAnalysis, FinancialSummary, FinancialTotals, YearBalance } from '../domain/FinancialSummary';
import { useFinancialRefresh } from '../hooks/useFinancialRefresh';
import './financial-dashboard.css';

export const formatFinancialCurrency = (value: number) => value.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
const monthLabels = ['Jan', 'Fev', 'Mar', 'Abr', 'Mai', 'Jun', 'Jul', 'Ago', 'Set', 'Out', 'Nov', 'Dez'];
const metricLabels: [keyof FinancialTotals, string][] = [
    ['grossIncome', 'Ganho bruto'], ['expenses', 'Gastos'], ['investments', 'Investimentos'], ['netIncome', 'Ganho líquido'],
];

const metricIcons: Record<keyof FinancialTotals, { icon: string; tone: string }> = {
    grossIncome: { icon: 'pi pi-arrow-down-left', tone: 'resumo-card-icon--success' },
    expenses: { icon: 'pi pi-arrow-up-right', tone: 'resumo-card-icon--danger' },
    investments: { icon: 'pi pi-chart-line', tone: 'resumo-card-icon--info' },
    netIncome: { icon: 'pi pi-wallet', tone: '' },
};

export function FinancialSummaryCards({ title, totals }: { title: string; totals: FinancialTotals }) {
    return <section className="financial-total-group" aria-label={title}>
        <h3>{title}</h3>
        <div className="resumo-kpi-grid financial-metric-grid">{metricLabels.map(([key, label]) =>
            <article key={key} aria-label={label} className={`resumo-kpi-card${key === 'netIncome' ? ' resumo-kpi-card--highlight' : ''}`}>
                <div className="resumo-kpi-top">
                    <span className="resumo-kpi-label">{label}</span>
                    <span className={`resumo-card-icon ${metricIcons[key].tone}`}>
                        <i className={metricIcons[key].icon} aria-hidden="true" />
                    </span>
                </div>
                <span className={`resumo-kpi-value${totals[key] < 0 ? ' resumo-kpi-value--negative'
                    : key === 'netIncome' ? ' resumo-kpi-value--primary' : ''}`}>
                    {formatFinancialCurrency(totals[key])}
                </span>
            </article>)}</div>
    </section>;
}

function FinancialComparison({ scope, data }: { scope: 'year' | 'month'; data: YearBalance | FinancialSummary }) {
    const groups = scope === 'year' ? [
        { title: 'Estimativa atualizada do ano', totals: (data as YearBalance).estimated },
        { title: 'Realizado dos meses encerrados', totals: (data as YearBalance).completedActual },
    ] : [
        { title: 'Planejado para o mês', totals: (data as FinancialSummary).planned },
        { title: 'Realizado no mês', totals: (data as FinancialSummary).actual },
    ];
    return <div className="financial-card-groups">
        {groups.map(group => <FinancialSummaryCards key={group.title} {...group} />)}
    </div>;
}

export function AnnualFinancialChart({ months }: { months: FinancialSummary[] }) {
    const series: { key: keyof FinancialTotals; label: string; color: string; forecast: string }[] = [
        { key: 'grossIncome', label: 'Ganhos', color: '#168354', forecast: '#16835466' },
        { key: 'expenses', label: 'Gastos', color: '#d43c55', forecast: '#d43c5566' },
        { key: 'investments', label: 'Investimentos', color: '#6366f1', forecast: '#6366f166' },
    ];
    const data = { labels: monthLabels, datasets: series.map(series => ({
        label: series.label,
        data: months.map(month => month.effective[series.key]),
        backgroundColor: months.map(month => month.completed ? series.color : series.forecast),
        borderColor: series.color, borderWidth: 1, borderRadius: 4,
    })) };
    const options = {
        maintainAspectRatio: false,
        plugins: { legend: { position: 'bottom' as const }, tooltip: { callbacks: {
            title: (items: { dataIndex: number }[]) => items.length
                ? `${monthLabels[items[0].dataIndex]} — ${months[items[0].dataIndex].completed ? 'Realizado' : 'Previsão'}` : '',
            label: (item: { dataset: { label: string }; parsed: { y: number } }) =>
                `${item.dataset.label}: ${formatFinancialCurrency(item.parsed.y)}`,
        } } },
        scales: {
            x: { grid: { display: false } },
            y: { beginAtZero: true, grid: { color: '#f1f5f9', drawBorder: false } },
        },
    };
    return <details className="financial-chart financial-disclosure">
        <summary>Evolução por mês <span>Gráfico e valores</span></summary>
        <div className="financial-disclosure-body">
            <h3>Ganhos, gastos e investimentos por mês</h3>
            <p className="financial-help">Cores sólidas: realizado. Cores claras: previsão para meses abertos.</p>
            <div className="financial-chart-canvas" aria-hidden="true"><Chart type="bar" data={data} options={options} /></div>
            <details><summary>Ver valores do gráfico em tabela</summary>
                <div className="financial-table-scroll"><table>
                    <caption>Valores mensais usados na estimativa do ano</caption>
                    <thead><tr><th scope="col">Mês</th><th scope="col">Situação</th>{metricLabels.map(([key, label]) =>
                        <th key={key} scope="col">{label}</th>)}</tr></thead>
                    <tbody>{months.map(month => <tr key={month.month}>
                        <th scope="row">{monthLabels[month.month - 1]}</th><td>{month.completed ? 'Realizado' : 'Previsão'}</td>
                        {metricLabels.map(([key]) => <td key={key}>{formatFinancialCurrency(month.effective[key])}</td>)}
                    </tr>)}</tbody>
                </table></div>
            </details>
        </div>
    </details>;
}

function isAnalysis(value: FinancialAnalysis): boolean {
    return typeof value?.summary === 'string' && Array.isArray(value.alerts) && Array.isArray(value.recommendations);
}

export function FinancialAnalysisPanel({ path, revision }: { path: string; revision: number }) {
    const [state, setState] = useState<{ analysis: FinancialAnalysis | null; error: string | null; loading: boolean }>({
        analysis: null, error: null, loading: true,
    });
    const [retry, setRetry] = useState(0);
    useEffect(() => {
        let active = true;
        setState({ analysis: null, error: null, loading: true });
        api.post<FinancialAnalysis>(path, undefined, { timeout: 40000 })
            .then(({ data }) => {
                if (!isAnalysis(data)) throw new Error('Invalid analysis');
                if (active) setState({ analysis: data, error: null, loading: false });
            })
            .catch(error => {
                if (active) setState({ analysis: null, error: apiErrorMessage(error, 'Não foi possível carregar a análise da IA.'), loading: false });
            });
        return () => { active = false; };
    }, [path, revision, retry]);
    return <section className="financial-analysis" aria-label="Análise da IA" aria-busy={state.loading}>
        <h3><i className="pi pi-sparkles" aria-hidden="true" /> Análise da IA</h3>
        {state.loading && <p role="status">Analisando suas finanças...</p>}
        {state.error && <div><p role="alert">{state.error}</p>
            <button type="button" onClick={() => setRetry(value => value + 1)}>Tentar novamente a análise</button></div>}
        {state.analysis && <>
            <p className="financial-advice-summary">{state.analysis.summary}</p>
            {(state.analysis.alerts.length > 0 || state.analysis.recommendations.length > 0) && <details className="financial-advice-details">
                <summary>Ver alertas e recomendações <span className="financial-detail-count">
                    {state.analysis.alerts.length + state.analysis.recommendations.length}
                </span></summary>
                {state.analysis.alerts.length > 0 && <ul className="financial-alerts">{state.analysis.alerts.map((alert, index) =>
                    <li key={index} data-severity={alert.severity}><strong>{({ INFO: 'Observação', WARNING: 'Atenção', CRITICAL: 'Prioridade' })[alert.severity]}:</strong> {alert.message}</li>)}</ul>}
                {state.analysis.recommendations.length > 0 && <div><h4>Ajustes de rota</h4><ul>
                    {state.analysis.recommendations.map((item, index) => <li key={index}><strong>{item.title}</strong><p>{item.description}</p></li>)}
                </ul></div>}
                <p className="financial-analysis-date">Análise de <time dateTime={state.analysis.generatedAt}>
                    {new Date(state.analysis.generatedAt).toLocaleString('pt-BR', { timeZone: 'America/Sao_Paulo' })}
                </time></p>
            </details>}
            {state.analysis.alerts.length === 0 && state.analysis.recommendations.length === 0 &&
                <p className="financial-analysis-date">Análise de <time dateTime={state.analysis.generatedAt}>
                    {new Date(state.analysis.generatedAt).toLocaleString('pt-BR', { timeZone: 'America/Sao_Paulo' })}
                </time></p>}
        </>}
    </section>;
}

interface DashboardProps { scope: 'year' | 'month'; uuid: string; refreshVersion?: number }

export default function FinancialDashboard({ scope, uuid, refreshVersion = 0 }: DashboardProps) {
    const backgroundVersion = useFinancialRefresh();
    const [retry, setRetry] = useState(0);
    const [state, setState] = useState<{
        data: YearBalance | FinancialSummary | null; error: string | null; loading: boolean; revision: number;
    }>({ data: null, error: null, loading: true, revision: 0 });
    const resource = scope === 'year' ? `/api/wallet-year/${uuid}` : `/api/month/${uuid}`;
    useEffect(() => {
        let active = true;
        setState(previous => ({ ...previous, data: null, error: null, loading: true }));
        api.get<YearBalance | FinancialSummary>(`${resource}/${scope === 'year' ? 'balance' : 'summary'}`)
            .then(({ data }) => {
                if (!data?.planned || (scope === 'year' && !Array.isArray((data as YearBalance).months))) {
                    throw new Error('Invalid financial summary');
                }
                if (active) setState(previous => ({ data, error: null, loading: false, revision: previous.revision + 1 }));
            })
            .catch(error => {
                if (active) setState(previous => ({ ...previous, data: null, loading: false,
                    error: apiErrorMessage(error, 'Não foi possível carregar os indicadores financeiros.') }));
            });
        return () => { active = false; };
    }, [resource, scope, refreshVersion, backgroundVersion, retry]);
    return <section className="financial-dashboard" aria-label={scope === 'year' ? 'Balanço anual' : 'Planejado e realizado do mês'}>
        <header className="financial-dashboard-header">
            <h2>{scope === 'year' ? 'Balanço do ano' : 'Planejado e realizado'}</h2>
            {state.data && <span className="financial-period-label">{scope === 'year' ? `${(state.data as YearBalance).year}`
                : (state.data as FinancialSummary).completed ? 'Mês encerrado' : 'Mês aberto'}</span>}
        </header>
        {state.loading && <p role="status">Atualizando indicadores financeiros...</p>}
        {state.error && <div><p role="alert">{state.error}</p><button type="button" onClick={() => setRetry(value => value + 1)}>Atualizar indicadores</button></div>}
        {state.data && <>
            <FinancialComparison scope={scope} data={state.data} />
            <details className="financial-calculation-details">
                <summary>Como os valores são calculados</summary>
                <p>Ganho líquido = ganho bruto − gastos − investimentos. Cada compra ou parcela de cartão entra no mês cadastrado.</p>
                <p>{scope === 'year'
                    ? 'A estimativa combina os valores realizados dos meses encerrados com os planejados para o mês atual e os futuros.'
                    : (state.data as FinancialSummary).completed
                        ? 'Mês encerrado: o balanço anual usa os valores realizados.'
                        : 'Mês aberto: o balanço anual usa os valores planejados.'}</p>
            </details>
            {scope === 'year' && <AnnualFinancialChart months={(state.data as YearBalance).months} />}
            <FinancialAnalysisPanel path={`${resource}/analysis`} revision={state.revision} />
        </>}
    </section>;
}
