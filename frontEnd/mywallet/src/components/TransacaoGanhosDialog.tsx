import React, { useEffect, useState } from "react";
import { Sidebar } from "primereact/sidebar";
import { InputTextarea } from "primereact/inputtextarea";
import { InputNumber } from "primereact/inputnumber";
import { Button } from "primereact/button";
import { Dropdown } from "primereact/dropdown";
import { Calendar } from "primereact/calendar";
import { useAppDispatch } from "../redux/hooks";
import { adicionarEditarGanhos, transactionToView } from "../pages/Home/homeSlice";
import { ITransacao } from "../pages/Mes/Rateio";
import { IDropdown } from "./TransacaoGastosDialog";
import { Transacao } from "../domain/Transacao";
import { api, apiErrorMessage } from "../services/api";
import { parseTransactionDate as parseDate, toIsoDate, transactionPayload } from "../services/transactions";

interface PropsTransacaoGanhosDialog {
    transacao: ITransacao | null;
    dialogState: boolean;
    setDialogState: (open: boolean) => void;
    monthUuid?: string;
    onTransactionSaved?: () => void;
}

const DEFAULT_BANCOS: IDropdown[] = [
    { name: 'Nubank', code: 'Nubank' },
    { name: 'Itaú', code: 'Itau' },
    { name: 'PicPay', code: 'Picpay' },
    { name: 'Bradesco', code: 'Bradesco' },
    { name: 'Banco do Brasil', code: 'Banco do Brasil' },
    { name: 'Inter', code: 'Inter' },
    { name: 'Santander', code: 'Santander' },
    { name: 'Caixa', code: 'Caixa' },
];

const TransacaoGanhosDialog: React.FC<PropsTransacaoGanhosDialog> = ({
    transacao,
    dialogState,
    setDialogState,
    monthUuid,
    onTransactionSaved,
}) => {
    const dispatch = useAppDispatch();
    const isEditing = Boolean(transacao?.id || transacao?.uuid);

    const [data, setData] = useState<Date>(() => parseDate(transacao?.data));
    const [descricao, setDescricao] = useState<string>(transacao?.descricao || '');
    const [banco, setBanco] = useState<string>(transacao?.banco || '');
    const [valor, setValor] = useState<number | null>(
        typeof transacao?.valor === 'number' ? transacao.valor : null
    );
    const [error, setError] = useState<string | null>(null);
    const [saving, setSaving] = useState(false);

    useEffect(() => {
        if (!dialogState) return;
        setData(parseDate(transacao?.data));
        setDescricao(transacao?.descricao || '');
        setBanco(transacao?.banco || '');
        setValor(typeof transacao?.valor === 'number' ? transacao.valor : null);
        setError(null);
        setSaving(false);
    }, [transacao, dialogState]);

    const hideDialog = () => {
        if (saving) return;
        setDialogState(false);
    };

    const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (saving) return;
        if (!descricao.trim()) {
            setError('Informe uma descrição para o ganho.');
            return;
        }
        if (valor === null || valor <= 0) {
            setError('Informe um valor maior que zero.');
            return;
        }
        if (isEditing && !transacao?.uuid) {
            setError('Este ganho não possui identificação no servidor. Recarregue a página e tente novamente.');
            return;
        }
        let payload;
        try {
            payload = transactionPayload({
                ...transacao,
                id: transacao?.id || 0,
                data: toIsoDate(data),
                descricao,
                banco,
                valor,
                status: transacao?.status || 'Pago',
            }, true, monthUuid);
        } catch (err) {
            setError((err as Error).message);
            return;
        }
        setSaving(true);
        setError(null);
        try {
            const { data: saved } = transacao?.uuid
                ? await api.put<Transacao>(`/api/transaction/${transacao.uuid}`, payload)
                : await api.post<Transacao>('/api/transaction', payload);
            dispatch(adicionarEditarGanhos(transactionToView(saved, transacao?.id || 0, payload.month.uuid)));
            onTransactionSaved?.();
            setDialogState(false);
        } catch (err) {
            setError(apiErrorMessage(err, 'Não foi possível salvar o ganho.'));
        } finally {
            setSaving(false);
        }
    };

    return (
        <Sidebar
            visible={dialogState}
            position="right"
            className="transaction-editor"
            blockScroll
            dismissable={!saving}
            closeOnEscape={!saving}
            showCloseIcon={!saving}
            header={<h2 id="ganho-editor-title">{isEditing ? 'Editar ganho' : 'Novo ganho'}</h2>}
            aria-labelledby="ganho-editor-title"
            ariaCloseLabel="Fechar painel"
            onHide={hideDialog}
        >
            <form className="transaction-editor-form" onSubmit={handleSubmit} aria-busy={saving}>
                <div className="transaction-editor-fields">
                    <div className="transaction-editor-intro">
                        <span className="resumo-card-icon resumo-card-icon--success">
                            <i className="pi pi-arrow-down-left" aria-hidden="true" />
                        </span>
                        <p>
                            {isEditing
                                ? 'Atualize os dados do ganho selecionado.'
                                : 'Registre uma entrada de receita para atualizar o balanço do mês.'}
                        </p>
                    </div>

                    <div className="transaction-form-row">
                        <div className="transaction-field">
                            <label htmlFor="ganho-data" className="transaction-field-label">
                                Data<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <Calendar
                                disabled={saving}
                                inputId="ganho-data"
                                value={data}
                                dateFormat="dd/mm/yy"
                                showIcon
                                onChange={(e) => {
                                    if (e.value instanceof Date) {
                                        setData(e.value);
                                    }
                                }}
                            />
                        </div>

                        <div className="transaction-field">
                            <label htmlFor="ganho-valor" className="transaction-field-label">
                                Valor<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <InputNumber
                                disabled={saving}
                                inputId="ganho-valor"
                                value={valor}
                                onValueChange={(e) => setValor(e.value ?? null)}
                                mode="currency"
                                currency="BRL"
                                locale="pt-BR"
                                min={0}
                                placeholder="R$ 0,00"
                            />
                        </div>
                    </div>

                    <div className="transaction-field">
                        <label htmlFor="ganho-banco" className="transaction-field-label">
                            Banco / Conta
                        </label>
                        <Dropdown
                            disabled={saving}
                            inputId="ganho-banco"
                            value={banco}
                            onChange={(e) => setBanco(e.value)}
                            options={DEFAULT_BANCOS}
                            optionLabel="name"
                            optionValue="code"
                            placeholder="Selecione o banco"
                            filter
                            showClear
                        />
                    </div>

                    <div className="transaction-field">
                        <label htmlFor="ganho-descricao" className="transaction-field-label">
                            Descrição<span className="transaction-field-required" aria-hidden="true">*</span>
                        </label>
                        <InputTextarea
                            disabled={saving}
                            id="ganho-descricao"
                            value={descricao}
                            onChange={(e) => setDescricao(e.target.value)}
                            placeholder="Ex.: Salário, Freelance, Reembolso"
                            autoResize
                            rows={3}
                            required
                        />
                    </div>

                    {error && <p role="alert" className="resumo-error">{error}</p>}
                </div>

                <div className="transaction-editor-actions">
                    <Button
                        label="Cancelar"
                        type="button"
                        outlined
                        severity="secondary"
                        disabled={saving}
                        onClick={hideDialog}
                    />
                    <Button
                        label={isEditing ? 'Salvar alterações' : 'Salvar ganho'}
                        type="submit"
                        icon="pi pi-check"
                        disabled={saving}
                        loading={saving}
                    />
                </div>
            </form>
        </Sidebar>
    );
};

export default TransacaoGanhosDialog;
