import React, { useMemo, useState } from "react";
import { Column } from "primereact/column";
import { DataTable } from "primereact/datatable";
import { ColumnGroup } from "primereact/columngroup";
import { Row } from "primereact/row";
import { Button } from "primereact/button";
import { InputText } from "primereact/inputtext";
import TransacaoGanhosDialog from "./TransacaoGanhosDialog";
import ConfirmDeleteDialog from "./ConfirmDeleteDialog";
import CloneTransactionsButton from "./CloneTransactionsButton";
import { api, apiErrorMessage } from "../services/api";
import { useAppDispatch } from "../redux/hooks";
import { removerGanhos } from "../pages/Home/homeSlice";
import { ITransacao } from "../pages/Mes/Rateio";

interface IPropsDataTableGanhos {
    transacoes: ITransacao[];
    titulo: string;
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

const DataTableGanhos: React.FC<IPropsDataTableGanhos> = ({ transacoes, titulo, walletUuid, monthUuid, onTransactionsChanged }) => {
    const dispatch = useAppDispatch();

    const [transacaoDialog, setTransacaoDialog] = useState(false);
    const [selectedTransacao, setSelectedTransacao] = useState<ITransacao | null>(null);
    const [selectedTransacoes, setSelectedTransacoes] = useState<ITransacao[]>([]);
    const [pendingDelete, setPendingDelete] = useState<ITransacao[] | null>(null);
    const [filtro, setFiltro] = useState('');
    const [deleting, setDeleting] = useState(false);
    const [deleteError, setDeleteError] = useState<string | null>(null);

    const filteredTransacoes = useMemo(() => {
        const term = filtro.trim().toLowerCase();
        if (!term) return transacoes;
        return transacoes.filter(item =>
            (item.descricao || '').toLowerCase().includes(term) ||
            (item.banco || '').toLowerCase().includes(term)
        );
    }, [transacoes, filtro]);

    const totalValor = useMemo(
        () => filteredTransacoes.reduce((total, item) => total + (item?.valor ?? 0), 0),
        [filteredTransacoes]
    );

    const openNew = () => {
        setSelectedTransacao(null);
        setTransacaoDialog(true);
    };

    const openEdit = (item: ITransacao) => {
        setSelectedTransacao(item);
        setTransacaoDialog(true);
    };

    const solicitarExclusaoMultipla = () => {
        if (selectedTransacoes.length === 0) return;
        setPendingDelete(selectedTransacoes);
    };

    const solicitarExclusaoSingle = (item: ITransacao) => {
        setPendingDelete([item]);
    };

    const confirmarExclusao = async () => {
        if (deleting || !pendingDelete?.length) return;
        setDeleteError(null);
        if (pendingDelete.some(item => !item.uuid)) {
            setDeleteError('Não foi possível identificar os lançamentos. Recarregue a página.');
            return;
        }
        setDeleting(true);
        try {
            // Keep confirmed removals in sync even if another item in the selection fails.
            const results = await Promise.allSettled(pendingDelete.map(async item => {
                await api.delete(`/api/transaction/${item.uuid}`);
                return item;
            }));
            const removed = results.flatMap(result => result.status === 'fulfilled' ? [result.value.id] : []);
            dispatch(removerGanhos(removed));
            setSelectedTransacoes(prev => prev.filter(item => !removed.includes(item.id)));
            const failure = results.find(result => result.status === 'rejected') as PromiseRejectedResult | undefined;
            if (failure) {
                setPendingDelete(prev => prev?.filter(item => !removed.includes(item.id)) || null);
                setDeleteError(apiErrorMessage(failure.reason, 'Não foi possível excluir todos os lançamentos.'));
            } else {
                setPendingDelete(null);
            }
            if (removed.length) onTransactionsChanged?.();
        } finally {
            setDeleting(false);
        }
    };

    const footerGroupGanhos = (
        <ColumnGroup>
            <Row>
                <Column footer="Total" colSpan={4} footerStyle={{ textAlign: 'left' }} />
                <Column
                    footer={formatCurrency(totalValor)}
                    footerStyle={{ textAlign: 'right' }}
                />
                <Column footer="" />
            </Row>
        </ColumnGroup>
    );

    const actionsTemplate = (item: ITransacao) => (
        <div className="resumo-row-actions">
            <CloneTransactionsButton
                items={[{ uuid: item.uuid, description: item.descricao }]}
                sourceWalletUuid={walletUuid}
                ariaLabel={`Clonar ganho ${item.descricao}`}
                className="resumo-row-btn"
            />
            <Button
                icon="pi pi-pencil"
                text
                rounded
                className="resumo-row-btn"
                aria-label={`Editar ganho ${item.descricao}`}
                onClick={() => openEdit(item)}
            />
            <Button
                icon="pi pi-trash"
                text
                rounded
                severity="danger"
                className="resumo-row-btn"
                aria-label={`Excluir ganho ${item.descricao}`}
                onClick={() => solicitarExclusaoSingle(item)}
            />
        </div>
    );

    const emptyMessage = (
        <div className="resumo-empty">
            <span className="resumo-empty-icon"><i className="pi pi-arrow-down-left" aria-hidden="true" /></span>
            <h3>{filtro.trim() ? 'Nenhum ganho encontrado' : 'Nenhum ganho cadastrado'}</h3>
            <p>
                {filtro.trim()
                    ? 'Tente ajustar o termo da busca para encontrar o lançamento.'
                    : 'Adicione suas receitas do mês para acompanhar o saldo automaticamente.'}
            </p>
            {!filtro.trim() && (
                <Button label="Novo ganho" icon="pi pi-plus" className="resumo-action-btn" onClick={openNew} />
            )}
        </div>
    );

    return (
        <section className="resumo-card" aria-label={titulo}>
            <div className="resumo-card-header">
                <div className="resumo-card-heading">
                    <span className="resumo-card-icon resumo-card-icon--success">
                        <i className="pi pi-arrow-down-left" aria-hidden="true" />
                    </span>
                    <div>
                        <h2 className="resumo-card-title">{titulo}</h2>
                        <div className="resumo-meta-pills">
                            <span className="resumo-pill">
                                {filteredTransacoes.length} {filteredTransacoes.length === 1 ? 'lançamento' : 'lançamentos'}
                            </span>
                            <span className="resumo-pill resumo-pill--success">
                                {formatCurrency(totalValor)}
                            </span>
                        </div>
                    </div>
                </div>

                <div className="resumo-table-actions">
                    <span className="resumo-search-box">
                        <i className="pi pi-search" aria-hidden="true" />
                        <InputText
                            value={filtro}
                            onChange={(e) => setFiltro(e.target.value)}
                            placeholder="Buscar ganho..."
                            aria-label="Buscar ganho"
                            className="resumo-search-input"
                        />
                    </span>
                    {selectedTransacoes.length > 0 && (
                        <CloneTransactionsButton
                            items={selectedTransacoes.map(item => ({ uuid: item.uuid, description: item.descricao }))}
                            sourceWalletUuid={walletUuid}
                            label={`Clonar (${selectedTransacoes.length})`}
                            ariaLabel="Clonar ganhos selecionados"
                            className="resumo-action-btn"
                        />
                    )}
                    {selectedTransacoes.length > 0 && (
                        <Button
                            label={`Excluir (${selectedTransacoes.length})`}
                            icon="pi pi-trash"
                            severity="danger"
                            outlined
                            className="resumo-action-btn"
                            onClick={solicitarExclusaoMultipla}
                        />
                    )}
                    <Button
                        label="Novo ganho"
                        icon="pi pi-plus"
                        className="resumo-action-btn"
                        onClick={openNew}
                    />
                </div>
            </div>

            <div className="resumo-table-wrapper">
                <DataTable
                    value={filteredTransacoes}
                    className="resumo-table"
                    paginator={filteredTransacoes.length > 10}
                    rows={10}
                    footerColumnGroup={filteredTransacoes.length > 0 ? footerGroupGanhos : undefined}
                    selection={selectedTransacoes}
                    onSelectionChange={(e) => setSelectedTransacoes(e.value as ITransacao[])}
                    selectionMode="checkbox"
                    dataKey="id"
                    emptyMessage={emptyMessage}
                    onRowDoubleClick={(e) => openEdit(e.data as ITransacao)}
                >
                    <Column selectionMode="multiple" exportable={false} style={{ width: '3rem' }} />
                    <Column
                        field="data"
                        header="Data"
                        sortable
                        body={(item: ITransacao) => formatDate(item.data)}
                        style={{ width: '8.5rem' }}
                    />
                    <Column
                        field="descricao"
                        header="Descrição"
                        sortable
                        body={(item: ITransacao) => (
                            <span className="resumo-desc-cell">
                                <span>{item.descricao}</span>
                                {item.recurringCategory && (
                                    <span className="resumo-recurring-tag" title="Transação recorrente">
                                        <i className="pi pi-sync" aria-hidden="true" /> Recorrente
                                    </span>
                                )}
                            </span>
                        )}
                    />
                    <Column field="banco" header="Banco" sortable style={{ width: '11rem' }} />
                    <Column
                        field="valor"
                        header="Valor"
                        sortable
                        align="right"
                        alignHeader="right"
                        style={{ width: '10rem' }}
                        body={(item: ITransacao) => (
                            <span className="resumo-currency resumo-currency--positive">
                                {formatCurrency(item.valor)}
                            </span>
                        )}
                    />
                    <Column
                        header="Ações"
                        exportable={false}
                        align="right"
                        alignHeader="right"
                        style={{ width: '9rem', minWidth: '9rem' }}
                        body={actionsTemplate}
                    />
                </DataTable>
            </div>

            <TransacaoGanhosDialog
                dialogState={transacaoDialog}
                setDialogState={setTransacaoDialog}
                transacao={selectedTransacao}
                monthUuid={monthUuid}
                onTransactionSaved={onTransactionsChanged}
            />
            <ConfirmDeleteDialog
                loading={deleting}
                visible={Boolean(pendingDelete && pendingDelete.length > 0)}
                title={pendingDelete && pendingDelete.length > 1 ? 'Excluir ganhos' : 'Excluir ganho'}
                message={<>
                    {pendingDelete && pendingDelete.length === 1
                        ? <>Tem certeza que deseja excluir o ganho <strong>{pendingDelete[0].descricao}</strong>?</>
                        : <>Tem certeza que deseja excluir os <strong>{pendingDelete?.length}</strong> ganhos selecionados?</>}
                    {deleteError && <span role="alert" className="resumo-error" style={{ display: 'block' }}>{deleteError}</span>}
                </>}
                onConfirm={confirmarExclusao}
                onCancel={() => { setPendingDelete(null); setDeleteError(null); }}
            />
        </section>
    );
};

export default DataTableGanhos;
