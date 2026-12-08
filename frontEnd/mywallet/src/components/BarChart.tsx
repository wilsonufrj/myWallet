import React, { useMemo } from "react";
import { Chart } from "primereact/chart";
import { ITransacaoGastos } from "../pages/Mes/Rateio";

interface IPropsBarChart {
    gastos: ITransacaoGastos[];
}

const DAYS = Array.from({ length: 31 }, (_, i) => String(i + 1));

const buildDailyTotals = (dados: ITransacaoGastos[], tipo: string) => {
    const totals = new Array<number>(31).fill(0);
    dados
        .filter(item => item.tipoGasto === tipo)
        .forEach(item => {
            const parsed = item.data ? new Date(item.data) : null;
            const day = parsed && !Number.isNaN(parsed.getTime()) ? parsed.getDate() : 1;
            if (day >= 1 && day <= 31) {
                totals[day - 1] += item.valor ?? 0;
            }
        });
    return totals;
};

const BarChart: React.FC<IPropsBarChart> = ({ gastos }) => {
    const hasData = gastos.length > 0;

    const chartData = useMemo(() => ({
        labels: DAYS,
        datasets: [
            {
                label: 'Débito',
                data: buildDailyTotals(gastos, 'Debito'),
                backgroundColor: '#6366f1',
                borderColor: '#6366f1',
                borderRadius: 6,
            },
            {
                label: 'Crédito',
                data: buildDailyTotals(gastos, 'Crédito'),
                backgroundColor: '#ec4899',
                borderColor: '#ec4899',
                borderRadius: 6,
            },
            {
                label: 'Investimento',
                data: buildDailyTotals(gastos, 'Investimento'),
                backgroundColor: '#22c55e',
                borderColor: '#22c55e',
                borderRadius: 6,
            },
        ],
    }), [gastos]);

    const chartOptions = useMemo(() => ({
        maintainAspectRatio: false,
        plugins: {
            legend: {
                position: 'bottom' as const,
                labels: {
                    color: '#475569',
                    usePointStyle: true,
                    padding: 16,
                },
            },
        },
        scales: {
            x: {
                ticks: {
                    color: '#64748b',
                    font: { weight: 500 },
                },
                grid: {
                    display: false,
                    drawBorder: false,
                },
            },
            y: {
                ticks: {
                    color: '#64748b',
                },
                grid: {
                    color: '#eef2f6',
                    drawBorder: false,
                },
            },
        },
    }), []);

    if (!hasData) {
        return (
            <div className="resumo-empty">
                <span className="resumo-empty-icon"><i className="pi pi-chart-bar" aria-hidden="true" /></span>
                <h3>Sem gastos pagos</h3>
                <p>Marque um lançamento como pago na aba Planilhas para visualizar a evolução diária dos gastos.</p>
            </div>
        );
    }

    return (
        <div className="resumo-chart-box">
            <Chart type="bar" data={chartData} options={chartOptions} className="resumo-chart-canvas" />
        </div>
    );
};

export default BarChart;