import React, { useEffect, useState } from "react";
import { TabPanel, TabView } from "primereact/tabview";
import { Button } from "primereact/button";
import { useNavigate, useParams } from "react-router-dom";
import { api, apiErrorMessage } from "../../services/api";
import { Mes } from "../../domain/Mes";
import { useAppDispatch, useAppSelector } from "../../redux/hooks";
import { carregarTransacoesMes } from "../Home/homeSlice";
import Balanco from "./Balanco";
import Planilhas from "./Planilhas";
import Rateio from "./Rateio";
import "./resumo.css";

const Resumo: React.FC = () => {
    const navigate = useNavigate();
    const dispatch = useAppDispatch();
    const { id } = useParams<{ id: string }>();
    const [dados, setDados] = useState<Mes | null>(null);
    const [error, setError] = useState<string | null>(null);

    const { balanco, planilhas } = useAppSelector(state => state.home);

    useEffect(() => {
        let active = true;
        setError(null);
        setDados(null);
        dispatch(carregarTransacoesMes({ name: '', transactions: [] }));
        api.get<Mes>(`/api/month/${id}`)
            .then(response => {
                if (active) {
                    setDados(response.data);
                    dispatch(carregarTransacoesMes({
                        name: response.data.name,
                        transactions: response.data.transactions || [],
                    }));
                }
            })
            .catch(err => { if (active) setError(apiErrorMessage(err, 'Não foi possível carregar o mês.')); });
        return () => { active = false; };
    }, [id, dispatch]);

    if (error) return <p role="alert" className="resumo-error">{error}</p>;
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
                    <Button
                        label="Voltar aos meses"
                        icon="pi pi-arrow-left"
                        text
                        className="resumo-back-button"
                        onClick={() => navigate(`/mes/${dados.wallet.uuid}`)}
                    />
                )}
            </header>

            <TabView className="resumo-tabs">
                <TabPanel header="Balanço" leftIcon="pi pi-calculator">
                    <Balanco
                        ganhosMes={balanco.ganhosMes ?? 0}
                        gasto={balanco.gasto ?? 0}
                        saldoAtual={balanco.saldoAtual ?? 0}
                        saldoInvestimentoMes={balanco.saldoInvestimentoMes ?? 0}
                        saldoMesSeguinte={balanco.saldoMesSeguinte ?? 0}
                        dadosGastos={planilhas.gastos}
                    />
                </TabPanel>
                <TabPanel header="Planilhas" leftIcon="pi pi-table">
                    <Planilhas
                        dadosGanhos={planilhas.ganhos}
                        dadosGastos={planilhas.gastos}
                    />
                </TabPanel>
                <TabPanel header="Rateio" leftIcon="pi pi-percentage">
                    <Rateio gastos={planilhas.gastos} />
                </TabPanel>
            </TabView>
        </section>
    );
};

export default Resumo;
