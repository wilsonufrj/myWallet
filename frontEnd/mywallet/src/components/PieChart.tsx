import React, { useMemo } from "react";
import { Chart } from "primereact/chart";

interface IPropsPieChart {
    gasto?: number;
    saldoMesSeguinte?: number;
    saldoInvestimentoMes?: number;
}

const PieChart: React.FC<IPropsPieChart> = ({
    gasto = 0,
    saldoMesSeguinte = 0,
    saldoInvestimentoMes = 0,
}) => {
    const gastoSafe = Math.max(0, gasto);
    const saldoSeguinteSafe = Math.max(0, saldoMesSeguinte);
    const investimentoSafe = Math.max(0, saldoInvestimentoMes);
    const hasData = gastoSafe > 0 || saldoSeguinteSafe > 0 || investimentoSafe > 0;

    const chartData = useMemo(() => ({
        labels: ['Gastos', 'Passar o mês seguinte', 'Investimentos'],
        datasets: [
            {
                data: [gastoSafe, saldoSeguinteSafe, investimentoSafe],
                backgroundColor: ['#ec4899', '#6366f1', '#22c55e'],
                hoverBackgroundColor: ['#f472b6', '#818cf8', '#4ade80'],
                borderWidth: 2,
                borderColor: '#ffffff',
            },
        ],
    }), [gastoSafe, saldoSeguinteSafe, investimentoSafe]);

    const chartOptions = useMemo(() => ({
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
    }), []);

    if (!hasData) {
        return (
            <div className="resumo-empty">
                <span className="resumo-empty-icon"><i className="pi pi-chart-pie" aria-hidden="true" /></span>
                <h3>Sem dados para distribuição</h3>
                <p>Os valores de gastos, investimentos e saldo aparecerão aqui conforme os lançamentos forem cadastrados.</p>
            </div>
        );
    }

    return (
        <div className="resumo-chart-box resumo-chart-box--pie">
            <Chart type="doughnut" data={chartData} options={chartOptions} className="resumo-chart-pie" />
        </div>
    );
};

export default PieChart;