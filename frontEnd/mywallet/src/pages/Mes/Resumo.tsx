import React, { useCallback, useEffect, useState } from "react";
import { TabPanel, TabView } from "primereact/tabview";
import { Button } from "primereact/button";
import { useNavigate, useParams, useSearchParams } from "react-router-dom";
import { api, apiErrorMessage } from "../../services/api";
import { MonthBalance } from "../../domain/MonthBalance";
import { Mes } from "../../domain/Mes";
import { CartaoCredito } from "../../domain/CartaoCredito";
import { useAppDispatch, useAppSelector } from "../../redux/hooks";
import { carregarBalanco, carregarTransacoesMes } from "../Home/homeSlice";
import { fetchCartoes } from "../Cartoes/cartoesSlice";
import CartoesCreditoTab from "../../components/CartoesCreditoTab";
import Balanco from "./Balanco";
import FinancialDashboard from "../../components/FinancialDashboard";
import CollapsibleBalance from "../../components/CollapsibleBalance";
import Planilhas from "./Planilhas";
import Rateio from "./Rateio";
import "./resumo.css";

const MONTH_NAME_TO_NUMBER: Record<string, number> = {
    JANUARY: 1, JANEIRO: 1,
    FEBRUARY: 2, FEVEREIRO: 2,
    MARCH: 3, MARCO: 3,
    APRIL: 4, ABRIL: 4,
    MAY: 5, MAIO: 5,
    JUNE: 6, JUNHO: 6,
    JULY: 7, JULHO: 7,
    AUGUST: 8, AGOSTO: 8,
    SEPTEMBER: 9, SETEMBRO: 9,
    OCTOBER: 10, OUTUBRO: 10,
    NOVEMBER: 11, NOVEMBRO: 11,
    DECEMBER: 12, DEZEMBRO: 12,
};

const TAB_KEYS = ['balanco', 'planilhas', 'rateio', 'cartoes'];

function monthNameToNumber(name?: string): number {
    if (!name) return new Date().getMonth() + 1;
    const normalized = name
        .normalize('NFD')
        .replace(/[\u0300-\u036f]/g, '')
        .trim()
        .toUpperCase();
    return MONTH_NAME_TO_NUMBER[normalized] ?? (new Date().getMonth() + 1);
}

