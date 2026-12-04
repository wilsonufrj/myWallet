import React, { useEffect, useState } from "react";
import { Sidebar } from "primereact/sidebar";
import { InputTextarea } from "primereact/inputtextarea";
import { InputNumber } from "primereact/inputnumber";
import { Button } from "primereact/button";
import { Dropdown } from "primereact/dropdown";
import { Calendar } from "primereact/calendar";
import { useAppDispatch } from "../redux/hooks";
import { adicionarEditarGastos } from "../pages/Home/homeSlice";
import { ITransacaoGastos } from "../pages/Mes/Rateio";

interface IPropsTransacaoGastosDialog {
    transacao: ITransacaoGastos | null;
    dialogState: boolean;
    setDialogState: (open: boolean) => void;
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

const RESPONSAVEIS: IDropdown[] = [
    { name: 'Wilson', code: 'Wilson' },
    { name: 'Gabrielle', code: 'Gabrielle' },
    { name: 'Terezinha', code: 'Terezinha' },
    { name: 'Jocimar', code: 'Jocimar' },
    { name: 'Caio', code: 'Caio' },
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

const parseDate = (value?: string): Date => {
    if (!value) return new Date();
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? new Date() : parsed;
};

const TransacaoGastosDialog: React.FC<IPropsTransacaoGastosDialog> = ({
    transacao,
    dialogState,
    setDialogState,
}) => {
    const dispatch = useAppDispatch();
    const isEditing = Boolean(transacao?.id);

    const [responsavel, setResponsavel] = useState<string>(transacao?.responsavel || 'Wilson');
    const [tipoGasto, setTipoGasto] = useState<string>(transacao?.tipoGasto || 'Debito');
    const [data, setData] = useState<Date>(() => parseDate(transacao?.data));
    const [valor, setValor] = useState<number | null>(
        typeof transacao?.valor === 'number' ? transacao.valor : null
    );
    const [banco, setBanco] = useState<string>(transacao?.banco || '');
    const [status, setStatus] = useState<string>(transacao?.status || 'Nao_Pago');
    const [descricao, setDescricao] = useState<string>(transacao?.descricao || '');
    const [error, setError] = useState<string | null>(null);

    useEffect(() => {
        if (!dialogState) return;
        setResponsavel(transacao?.responsavel || 'Wilson');
        setTipoGasto(transacao?.tipoGasto || 'Debito');
        setData(parseDate(transacao?.data));
        setValor(typeof transacao?.valor === 'number' ? transacao.valor : null);
        setBanco(transacao?.banco || '');
        setStatus(transacao?.status || 'Nao_Pago');
        setDescricao(transacao?.descricao || '');
        setError(null);
    }, [transacao, dialogState]);

    const hideDialog = () => {
        setDialogState(false);
    };

    const handleSubmit = (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (!responsavel) {
            setError('Selecione o responsável pelo gasto.');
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
        dispatch(adicionarEditarGastos({
            id: transacao?.id || 0,
            responsavel,
            tipoGasto,
            data: data.toISOString(),
            descricao: descricao.trim(),
            banco: banco || 'Não informado',
            status: status || 'Nao_Pago',
            valor,
        }));
        setDialogState(false);
    };

    return (
        <Sidebar
            visible={dialogState}
            position="right"
            className="transaction-editor"
            blockScroll
            header={<h2 id="gasto-editor-title">{isEditing ? 'Editar gasto' : 'Novo gasto'}</h2>}
            aria-labelledby="gasto-editor-title"
            ariaCloseLabel="Fechar painel"
            onHide={hideDialog}
        >
            <form className="transaction-editor-form" onSubmit={handleSubmit}>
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
                                Valor<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <InputNumber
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
                            <Dropdown
                                inputId="gasto-responsavel"
                                value={responsavel}
                                onChange={(e) => setResponsavel(e.value)}
                                options={RESPONSAVEIS}
                                optionLabel="name"
                                optionValue="code"
                                placeholder="Selecione"
                            />
                        </div>

                        <div className="transaction-field">
                            <label htmlFor="gasto-tipo" className="transaction-field-label">
                                Tipo<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <Dropdown
                                inputId="gasto-tipo"
                                value={tipoGasto}
                                onChange={(e) => setTipoGasto(e.value)}
                                options={TIPOS_GASTO}
                                optionLabel="name"
                                optionValue="code"
                                placeholder="Selecione"
                            />
                        </div>
                    </div>

                    <div className="transaction-form-row">
                        <div className="transaction-field">
                            <label htmlFor="gasto-banco" className="transaction-field-label">
                                Banco / Cartão
                            </label>
                            <Dropdown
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
                                inputId="gasto-status"
                                value={status}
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
                        onClick={hideDialog}
                    />
                    <Button
                        label={isEditing ? 'Salvar alterações' : 'Salvar gasto'}
                        type="submit"
                        icon="pi pi-check"
                    />
                </div>
            </form>
        </Sidebar>
    );
};

export default TransacaoGastosDialog;