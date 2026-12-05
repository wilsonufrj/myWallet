import React, { useMemo, useState } from "react";
import { Column } from "primereact/column";
import { DataTable } from "primereact/datatable";
import { Dropdown } from "primereact/dropdown";
import { ColumnGroup } from "primereact/columngroup";
import { Row } from "primereact/row";
import { IDropdown } from "../../components/TransacaoGastosDialog";
import CloneTransactionsButton from "../../components/CloneTransactionsButton";
import StatusToggleTag from "../../components/StatusToggleTag";
import { useAppDispatch } from "../../redux/hooks";
import { adicionarEditarGastos, transactionToView, ITransacaoGastos } from "../Home/homeSlice";
import { api, apiErrorMessage } from "../../services/api";
import { transactionPayload } from "../../services/transactions";
import { Transacao } from "../../domain/Transacao";

export type { ITransacao, ITransacaoGastos } from "../Home/homeSlice";

interface IPropsRateio {
    gastos: ITransacaoGastos[];
    walletUuid?: string;
    monthUuid?: string;
    onTransactionsChanged?: () => void;
}

const formatCurrency = (value: number) => {
    const safe = Number.isFinite(value) ? value : 0;
    return safe.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
};

const formatDate = (value?: string) => {
    if (!value) return '—';
    const parsed = new Date(value);
    if (Number.isNaN(parsed.getTime())) return '—';
    return parsed.toLocaleDateString("pt-BR", {
        day: "2-digit",
        month: "2-digit",
        year: "numeric",
    });
};

const tipoLabel = (tipo?: string) => {
    if (tipo === 'Debito') return 'Débito';
    return tipo || '—';
};

