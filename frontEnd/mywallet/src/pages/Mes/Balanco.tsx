import React from "react";
import PieChart from "../../components/PieChart";
import BarChart from "../../components/BarChart";
import { MonthBalance } from "../../domain/MonthBalance";
import { ITransacaoGastos } from "./Rateio";

interface IPropsBalanco {
    balance: MonthBalance;
    dadosGastos: ITransacaoGastos[];
}

const formatCurrency = (value: number) => {
    const safe = Number.isFinite(value) ? value : 0;
    return safe.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
};

const Balanco: React.FC<IPropsBalanco> = ({ balance, dadosGastos }) => {
    const { incomeTotal: ganhosMes, investmentTotal: saldoInvestimentoMes,
        availableBalance: saldoAtual, expenseTotal: gasto } = balance;
    const saldoMesSeguinte = balance.nextMonth.projectedBalance;
    const paidExpenses = dadosGastos.filter(item => item.status === 'Pago' && !item.invoicePayment);
    const cards = [
        {
            label: "Sobrou para o mês",
            value: saldoAtual,
            icon: 'pi pi-wallet',
            iconTone: '',
            valueTone: saldoAtual < 0 ? "resumo-kpi-value--negative" : "resumo-kpi-value--primary",
            highlight: true,
        },
        {
            label: "Saldo previsto do mês seguinte",
            value: saldoMesSeguinte,
            icon: 'pi pi-forward',
            iconTone: 'resumo-card-icon--warning',
            valueTone: saldoMesSeguinte < 0 ? "resumo-kpi-value--negative" : "",
            highlight: false,
        },
        {
            label: "Ganhos do mês",
            value: ganhosMes,
            icon: 'pi pi-arrow-down-left',
            iconTone: 'resumo-card-icon--success',
            valueTone: "resumo-kpi-value--positive",
            highlight: false,
        },
        {
            label: "Gastos",
            value: gasto,
            icon: 'pi pi-arrow-up-right',
            iconTone: 'resumo-card-icon--danger',
            valueTone: "",
            highlight: false,
        },
        {
            label: "Investimentos",
            value: saldoInvestimentoMes,
            icon: 'pi pi-chart-line',
            iconTone: 'resumo-card-icon--info',
            valueTone: "",
            highlight: false,
        },
    ];

    return (
        <div className="resumo-section balance-overview">
            <div className="balance-section-heading">
                <h2>Saldo e pagamentos</h2>
                <p>Disponível no mês e compromissos já pagos.</p>
            </div>
            <div className="resumo-kpi-grid balance-metrics" aria-label="Indicadores do balanço">
                {cards.map(card => (
                    <article
                        key={card.label}
                        aria-label={card.label}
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
                        {card.label === 'Ganhos do mês' && <p className="resumo-kpi-note">
                            Recebidos: {formatCurrency(balance.receivedIncomeTotal)}
                        </p>}
                        {card.label === 'Gastos' && <dl className="resumo-expense-breakdown">
                            <div><dt>Gastos no débito</dt><dd>{formatCurrency(balance.debitExpenseTotal)}</dd></div>
                            <div><dt>Pago com crédito</dt><dd>{formatCurrency(balance.creditExpenseTotal)}</dd></div>
                            <div><dt>Investimentos</dt><dd>{formatCurrency(balance.investmentTotal)}</dd></div>
                        </dl>}
                        {card.label === 'Investimentos' && <p className="resumo-kpi-note">Somente investimentos pagos</p>}
                        {card.label === 'Saldo previsto do mês seguinte' && <p className="resumo-kpi-note">
                            Previsão para {String(balance.nextMonth.month).padStart(2, '0')}/{balance.nextMonth.year}, incluindo o crédito deste mês
                        </p>}
                        {card.highlight && <p className="resumo-kpi-note">Ganhos do mês menos gastos no débito e investimentos pagos</p>}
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
                                <p className="resumo-card-subtitle">Gastos e investimentos pagos por data da compra, incluindo pagamentos com crédito</p>
                            </div>
                        </div>
                    </div>
                    <div className="resumo-card-body">
                        <BarChart gastos={paidExpenses} />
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
                                <p className="resumo-card-subtitle">Valores pagos em débito, crédito e investimentos</p>
                            </div>
                        </div>
                    </div>
                    <div className="resumo-card-body">
                        <PieChart
                            debitExpenseTotal={balance.debitExpenseTotal}
                            creditExpenseTotal={balance.creditExpenseTotal}
                            investmentTotal={balance.investmentTotal}
                        />
                    </div>
                </section>
            </div>
        </div>
    );
};

export default Balanco;