const Resumo: React.FC = () => {
    const navigate = useNavigate();
    const dispatch = useAppDispatch();
    const { id } = useParams<{ id: string }>();
    const [searchParams, setSearchParams] = useSearchParams();
    const activeTabIndex = Math.max(0, TAB_KEYS.indexOf(searchParams.get('aba') || 'balanco'));
    const [dados, setDados] = useState<Mes | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [refreshVersion, setRefreshVersion] = useState(0);
    const [balanceLoading, setBalanceLoading] = useState(true);
    const [balanceError, setBalanceError] = useState<string | null>(null);
    const [invoiceRefreshVersion, setInvoiceRefreshVersion] = useState(0);
    const [walletCards, setWalletCards] = useState<CartaoCredito[]>([]);

    const { balanco, planilhas } = useAppSelector(state => state.home);
    const reduxCartoes = useAppSelector(state => state.cartoes?.cartoes || []);
    const cartoes = dados?.wallet?.uuid && reduxCartoes.some(c => c.wallet?.uuid === dados.wallet.uuid)
        ? reduxCartoes
        : walletCards;

    const reloadMonth = useCallback(() => {
        setRefreshVersion(value => value + 1);
    }, []);

    useEffect(() => {
        const walletUuid = dados?.wallet?.uuid;
        if (!walletUuid) return;
        let active = true;
        api.get<CartaoCredito[]>('/api/credit-card', { params: { walletUuid } })
            .then(response => {
                if (active && Array.isArray(response.data)) {
                    setWalletCards(response.data);
                }
            })
            .catch(() => { /* ignore if cards cannot be preloaded */ });
        return () => { active = false; };
    }, [dados?.wallet?.uuid]);

    useEffect(() => {
        setDados(null);
        dispatch(carregarBalanco(null));
        dispatch(carregarTransacoesMes({ name: '', transactions: [] }));
    }, [id, dispatch]);

    useEffect(() => {
        let active = true;
        setError(null);
        setBalanceLoading(true);
        setBalanceError(null);
        api.get<Mes>(`/api/month/${id}`)
            .then(response => {
                if (!active) return;
                setDados(response.data);
                dispatch(carregarTransacoesMes({
                    uuid: response.data.uuid,
                    name: response.data.name,
                    transactions: response.data.transactions || [],
                }));
                if (refreshVersion > 0) {
                    setInvoiceRefreshVersion(value => value + 1);
                    if (response.data.wallet?.uuid) dispatch(fetchCartoes(response.data.wallet.uuid));
                }
            })
            .catch(err => { if (active) setError(apiErrorMessage(err, 'Não foi possível carregar o mês.')); });
        api.get<MonthBalance>(`/api/month/${id}/balance`)
            .then(response => { if (active) dispatch(carregarBalanco(response.data)); })
            .catch(err => {
                if (active) {
                    dispatch(carregarBalanco(null));
                    setBalanceError(apiErrorMessage(err, 'Não foi possível atualizar o balanço.'));
                }
            })
            .finally(() => { if (active) setBalanceLoading(false); });
        return () => { active = false; };
    }, [id, dispatch, refreshVersion]);

    if (error) return <div><p role="alert" className="resumo-error">{error}</p>
        <Button label="Tentar novamente" onClick={reloadMonth} /></div>;
    if (!dados) return <p role="status" className="resumo-status">Carregando...</p>;

    const totalLancamentos = planilhas.ganhos.length + planilhas.gastos.length;

    return (
        <section className="resumo-page" aria-label={`Resumo de ${dados.name}`}>
            <header className="resumo-header">
                <div className="resumo-header-main">
                    <span className="resumo-header-icon">
                        <i className="pi pi-calendar" aria-hidden="true" />
                    </span>
                    <div>
                        <div className="resumo-header-title-row">
                            <h1 className="resumo-title">{dados.name}</h1>
                            {dados.year && <span className="resumo-year-badge">{dados.year}</span>}
                        </div>
                        <p className="resumo-subtitle">
                            {totalLancamentos === 0
                                ? 'Nenhum lançamento registrado ainda'
                                : `${totalLancamentos} ${totalLancamentos === 1 ? 'lançamento registrado' : 'lançamentos registrados'}`}
                        </p>
                    </div>
                </div>

                {dados.wallet?.uuid && (
                    <div className="resumo-header-actions">
                        <Button
                            label="Recorrentes"
                            icon="pi pi-sync"
                            outlined
                            className="resumo-recurring-button"
                            onClick={() => navigate(`/recorrentes?wallet=${dados.wallet.uuid}`)}
                        />
                        <Button
                            label="Voltar aos meses"
                            icon="pi pi-arrow-left"
                            text
                            className="resumo-back-button"
                            onClick={() => navigate(`/mes/${dados.wallet.uuid}?ano=${dados.year}`)}
                        />
                    </div>
                )}
            </header>

            <TabView className="resumo-tabs" scrollable activeIndex={activeTabIndex} onTabChange={event => {
                const nextParams = new URLSearchParams(searchParams);
                nextParams.set('aba', TAB_KEYS[event.index]);
                setSearchParams(nextParams, { replace: true });
            }}>
                <TabPanel header="Balanço" leftIcon="pi pi-calculator">
                    <CollapsibleBalance key={dados.uuid} title="Planejado e análise de IA" openLabel="Abrir" closeLabel="Fechar">
                        <FinancialDashboard key={dados.uuid} scope="month" uuid={dados.uuid} refreshVersion={refreshVersion} />
                    </CollapsibleBalance>
                    {balanceLoading ? <p role="status">Atualizando balanço...</p> : balanceError ? (
                        <div>
                            <p role="alert" className="resumo-error">{balanceError}</p>
                            <Button label="Tentar novamente" onClick={reloadMonth} />
                        </div>
                    ) : balanco && (
                        <Balanco balance={balanco}
                            dadosGastos={planilhas.gastos.filter(item => !item.invoicePayment)} />
                    )}
                </TabPanel>
                <TabPanel header="Planilhas" leftIcon="pi pi-table">
                    <Planilhas
                        dadosGanhos={planilhas.ganhos}
                        dadosGastos={planilhas.gastos}
                        walletUuid={dados.wallet?.uuid}
                        monthUuid={dados.uuid}
                        cartoes={cartoes}
                        onTransactionsChanged={reloadMonth}
                    />
                </TabPanel>
                <TabPanel header="Rateio" leftIcon="pi pi-percentage">
                    <Rateio gastos={planilhas.gastos.filter(item => !item.invoicePayment)} walletUuid={dados.wallet?.uuid}
                        monthUuid={dados.uuid} onTransactionsChanged={reloadMonth} />
                </TabPanel>
                {dados.wallet?.uuid && (
                    <TabPanel header="Cartões de crédito" leftIcon="pi pi-credit-card">
                        <CartoesCreditoTab
                            walletUuid={dados.wallet.uuid}
                            refreshVersion={invoiceRefreshVersion}
                            competenceYear={dados.year}
                            competenceMonth={monthNameToNumber(dados.name)}
                            onTransactionsChanged={reloadMonth}
                        />
                    </TabPanel>
                )}
            </TabView>
        </section>
    );
};

export default Resumo;