const Rateio: React.FC<IPropsRateio> = ({ gastos, walletUuid, monthUuid, onTransactionsChanged }) => {
    const dispatch = useAppDispatch();
    const [responsavelSelecionado, setResponsavelSelecionado] = useState<string>('TODOS');
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const responsaveisOptions = useMemo<IDropdown[]>(() => {
        const unique = Array.from(
            new Set(
                gastos
                    .map(item => (item.responsavel || '').trim())
                    .filter(Boolean)
            )
        ).sort((a, b) => a.localeCompare(b, 'pt-BR'));

        return [
            { name: 'Todos os responsáveis', code: 'TODOS' },
            ...unique.map(nome => ({ name: nome, code: nome })),
        ];
    }, [gastos]);

    const selectTransacoes = useMemo(() => {
        if (responsavelSelecionado === 'TODOS') return gastos;
        return gastos.filter(item => item.responsavel === responsavelSelecionado);
    }, [gastos, responsavelSelecionado]);

    const totalGeral = useMemo(
        () => selectTransacoes.reduce((total, item) => total + (item.valor ?? 0), 0),
        [selectTransacoes]
    );

    const totalPago = useMemo(
        () => selectTransacoes
            .filter(item => item.status === 'Pago')
            .reduce((total, item) => total + (item.valor ?? 0), 0),
        [selectTransacoes]
    );

    const faltaPagar = useMemo(
        () => selectTransacoes
            .filter(item => item.status !== 'Pago')
            .reduce((total, item) => total + (item.valor ?? 0), 0),
        [selectTransacoes]
    );

    const toggleStatus = async (item: ITransacaoGastos) => {
        if (saving || item.creditCardUuid) return;
        setError(null);
        if (!item.uuid) {
            setError('Este gasto não possui identificação no servidor. Recarregue a página e tente novamente.');
            return;
        }
        const nextStatus = item.status === 'Pago' ? 'Nao_Pago' : 'Pago';
        let payload;
        try {
            payload = transactionPayload({ ...item, status: nextStatus }, false, monthUuid);
        } catch (err) {
            setError((err as Error).message);
            return;
        }
        setSaving(true);
        try {
            const { data: saved } = await api.put<Transacao>(`/api/transaction/${item.uuid}`, payload);
            dispatch(adicionarEditarGastos(transactionToView(saved, item.id, payload.month.uuid)));
            onTransactionsChanged?.();
        } catch (err) {
            setError(apiErrorMessage(err, 'Não foi possível atualizar o status do gasto.'));
        } finally {
            setSaving(false);
        }
    };

    const statusTemplate = (item: ITransacaoGastos) => (
        <StatusToggleTag
            isPaid={item.status === "Pago"}
            itemDescription={item.descricao}
            disabled={saving || Boolean(item.creditCardUuid)}
            onToggle={() => toggleStatus(item)}
        />
    );

    const footerGroupRateio = (
        <ColumnGroup>
            <Row>
                <Column footer="Falta pagar" colSpan={6} footerStyle={{ textAlign: 'left' }} />
                <Column
                    footer={formatCurrency(faltaPagar)}
                    footerStyle={{ textAlign: 'right' }}
                />
                <Column footer="" />
            </Row>
        </ColumnGroup>
    );

    const emptyMessage = (
        <div className="resumo-empty">
            <span className="resumo-empty-icon"><i className="pi pi-users" aria-hidden="true" /></span>
            <h3>Nenhum gasto para rateio</h3>
            <p>
                {responsavelSelecionado === 'TODOS'
                    ? 'Cadastre gastos na aba Planilhas para acompanhar os valores por responsável.'
                    : `Não há gastos registrados para ${responsavelSelecionado} neste mês.`}
            </p>
        </div>
    );

    return (
        <div className="resumo-section">
            {error && <p role="alert" className="resumo-error">{error}</p>}
            <div className="rateio-filter-bar">
                <div className="rateio-filter-field">
                    <label htmlFor="rateio-responsavel" className="rateio-filter-label">
                        Filtrar por responsável
                    </label>
                    <Dropdown
                        inputId="rateio-responsavel"
                        value={responsavelSelecionado}
                        onChange={(e) => setResponsavelSelecionado(e.value || 'TODOS')}
                        options={responsaveisOptions}
                        optionLabel="name"
                        optionValue="code"
                        placeholder="Selecione o responsável"
                        className="rateio-filter-dropdown"
                    />
                </div>
                <p className="rateio-filter-hint">
                    <i className="pi pi-info-circle" aria-hidden="true" />
                    Clique na etiqueta de status na tabela para marcar como Pago ou Não Pago.
                </p>
            </div>

            <div className="resumo-kpi-grid" aria-label="Resumo do rateio">
                <article className="resumo-kpi-card">
                    <div className="resumo-kpi-top">
                        <span className="resumo-kpi-label">Total de gastos</span>
                        <span className="resumo-card-icon">
                            <i className="pi pi-list" aria-hidden="true" />
                        </span>
                    </div>
                    <span className="resumo-kpi-value">{formatCurrency(totalGeral)}</span>
                </article>

                <article className="resumo-kpi-card">
                    <div className="resumo-kpi-top">
                        <span className="resumo-kpi-label">Total pago</span>
                        <span className="resumo-card-icon resumo-card-icon--success">
                            <i className="pi pi-check-circle" aria-hidden="true" />
                        </span>
                    </div>
                    <span className="resumo-kpi-value resumo-kpi-value--positive">
                        {formatCurrency(totalPago)}
                    </span>
                </article>

                <article className="resumo-kpi-card resumo-kpi-card--highlight">
                    <div className="resumo-kpi-top">
                        <span className="resumo-kpi-label">Falta pagar</span>
                        <span className="resumo-card-icon resumo-card-icon--danger">
                            <i className="pi pi-clock" aria-hidden="true" />
                        </span>
                    </div>
                    <span className={`resumo-kpi-value ${faltaPagar > 0 ? 'resumo-kpi-value--negative' : 'resumo-kpi-value--primary'}`}>
                        {formatCurrency(faltaPagar)}
                    </span>
                </article>
            </div>

            <section className="resumo-card" aria-label="Lançamentos do rateio">
                <div className="resumo-card-header">
                    <div className="resumo-card-heading">
                        <span className="resumo-card-icon">
                            <i className="pi pi-percentage" aria-hidden="true" />
                        </span>
                        <div>
                            <h2 className="resumo-card-title">
                                {responsavelSelecionado === 'TODOS'
                                    ? 'Rateio geral'
                                    : `Rateio — ${responsavelSelecionado}`}
                            </h2>
                            <div className="resumo-meta-pills">
                                <span className="resumo-pill">
                                    {selectTransacoes.length} {selectTransacoes.length === 1 ? 'lançamento' : 'lançamentos'}
                                </span>
                                <span className="resumo-pill resumo-pill--primary">
                                    Pendente: {formatCurrency(faltaPagar)}
                                </span>
                            </div>
                        </div>
                    </div>
                </div>

                <div className="resumo-table-wrapper">
                    <DataTable
                        value={selectTransacoes}
                        className="resumo-table"
                        paginator={selectTransacoes.length > 10}
                        rows={10}
                        dataKey="id"
                        footerColumnGroup={selectTransacoes.length > 0 ? footerGroupRateio : undefined}
                        emptyMessage={emptyMessage}
                    >
                        <Column field="responsavel" header="Responsável" sortable style={{ width: '10rem' }} />
                        <Column
                            field="tipoGasto"
                            header="Tipo"
                            sortable
                            style={{ width: '8.5rem' }}
                            body={(item: ITransacaoGastos) => <span className="resumo-pill">{tipoLabel(item.tipoGasto)}</span>}
                        />
                        <Column
                            field="data"
                            header="Data"
                            sortable
                            body={(item: ITransacaoGastos) => formatDate(item.data)}
                            style={{ width: '8rem' }}
                        />
                        <Column field="descricao" header="Descrição" sortable />
                        <Column field="banco" header="Banco" sortable style={{ width: '9.5rem' }} />
                        <Column
                            field="status"
                            header="Status"
                            sortable
                            style={{ width: '9rem' }}
                            body={statusTemplate}
                        />
                        <Column
                            field="valor"
                            header="Valor"
                            sortable
                            align="right"
                            alignHeader="right"
                            style={{ width: '9.5rem' }}
                            body={(item: ITransacaoGastos) => (
                                <span className="resumo-currency resumo-currency--negative">
                                    {formatCurrency(item.valor)}
                                </span>
                            )}
                        />
                        <Column
                            header="Ações"
                            exportable={false}
                            align="right"
                            alignHeader="right"
                            style={{ width: '5rem' }}
                            body={(item: ITransacaoGastos) => (
                                <CloneTransactionsButton
                                    items={[{ uuid: item.uuid, description: item.descricao }]}
                                    sourceWalletUuid={walletUuid}
                                    ariaLabel={`Clonar gasto ${item.descricao}`}
                                    className="resumo-row-btn"
                                />
                            )}
                        />
                    </DataTable>
                </div>
            </section>
        </div>
    );
};

export default Rateio;
