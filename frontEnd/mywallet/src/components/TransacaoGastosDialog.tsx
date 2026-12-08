import React, { useEffect, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { Sidebar } from "primereact/sidebar";
import { InputTextarea } from "primereact/inputtextarea";
import { InputText } from "primereact/inputtext";
import { InputNumber } from "primereact/inputnumber";
import { Button } from "primereact/button";
import { Dropdown } from "primereact/dropdown";
import { Calendar } from "primereact/calendar";
import { useAppDispatch } from "../redux/hooks";
import { adicionarEditarGastos, transactionToView } from "../pages/Home/homeSlice";
import { ITransacaoGastos } from "../pages/Mes/Rateio";
import { BancoCartao, CartaoCredito } from "../domain/CartaoCredito";
import { Transacao } from "../domain/Transacao";
import { api, apiErrorMessage } from "../services/api";
import { parseTransactionDate as parseDate, toIsoDate, transactionPayload } from "../services/transactions";

interface IPropsTransacaoGastosDialog {
    transacao: ITransacaoGastos | null;
    dialogState: boolean;
    setDialogState: (open: boolean) => void;
    monthUuid?: string;
    cartoes?: CartaoCredito[];
    onTransactionSaved?: () => void;
}

export interface IDropdown {
    code: string;
    name: string;
}

const BANCOS: IDropdown[] = [
    { name: 'Nubank', code: 'Nubank' },
    { name: 'Itaú', code: 'Itau' },
    { name: 'PicPay', code: 'Picpay' },
    { name: 'Bradesco', code: 'Bradesco' },
    { name: 'Banco do Brasil', code: 'Banco do Brasil' },
    { name: 'Inter', code: 'Inter' },
    { name: 'Santander', code: 'Santander' },
    { name: 'Caixa', code: 'Caixa' },
];

const TIPOS_GASTO: IDropdown[] = [
    { name: 'Débito', code: 'Debito' },
    { name: 'Crédito', code: 'Crédito' },
    { name: 'Investimento', code: 'Investimento' },
];

const STATUS_OPTIONS: IDropdown[] = [
    { name: 'Não Pago', code: 'Nao_Pago' },
    { name: 'Pago', code: 'Pago' },
];

const BACKEND_BANK_TO_UI: Record<BancoCartao, string> = {
    NUBANK: 'Nubank',
    ITAU: 'Itau',
    PICPAY: 'Picpay',
};

const TransacaoGastosDialog: React.FC<IPropsTransacaoGastosDialog> = ({
    transacao,
    dialogState,
    setDialogState,
    monthUuid,
    cartoes = [],
    onTransactionSaved,
}) => {
    const dispatch = useAppDispatch();
    const isEditing = Boolean(transacao?.id || transacao?.uuid);
    const minInstallments = transacao?.installmentNumber || 1;

    const [responsavel, setResponsavel] = useState<string>(transacao?.responsavel || '');
    const [tipoGasto, setTipoGasto] = useState<string>(transacao?.tipoGasto || 'Debito');
    const [data, setData] = useState<Date>(() => parseDate(transacao?.data));
    const [valor, setValor] = useState<number | null>(
        typeof transacao?.valor === 'number' ? transacao.valor : null
    );
    const [banco, setBanco] = useState<string>(transacao?.banco || '');
    const [creditCardUuid, setCreditCardUuid] = useState<string | null>(transacao?.creditCardUuid ?? null);
    const [installments, setInstallments] = useState<number | null>(transacao?.installments || 1);
    const [status, setStatus] = useState<string>(transacao?.status || 'Nao_Pago');
    const [descricao, setDescricao] = useState<string>(transacao?.descricao || '');
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState<string | null>(null);

    const cardOptions = useMemo(
        () =>
            cartoes.map(card => ({
                name: `${card.name} (${BACKEND_BANK_TO_UI[card.bank] || card.bank})`,
                code: card.uuid,
            })),
        [cartoes]
    );

    useEffect(() => {
        if (!dialogState) return;
        setResponsavel(transacao?.responsavel || '');
        setTipoGasto(transacao?.tipoGasto || 'Debito');
        setData(parseDate(transacao?.data));
        setValor(typeof transacao?.valor === 'number' ? transacao.valor : null);
        setBanco(transacao?.banco || '');
        setCreditCardUuid(transacao?.creditCardUuid ?? null);
        setInstallments(transacao?.installments || 1);
        setStatus(transacao?.status || 'Nao_Pago');
        setDescricao(transacao?.descricao || '');
        setSaving(false);
        setError(null);
    }, [transacao, dialogState]);

    const hideDialog = () => {
        if (saving) return;
        setDialogState(false);
    };

    const handleTipoChange = (nextTipo: string) => {
        setTipoGasto(nextTipo);
        if (nextTipo !== 'Crédito') {
            setCreditCardUuid(null);
        }
    };

    const handleCardChange = (nextCardUuid: string | null) => {
        setCreditCardUuid(nextCardUuid);
        if (nextCardUuid) {
            const matched = cartoes.find(c => c.uuid === nextCardUuid);
            if (matched) {
                setBanco(BACKEND_BANK_TO_UI[matched.bank] || matched.bank);
            }
        }
    };

    const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (saving) return;
        if (!responsavel.trim()) {
            setError('Informe o responsável pelo gasto.');
            return;
        }
        if (!tipoGasto) {
            setError('Selecione o tipo de gasto.');
            return;
        }
        if (!descricao.trim()) {
            setError('Informe uma descrição para o gasto.');
            return;
        }
        if (valor === null || valor <= 0) {
            setError('Informe um valor maior que zero.');
            return;
        }

        const effectiveCardUuid = tipoGasto === 'Crédito' ? creditCardUuid : null;
        if (tipoGasto === 'Crédito' && !effectiveCardUuid && (!isEditing || transacao?.creditCardUuid || transacao?.tipoGasto !== 'Crédito')) {
            setError('Selecione um cartão de crédito.');
            return;
        }
        const totalInstallments = tipoGasto === 'Crédito' ? installments : 1;
        if (totalInstallments === null || !Number.isInteger(totalInstallments) ||
            totalInstallments < minInstallments || totalInstallments > 120) {
            setError(`O número de parcelas deve estar entre ${minInstallments} e 120.`);
            return;
        }
        const selectedCard = effectiveCardUuid ? cartoes.find(c => c.uuid === effectiveCardUuid) : null;
        if (isEditing && !transacao?.uuid) {
            setError('Este gasto não possui identificação no servidor. Recarregue a página e tente novamente.');
            return;
        }
        let apiPayload;
        try {
            apiPayload = transactionPayload({
                ...transacao,
                id: transacao?.id || 0,
                data: toIsoDate(data),
                descricao,
                valor,
                banco: selectedCard?.bank || banco,
                tipoGasto,
                responsavel,
                status: effectiveCardUuid ? "Pago" : status,
                installments: totalInstallments,
                creditCardUuid: effectiveCardUuid,
            }, false, monthUuid);
        } catch (err) {
            setError((err as Error).message);
            return;
        }
        setSaving(true);
        setError(null);
        try {
            if (!isEditing && effectiveCardUuid && totalInstallments > 1) {
                await api.post<Transacao[]>(`/api/credit-card/${effectiveCardUuid}/expenses`, {
                    date: apiPayload.date,
                    description: apiPayload.description,
                    amount: apiPayload.amount,
                    installments: totalInstallments,
                    responsiblePerson: apiPayload.responsiblePerson,
                    status: apiPayload.status,
                });
            } else {
                const { data: saved } = transacao?.uuid
                    ? await api.put<Transacao>(`/api/transaction/${transacao.uuid}`, apiPayload)
                    : await api.post<Transacao>('/api/transaction', apiPayload);
                dispatch(adicionarEditarGastos(transactionToView(saved, transacao?.id || 0, apiPayload.month.uuid)));
            }
            onTransactionSaved?.();
            setDialogState(false);
        } catch (err) {
            setError(apiErrorMessage(err, 'Não foi possível salvar o gasto.'));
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
            header={<h2 id="gasto-editor-title">{isEditing ? 'Editar gasto' : 'Novo gasto'}</h2>}
            aria-labelledby="gasto-editor-title"
            ariaCloseLabel="Fechar painel"
            onHide={hideDialog}
        >
            <form className="transaction-editor-form" onSubmit={handleSubmit} aria-busy={saving}>
                <div className="transaction-editor-fields">
                    <div className="transaction-editor-intro">
                        <span className="resumo-card-icon resumo-card-icon--danger">
                            <i className="pi pi-arrow-up-right" aria-hidden="true" />
                        </span>
                        <p>
                            {isEditing
                                ? 'Atualize os dados do gasto selecionado.'
                                : 'Adicione uma despesa ou investimento para acompanhar no balanço e no rateio.'}
                        </p>
                    </div>

                    <div className="transaction-form-row">
                        <div className="transaction-field">
                            <label htmlFor="gasto-data" className="transaction-field-label">
                                Data<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <Calendar
                                disabled={saving}
                                inputId="gasto-data"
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
                            <label htmlFor="gasto-valor" className="transaction-field-label">
                                {!isEditing && creditCardUuid && tipoGasto === 'Crédito' && (installments ?? 1) > 1 ? 'Valor total' : 'Valor'}
                                <span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <InputNumber
                                disabled={saving}
                                inputId="gasto-valor"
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

                    <div className="transaction-form-row">
                        <div className="transaction-field">
                            <label htmlFor="gasto-responsavel" className="transaction-field-label">
                                Responsável<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <InputText
                                disabled={saving}
                                id="gasto-responsavel"
                                value={responsavel}
                                onChange={(e) => setResponsavel(e.target.value)}
                                placeholder="Ex.: Wilson, Gabrielle"
                                required
                            />
                        </div>

                        <div className="transaction-field">
                            <label htmlFor="gasto-tipo" className="transaction-field-label">
                                Tipo<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <Dropdown
                                inputId="gasto-tipo"
                                value={tipoGasto}
                                onChange={(e) => handleTipoChange(e.value)}
                                options={TIPOS_GASTO}
                                optionLabel="name"
                                optionValue="code"
                                placeholder="Selecione"
                                disabled={saving}
                            />
                        </div>
                    </div>

                    {tipoGasto === 'Crédito' && (
                        <div className="transaction-field">
                            <label htmlFor="gasto-parcelas" className="transaction-field-label">
                                Parcelas
                            </label>
                            <InputNumber
                                inputId="gasto-parcelas"
                                value={installments}
                                onValueChange={e => setInstallments(e.value ?? null)}
                                min={minInstallments}
                                max={120}
                                maxFractionDigits={0}
                                useGrouping={false}
                                disabled={saving || Boolean(transacao?.recurringCategory)}
                                aria-describedby="gasto-parcelas-hint"
                            />
                            <small id="gasto-parcelas-hint" className="cc-field-hint">
                                {transacao?.recurringCategory
                                    ? 'Gastos recorrentes têm uma parcela por lançamento.'
                                    : isEditing
                                        ? `Parcela atual: ${transacao?.installmentNumber ?? 1}. Alterações afetam apenas este lançamento.`
                                        : 'Use 1 para compra em uma única parcela.'}
                            </small>
                        </div>
                    )}

                    {tipoGasto === 'Crédito' && (
                        <div className="transaction-field">
                            <label htmlFor="gasto-cartao" className="transaction-field-label">
                                Cartão de crédito
                            </label>
                            <Dropdown
                                inputId="gasto-cartao"
                                value={creditCardUuid}
                                onChange={(e) => handleCardChange(e.value ?? null)}
                                options={cardOptions}
                                optionLabel="name"
                                optionValue="code"
                                placeholder="Selecione um cartão de crédito"
                                emptyMessage="Nenhum cartão cadastrado"
                                showClear
                                disabled={saving || cardOptions.length === 0}
                                aria-describedby="gasto-cartao-hint"
                            />
                            <small id="gasto-cartao-hint" className="cc-field-hint" role={cardOptions.length === 0 ? 'status' : undefined}>
                                {cardOptions.length === 0
                                    ? <>
                                        Nenhum cartão de crédito cadastrado.{' '}
                                        {monthUuid && <Link to={`/resumo/${monthUuid}?aba=cartoes`} onClick={hideDialog}>
                                            Cadastrar cartão de crédito
                                        </Link>}
                                    </>
                                    : 'Selecione o cartão usado na compra. O banco será preenchido automaticamente.'}
                            </small>
                        </div>
                    )}

                    <div className="transaction-form-row">
                        <div className="transaction-field">
                            <label htmlFor="gasto-banco" className="transaction-field-label">
                                Banco
                            </label>
                            <Dropdown
                                disabled={saving || Boolean(creditCardUuid)}
                                inputId="gasto-banco"
                                value={banco}
                                onChange={(e) => setBanco(e.value)}
                                options={BANCOS}
                                optionLabel="name"
                                optionValue="code"
                                placeholder="Selecione"
                                filter
                                showClear
                            />
                        </div>

                        <div className="transaction-field">
                            <label htmlFor="gasto-status" className="transaction-field-label">
                                Status
                            </label>
                            <Dropdown
                                disabled={saving || Boolean(creditCardUuid && tipoGasto === "Crédito")}
                                inputId="gasto-status"
                                value={creditCardUuid && tipoGasto === "Crédito" ? "Pago" : status}
                                onChange={(e) => setStatus(e.value)}
                                options={STATUS_OPTIONS}
                                optionLabel="name"
                                optionValue="code"
                            />
                        </div>
                    </div>

                    <div className="transaction-field">
                        <label htmlFor="gasto-descricao" className="transaction-field-label">
                            Descrição<span className="transaction-field-required" aria-hidden="true">*</span>
                        </label>
                        <InputTextarea
                            disabled={saving}
                            id="gasto-descricao"
                            value={descricao}
                            onChange={(e) => setDescricao(e.target.value)}
                            placeholder="Ex.: Supermercado, Aluguel, Transporte"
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
                        label={isEditing ? 'Salvar alterações' : 'Salvar gasto'}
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

export default TransacaoGastosDialog;
