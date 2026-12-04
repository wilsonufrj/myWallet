import React, { useMemo, useState } from "react";
import { Column } from "primereact/column";
import { DataTable } from "primereact/datatable";
import { Button } from "primereact/button";
import { InputText } from "primereact/inputtext";
import { ColumnGroup } from "primereact/columngroup";
import { Row } from "primereact/row";
import { Tag } from "primereact/tag";
import TransacaoGastosDialog from "./TransacaoGastosDialog";
import ConfirmDeleteDialog from "./ConfirmDeleteDialog";
import { useAppDispatch } from "../redux/hooks";
import { removerGastos } from "../pages/Home/homeSlice";
import { ITransacaoGastos } from "../pages/Mes/Rateio";

interface IPropsDataTableGastos {
    transacoes: ITransacaoGastos[];
    titulo: string;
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

const DataTableGastos: React.FC<IPropsDataTableGastos> = ({ transacoes, titulo }) => {
    const dispatch = useAppDispatch();

    const [transacaoDialog, setTransacaoDialog] = useState(false);
    const [selectedTransacao, setSelectedTransacao] = useState<ITransacaoGastos | null>(null);
    const [selectedTransacoes, setSelectedTransacoes] = useState<ITransacaoGastos[]>([]);
    const [pendingDelete, setPendingDelete] = useState<ITransacaoGastos[] | null>(null);
    const [filtro, setFiltro] = useState('');

    const filteredTransacoes = useMemo(() => {
        const term = filtro.trim().toLowerCase();
        if (!term) return transacoes;
        return transacoes.filter(item =>
            (item.descricao || '').toLowerCase().includes(term) ||
            (item.responsavel || '').toLowerCase().includes(term) ||
            (item.banco || '').toLowerCase().includes(term) ||
            (item.tipoGasto || '').toLowerCase().includes(term)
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

    const openEdit = (item: ITransacaoGastos) => {
        setSelectedTransacao(item);
        setTransacaoDialog(true);
    };

    const solicitarExclusaoMultipla = () => {
        if (selectedTransacoes.length === 0) return;
        setPendingDelete(selectedTransacoes);
    };

    const solicitarExclusaoSingle = (item: ITransacaoGastos) => {
        setPendingDelete([item]);
    };

    const confirmarExclusao = () => {
        if (!pendingDelete || pendingDelete.length === 0) return;
        const ids = pendingDelete.map(item => item.id);
        dispatch(removerGastos(ids));
        setSelectedTransacoes(prev => prev.filter(item => !ids.includes(item.id)));
        setPendingDelete(null);
    };

    const footerGroupGastos = (
        <ColumnGroup>
            <Row>
                <Column footer="Total" colSpan={7} footerStyle={{ textAlign: 'left' }} />
                <Column
                    footer={formatCurrency(totalValor)}
                    footerStyle={{ textAlign: 'right' }}
                />
                <Column footer="" />
            </Row>
        </ColumnGroup>
    );

    const statusTemplate = (item: ITransacaoGastos) => (
        item.status === "Pago"
            ? <Tag value="Pago" severity="success" rounded />
            : <Tag value="Não Pago" severity="danger" rounded />
    );

    const actionsTemplate = (item: ITransacaoGastos) => (
        <div className="resumo-row-actions">
            <Button
                icon="pi pi-pencil"
                text
                rounded
                className="resumo-row-btn"
                aria-label={`Editar gasto ${item.descricao}`}
                onClick={() => openEdit(item)}
            />
            <Button
                icon="pi pi-trash"
                text
                rounded
                severity="danger"
                className="resumo-row-btn"
                aria-label={`Excluir gasto ${item.descricao}`}
                onClick={() => solicitarExclusaoSingle(item)}
            />
        </div>
    );

    const emptyMessage = (
        <div className="resumo-empty">
            <span className="resumo-empty-icon"><i className="pi pi-arrow-up-right" aria-hidden="true" /></span>
            <h3>{filtro.trim() ? 'Nenhum gasto encontrado' : 'Nenhum gasto cadastrado'}</h3>
            <p>
                {filtro.trim()
                    ? 'Tente ajustar o termo da busca para encontrar o lançamento.'
                    : 'Cadastre seus gastos do mês para acompanhar o balanço e o rateio por responsável.'}
            </p>
            {!filtro.trim() && (
                <Button label="Novo gasto" icon="pi pi-plus" className="resumo-action-btn" onClick={openNew} />
            )}
        </div>
    );

    return (
        <section className="resumo-card" aria-label={titulo}>
            <div className="resumo-card-header">
                <div className="resumo-card-heading">
                    <span className="resumo-card-icon resumo-card-icon--danger">
                        <i className="pi pi-arrow-up-right" aria-hidden="true" />
                    </span>
                    <div>
                        <h2 className="resumo-card-title">{titulo}</h2>
                        <div className="resumo-meta-pills">
                            <span className="resumo-pill">
                                {filteredTransacoes.length} {filteredTransacoes.length === 1 ? 'lançamento' : 'lançamentos'}
                            </span>
                            <span className="resumo-pill resumo-pill--danger">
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
                            placeholder="Buscar gasto..."
                            aria-label="Buscar gasto"
                            className="resumo-search-input"
                        />
                    </span>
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
                        label="Novo gasto"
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
                    selection={selectedTransacoes}
                    onSelectionChange={(e) => setSelectedTransacoes(e.value as ITransacaoGastos[])}
                    selectionMode="checkbox"
                    dataKey="id"
                    emptyMessage={emptyMessage}
                    onRowDoubleClick={(e) => openEdit(e.data as ITransacaoGastos)}
                    footerColumnGroup={filteredTransacoes.length > 0 ? footerGroupGastos : undefined}
                >
                    <Column selectionMode="multiple" exportable={false} style={{ width: '3rem' }} />
                    <Column
                        field="data"
                        header="Data"
                        sortable
                        body={(item: ITransacaoGastos) => formatDate(item.data)}
                        style={{ width: '8rem' }}
                    />
                    <Column field="responsavel" header="Responsável" sortable style={{ width: '10rem' }} />
                    <Column
                        field="tipoGasto"
                        header="Tipo"
                        sortable
                        style={{ width: '8.5rem' }}
                        body={(item: ITransacaoGastos) => <span className="resumo-pill">{tipoLabel(item.tipoGasto)}</span>}
                    />
                    <Column field="descricao" header="Descrição" sortable />
                    <Column field="banco" header="Banco" sortable style={{ width: '9.5rem' }} />
                    <Column
                        field="status"
                        header="Status"
                        sortable
                        style={{ width: '8rem' }}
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
                        style={{ width: '6.5rem' }}
                        body={actionsTemplate}
                    />
                </DataTable>
            </div>

            <TransacaoGastosDialog
                dialogState={transacaoDialog}
                setDialogState={setTransacaoDialog}
                transacao={selectedTransacao}
            />
            <ConfirmDeleteDialog
                visible={Boolean(pendingDelete && pendingDelete.length > 0)}
                title={pendingDelete && pendingDelete.length > 1 ? 'Excluir gastos' : 'Excluir gasto'}
                message={
                    pendingDelete && pendingDelete.length === 1
                        ? <>Tem certeza que deseja excluir o gasto <strong>{pendingDelete[0].descricao}</strong>?</>
                        : <>Tem certeza que deseja excluir os <strong>{pendingDelete?.length}</strong> gastos selecionados?</>
                }
                onConfirm={confirmarExclusao}
                onCancel={() => setPendingDelete(null)}
            />
        </section>
    );
};

export default DataTableGastos;