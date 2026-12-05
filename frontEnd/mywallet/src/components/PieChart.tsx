import React, { useMemo } from "react";
import { Chart } from "primereact/chart";

interface IPropsPieChart {
    debitExpenseTotal?: number;
    creditExpenseTotal?: number;
    investmentTotal?: number;
}

const PieChart: React.FC<IPropsPieChart> = ({
    debitExpenseTotal = 0,
    creditExpenseTotal = 0,
    investmentTotal = 0,
}) => {
    const debitExpenseTotalSafe = Math.max(0, debitExpenseTotal);
    const creditSafe = Math.max(0, creditExpenseTotal);
    const investmentSafe = Math.max(0, investmentTotal);
    const hasData = debitExpenseTotalSafe > 0 || creditSafe > 0 || investmentSafe > 0;

    const chartData = useMemo(() => ({
        labels: ['Débito', 'Crédito', 'Investimentos'],
        datasets: [
            {
                data: [debitExpenseTotalSafe, creditSafe, investmentSafe],
                backgroundColor: ['#ec4899', '#6366f1', '#22c55e'],
                hoverBackgroundColor: ['#f472b6', '#818cf8', '#4ade80'],
                borderWidth: 2,
                borderColor: '#ffffff',
            },
        ],
    }), [debitExpenseTotalSafe, creditSafe, investmentSafe]);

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
                <p>Os compromissos em débito, crédito e investimentos aparecerão aqui conforme os lançamentos forem cadastrados.</p>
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