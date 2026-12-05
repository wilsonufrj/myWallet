import React, { useEffect, useState } from 'react';
import { Sidebar } from 'primereact/sidebar';
import { InputText } from 'primereact/inputtext';
import { InputNumber } from 'primereact/inputnumber';
import { Dropdown } from 'primereact/dropdown';
import { Button } from 'primereact/button';
import { BancoCartao, CartaoCredito, CartaoCreditoPayload } from '../domain/CartaoCredito';

interface CartaoCreditoDialogProps {
    visible: boolean;
    card: CartaoCredito | null;
    walletUuid: string;
    saving: boolean;
    apiError: string | null;
    onHide: () => void;
    onSave: (payload: CartaoCreditoPayload, editingUuid?: string) => Promise<boolean>;
}

const BANCOS: { label: string; value: BancoCartao }[] = [
    { label: 'Nubank', value: 'NUBANK' },
    { label: 'Itaú', value: 'ITAU' },
    { label: 'PicPay', value: 'PICPAY' },
];

const formatCurrency = (value: number | null | undefined) => {
    const safe = typeof value === 'number' && Number.isFinite(value) ? value : 0;
    return safe.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
};

const CartaoCreditoDialog: React.FC<CartaoCreditoDialogProps> = ({
    visible,
    card,
    walletUuid,
    saving,
    apiError,
    onHide,
    onSave,
}) => {
    const isEditing = Boolean(card);
    const [name, setName] = useState('');
    const [bank, setBank] = useState<BancoCartao>('NUBANK');
    const [paymentDay, setPaymentDay] = useState<number | null>(10);
    const [creditLimit, setCreditLimit] = useState<number | null>(null);
    const [formError, setFormError] = useState<string | null>(null);

    useEffect(() => {
        if (!visible) return;
        setName(card?.name || '');
        setBank(card?.bank || 'NUBANK');
        setPaymentDay(card?.paymentDay ?? 10);
        setCreditLimit(typeof card?.creditLimit === 'number' ? card.creditLimit : null);
        setFormError(null);
    }, [visible, card]);

    const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        const trimmedName = name.trim();
        if (!trimmedName) {
            setFormError('Informe o nome do cartão de crédito.');
            return;
        }
        if (paymentDay === null || paymentDay < 1 || paymentDay > 31) {
            setFormError('Informe um dia de vencimento entre 1 e 31.');
            return;
        }
        if (creditLimit === null || creditLimit <= 0) {
            setFormError('Informe um limite total maior que zero.');
            return;
        }
        if (card && creditLimit < (card.usedLimit ?? 0)) {
            setFormError(
                `O limite total não pode ser menor que o limite utilizado (${formatCurrency(card.usedLimit)}).`
            );
            return;
        }
        setFormError(null);

        const payload: CartaoCreditoPayload = {
            name: trimmedName,
            bank,
            paymentDay: Math.trunc(paymentDay),
            creditLimit: Number(creditLimit.toFixed(2)),
            wallet: { uuid: walletUuid },
        };

        const success = await onSave(payload, card?.uuid);
        if (success) {
            onHide();
        }
    };

    const displayedError = formError || apiError;

    return (
        <Sidebar
            visible={visible}
            position="right"
            className="transaction-editor"
            blockScroll
            dismissable={!saving}
            closeOnEscape={!saving}
            showCloseIcon={!saving}
            header={<h2 id="card-editor-title">{isEditing ? 'Editar cartão' : 'Novo cartão de crédito'}</h2>}
            aria-labelledby="card-editor-title"
            ariaCloseLabel="Fechar painel"
            onHide={() => { if (!saving) onHide(); }}
        >
            <form className="transaction-editor-form" onSubmit={handleSubmit} aria-busy={saving}>
                <div className="transaction-editor-fields">
                    <div className="transaction-editor-intro">
                        <span className="resumo-card-icon">
                            <i className="pi pi-credit-card" aria-hidden="true" />
                        </span>
                        <p>
                            {isEditing
                                ? 'Atualize os dados do cartão de crédito. O fechamento é calculado automaticamente 7 dias antes do vencimento.'
                                : 'Cadastre um cartão de crédito na carteira para controlar limites, faturas e gastos mensais.'}
                        </p>
                    </div>

                    <div className="transaction-field">
                        <label htmlFor="card-name" className="transaction-field-label">
                            Nome do cartão<span className="transaction-field-required" aria-hidden="true">*</span>
                        </label>
                        <InputText
                            id="card-name"
                            value={name}
                            onChange={e => setName(e.target.value)}
                            placeholder="Ex.: Nubank Principal, Itaú Black"
                            maxLength={255}
                            disabled={saving}
                            autoFocus
                            required
                        />
                    </div>

                    <div className="transaction-form-row">
                        <div className="transaction-field">
                            <label htmlFor="card-bank" className="transaction-field-label">
                                Banco<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <Dropdown
                                inputId="card-bank"
                                value={bank}
                                onChange={e => setBank(e.value)}
                                options={BANCOS}
                                optionLabel="label"
                                optionValue="value"
                                disabled={saving}
                            />
                        </div>

                        <div className="transaction-field">
                            <label htmlFor="card-payment-day" className="transaction-field-label">
                                Dia do vencimento<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <InputNumber
                                inputId="card-payment-day"
                                value={paymentDay}
                                onValueChange={e => setPaymentDay(e.value ?? null)}
                                min={1}
                                max={31}
                                useGrouping={false}
                                disabled={saving}
                                placeholder="1 a 31"
                            />
                        </div>
                    </div>

                    <div className="transaction-field">
                        <label htmlFor="card-limit" className="transaction-field-label">
                            Limite total<span className="transaction-field-required" aria-hidden="true">*</span>
                        </label>
                        <InputNumber
                            inputId="card-limit"
                            value={creditLimit}
                            onValueChange={e => setCreditLimit(e.value ?? null)}
                            mode="currency"
                            currency="BRL"
                            locale="pt-BR"
                            min={0.01}
                            disabled={saving}
                            placeholder="R$ 0,00"
                        />
                        <small className="cc-field-hint">
                            Fechamento automático: 7 dias antes do dia de vencimento.
                        </small>
                    </div>

                    {isEditing && card && (
                        <div className="cc-editor-summary">
                            <div>
                                <span>Limite utilizado</span>
                                <strong>{formatCurrency(card.usedLimit)}</strong>
                            </div>
                            <div>
                                <span>Limite disponível</span>
                                <strong>
                                    {card.availableLimit === null
                                        ? 'Não configurado'
                                        : formatCurrency(card.availableLimit)}
                                </strong>
                            </div>
                        </div>
                    )}

                    {displayedError && <p role="alert" className="resumo-error">{displayedError}</p>}
                </div>

                <div className="transaction-editor-actions">
                    <Button
                        label="Cancelar"
                        type="button"
                        outlined
                        severity="secondary"
                        disabled={saving}
                        onClick={onHide}
                    />
                    <Button
                        label={isEditing ? 'Salvar alterações' : 'Cadastrar cartão'}
                        type="submit"
                        icon="pi pi-check"
                        loading={saving}
                        disabled={saving}
                    />
                </div>
            </form>
        </Sidebar>
    );
};

export default CartaoCreditoDialog;
