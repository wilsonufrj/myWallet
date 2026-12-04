import React from "react";
import PieChart from "../../components/PieChart";
import BarChart from "../../components/BarChart";
import { ITransacaoGastos } from "./Rateio";

interface IPropsBalanco {
    ganhosMes: number;
    saldoMesSeguinte: number;
    saldoInvestimentoMes: number;
    saldoAtual: number;
    gasto: number;
    dadosGastos: ITransacaoGastos[];
}

const formatCurrency = (value: number) => {
    const safe = Number.isFinite(value) ? value : 0;
    return safe.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
};

const Balanco: React.FC<IPropsBalanco> = ({
    ganhosMes,
    saldoMesSeguinte,
    saldoInvestimentoMes,
    saldoAtual,
    gasto,
    dadosGastos,
}) => {
    const cards = [
        {
            label: "Ganhos do mês",
            value: ganhosMes,
            icon: "pi pi-arrow-down-left",
            iconTone: "resumo-card-icon--success",
            valueTone: "resumo-kpi-value--positive",
            highlight: false,
        },
        {
            label: "Gastos",
            value: gasto,
            icon: "pi pi-arrow-up-right",
            iconTone: "resumo-card-icon--danger",
            valueTone: "resumo-kpi-value--negative",
            highlight: false,
        },
        {
            label: "Investimentos",
            value: saldoInvestimentoMes,
            icon: "pi pi-chart-line",
            iconTone: "resumo-card-icon--info",
            valueTone: "",
            highlight: false,
        },
        {
            label: "Passar o mês seguinte",
            value: saldoMesSeguinte,
            icon: "pi pi-forward",
            iconTone: "resumo-card-icon--warning",
            valueTone: "",
            highlight: false,
        },
        {
            label: "Sobrou para o mês",
            value: saldoAtual,
            icon: "pi pi-wallet",
            iconTone: "",
            valueTone: saldoAtual < 0 ? "resumo-kpi-value--negative" : "resumo-kpi-value--primary",
            highlight: true,
        },
    ];

    return (
        <div className="resumo-section">
            <div className="resumo-kpi-grid" aria-label="Indicadores do balanço">
                {cards.map(card => (
                    <article
                        key={card.label}
                        className={`resumo-kpi-card${card.highlight ? ' resumo-kpi-card--highlight' : ''}`}
                    >
                        <div className="resumo-kpi-top">
                            <span className="resumo-kpi-label">{card.label}</span>
                            <span className={`resumo-card-icon ${card.iconTone}`}>
                                <i className={card.icon} aria-hidden="true" />
                            </span>
                        </div>
                        <span className={`resumo-kpi-value ${card.valueTone}`}>
                            {formatCurrency(card.value)}
                        </span>
                    </article>
                ))}
            </div>

            <div className="resumo-charts-grid">
                <section className="resumo-card" aria-label="Gastos por dia do mês">
                    <div className="resumo-card-header">
                        <div className="resumo-card-heading">
                            <span className="resumo-card-icon">
                                <i className="pi pi-chart-bar" aria-hidden="true" />
                            </span>
                            <div>
                                <h2 className="resumo-card-title">Gastos por dia do mês</h2>
                                <p className="resumo-card-subtitle">Comparativo diário entre débito, crédito e investimentos</p>
                            </div>
                        </div>
                    </div>
                    <div className="resumo-card-body">
                        <BarChart gastos={dadosGastos} />
                    </div>
                </section>

                <section className="resumo-card" aria-label="Distribuição do orçamento">
                    <div className="resumo-card-header">
                        <div className="resumo-card-heading">
                            <span className="resumo-card-icon resumo-card-icon--info">
                                <i className="pi pi-chart-pie" aria-hidden="true" />
                            </span>
                            <div>
                                <h2 className="resumo-card-title">Distribuição do orçamento</h2>
                                <p className="resumo-card-subtitle">Proporção entre gastos, saldo e investimentos</p>
                            </div>
                        </div>
                    </div>
                    <div className="resumo-card-body">
                        <PieChart
                            gasto={gasto}
                            saldoMesSeguinte={saldoMesSeguinte}
                            saldoInvestimentoMes={saldoInvestimentoMes}
                        />
                    </div>
                </section>
            </div>
        </div>
    );
};

export default Balanco;