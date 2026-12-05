import React, { useEffect, useMemo, useState } from 'react';
import { Sidebar } from 'primereact/sidebar';
import { InputText } from 'primereact/inputtext';
import { InputTextarea } from 'primereact/inputtextarea';
import { InputNumber } from 'primereact/inputnumber';
import { Dropdown } from 'primereact/dropdown';
import { Calendar } from 'primereact/calendar';
import { Button } from 'primereact/button';
import {
    CartaoCredito,
    GastoCartaoCreditoPayload,
    StatusTransacao,
} from '../domain/CartaoCredito';
import { Transacao } from '../domain/Transacao';
import { TransacaoRecorrentePayload } from '../domain/TransacaoRecorrente';

type ExpenseMode = 'SINGLE_OR_INSTALLMENT' | 'RECURRING';

interface GastoCartaoDialogProps {
    visible: boolean;
    card: CartaoCredito | null;
    cards?: CartaoCredito[];
    walletUuid: string;
    editingTransaction: Transacao | null;
    defaultResponsiblePerson?: string;
    competenceYear: number;
    competenceMonth: number;
    saving: boolean;
    apiError: string | null;
    onHide: () => void;
    onCreateExpense: (creditCardUuid: string, payload: GastoCartaoCreditoPayload) => Promise<boolean>;
    onCreateRecurring: (payload: TransacaoRecorrentePayload) => Promise<boolean>;
    onUpdateTransaction: (uuid: string, payload: Partial<Transacao>) => Promise<boolean>;
}



const MONTH_NAMES_PT = [
    'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
    'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
];

const formatCurrency = (value: number) => {
    const safe = Number.isFinite(value) ? value : 0;
    return safe.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
};

const toIsoDate = (date: Date): string => {
    const year = date.getFullYear();
    const month = String(date.getMonth() + 1).padStart(2, '0');
    const day = String(date.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
};

const parseLocalDate = (value?: string): Date => {
    if (!value) return new Date();
    const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value);
    if (match) {
        return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
    }
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? new Date() : parsed;
};

function computePaymentDate(year: number, monthIndex: number, paymentDay: number): Date {
    const lastDay = new Date(year, monthIndex + 1, 0).getDate();
    return new Date(year, monthIndex, Math.min(paymentDay, lastDay));
}

function computeClosingDate(year: number, monthIndex: number, paymentDay: number, closingDays: number): Date {
    const paymentDate = computePaymentDate(year, monthIndex, paymentDay);
    return new Date(paymentDate.getFullYear(), paymentDate.getMonth(), paymentDate.getDate() - closingDays);
}

export function computeInvoiceCompetence(purchaseDate: Date, card: CartaoCredito): {
    year: number;
    month: number;
    paymentDate: Date;
    closingDate: Date;
} {
    const closingDays = card.closingDaysBeforePayment || 7;
    let year = purchaseDate.getFullYear();
    let monthIndex = purchaseDate.getMonth();
    const normalizedPurchase = new Date(purchaseDate.getFullYear(), purchaseDate.getMonth(), purchaseDate.getDate());

    while (normalizedPurchase > computeClosingDate(year, monthIndex, card.paymentDay, closingDays)) {
        monthIndex += 1;
        if (monthIndex > 11) {
            monthIndex = 0;
            year += 1;
        }
    }

    return {
        year,
        month: monthIndex + 1,
        paymentDate: computePaymentDate(year, monthIndex, card.paymentDay),
        closingDate: computeClosingDate(year, monthIndex, card.paymentDay, closingDays),
    };
}

const GastoCartaoDialog: React.FC<GastoCartaoDialogProps> = ({
    visible,
    card,
    cards = [],
    walletUuid,
    editingTransaction,
    defaultResponsiblePerson = '',
    competenceYear,
    competenceMonth,
    saving,
    apiError,
    onHide,
    onCreateExpense,
    onCreateRecurring,
    onUpdateTransaction,
}) => {
    const isEditing = Boolean(editingTransaction);
    const minInstallments = editingTransaction?.installmentNumber || 1;
    const [selectedCardUuid, setSelectedCardUuid] = useState<string>(card?.uuid || '');
    const [mode, setMode] = useState<ExpenseMode>('SINGLE_OR_INSTALLMENT');
    const [date, setDate] = useState<Date>(new Date());
    const [dayOfMonth, setDayOfMonth] = useState<number | null>(5);
    const [amount, setAmount] = useState<number | null>(null);
    const [installments, setInstallments] = useState<number | null>(1);
    const [responsiblePerson, setResponsiblePerson] = useState('');
    const [status, setStatus] = useState<StatusTransacao>('PAID');
    const [description, setDescription] = useState('');
    const [formError, setFormError] = useState<string | null>(null);

    const availableCards = useMemo(
        () => (cards.length > 0 ? cards : card ? [card] : []),
        [cards, card]
    );

    const activeCard = useMemo(
        () => availableCards.find(item => item.uuid === selectedCardUuid) || card,
        [availableCards, selectedCardUuid, card]
    );

    useEffect(() => {
        if (!visible) return;
        setFormError(null);
        setSelectedCardUuid(editingTransaction?.creditCardUuid || card?.uuid || availableCards[0]?.uuid || '');
        if (editingTransaction) {
            setMode('SINGLE_OR_INSTALLMENT');
            setDate(parseLocalDate(editingTransaction.date));
            setAmount(Number(editingTransaction.amount) || null);
            setInstallments(editingTransaction.installments || 1);
            setResponsiblePerson(editingTransaction.responsiblePerson || '');
            setStatus('PAID');
            setDescription(editingTransaction.description || '');
        } else {
            const now = new Date();
            const isCurrentCompetence =
                now.getFullYear() === competenceYear && now.getMonth() + 1 === competenceMonth;
            const defaultDate = isCurrentCompetence
                ? now
                : new Date(competenceYear, competenceMonth - 1, 1);
            setMode('SINGLE_OR_INSTALLMENT');
            setDate(defaultDate);
            setDayOfMonth(Math.min(defaultDate.getDate(), 28));
            setAmount(null);
            setInstallments(1);
            setResponsiblePerson(defaultResponsiblePerson);
            setStatus('PAID');
            setDescription('');
        }
    }, [visible, editingTransaction, card, availableCards, defaultResponsiblePerson, competenceYear, competenceMonth]);

    const invoicePreview = useMemo(() => {
        if (!activeCard || mode !== 'SINGLE_OR_INSTALLMENT' || isEditing) return null;
        return computeInvoiceCompetence(date, activeCard);
    }, [activeCard, date, mode, isEditing]);

    const isDifferentCompetence = Boolean(
        invoicePreview &&
        (invoicePreview.year !== competenceYear || invoicePreview.month !== competenceMonth)
    );

    const installmentPreviewValue = useMemo(() => {
        if (isEditing || !amount || !installments || installments <= 1) return null;
        return amount / installments;
    }, [amount, installments, isEditing]);

    const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (!activeCard) return;

        const trimmedDesc = description.trim();
        const trimmedResponsible = responsiblePerson.trim();

        if (!trimmedDesc) {
            setFormError('Informe a descrição do gasto.');
            return;
        }
        if (!trimmedResponsible) {
            setFormError('Informe o responsável pelo gasto.');
            return;
        }
        if (amount === null || amount <= 0) {
            setFormError('Informe um valor maior que zero.');
            return;
        }

        setFormError(null);

        const totalInstallments = installments;
        if (mode === 'SINGLE_OR_INSTALLMENT' &&
            (totalInstallments === null || !Number.isInteger(totalInstallments) ||
                totalInstallments < minInstallments || totalInstallments > 120)) {
            setFormError(`O número de parcelas deve estar entre ${minInstallments} e 120.`);
            return;
        }

        if (isEditing && editingTransaction) {
            const payload: Partial<Transacao> = {
                date: toIsoDate(date),
                description: trimmedDesc,
                amount: Number(amount.toFixed(2)),
                installments: totalInstallments ?? 1,
                income: false,
                bank: activeCard.bank,
                paymentMethod: 'CARD',
                transactionType: 'CREDIT',
                status,
                responsiblePerson: trimmedResponsible,
                month: editingTransaction.month ? { uuid: editingTransaction.month.uuid } : undefined,
                creditCardUuid: activeCard.uuid,
            };
            const ok = await onUpdateTransaction(editingTransaction.uuid, payload);
            if (ok) onHide();
            return;
        }

        if (mode === 'RECURRING') {
            if (dayOfMonth === null || dayOfMonth < 1 || dayOfMonth > 31) {
                setFormError('Informe um dia do mês entre 1 e 31.');
                return;
            }
            const recurringPayload: TransacaoRecorrentePayload = {
                wallet: { uuid: walletUuid },
                description: trimmedDesc,
                amount: Number(amount.toFixed(2)),
                category: 'NON_NEGOTIABLE_LUXURY',
                dayOfMonth: Math.trunc(dayOfMonth),
                bank: activeCard.bank,
                paymentMethod: 'CARD',
                transactionType: 'CREDIT',
                responsiblePerson: trimmedResponsible,
                creditCardUuid: activeCard.uuid,
            };
            const ok = await onCreateRecurring(recurringPayload);
            if (ok) onHide();
            return;
        }

        const expensePayload: GastoCartaoCreditoPayload = {
            date: toIsoDate(date),
            description: trimmedDesc,
            amount: Number(amount.toFixed(2)),
            installments: totalInstallments ?? 1,
            responsiblePerson: trimmedResponsible,
            status,
        };
        const ok = await onCreateExpense(activeCard.uuid, expensePayload);
        if (ok) onHide();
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
            header={<h2 id="cc-expense-editor-title">{isEditing ? 'Editar gasto no cartão' : 'Novo gasto no cartão'}</h2>}
            aria-labelledby="cc-expense-editor-title"
            ariaCloseLabel="Fechar painel"
            onHide={() => { if (!saving) onHide(); }}
        >
            <form className="transaction-editor-form" onSubmit={handleSubmit} aria-busy={saving}>
                <div className="transaction-editor-fields">
                    <div className="transaction-editor-intro">
                        <span className="resumo-card-icon resumo-card-icon--danger">
                            <i className="pi pi-credit-card" aria-hidden="true" />
                        </span>
                        <p>
                            {activeCard
                                ? `Cartão: ${activeCard.name} (${activeCard.bank}).`
                                : 'Selecione um cartão de crédito.'}
                        </p>
                    </div>

                    {availableCards.length > 1 && (
                        <div className="transaction-field">
                            <label htmlFor="cc-expense-card" className="transaction-field-label">
                                Cartão de crédito<span className="transaction-field-required" aria-hidden="true">*</span>
                            </label>
                            <Dropdown
                                inputId="cc-expense-card"
                                value={activeCard?.uuid || ''}
                                onChange={e => setSelectedCardUuid(e.value)}
                                options={availableCards.map(c => ({
                                    label: `${c.name} (${c.bank})`,
                                    value: c.uuid,
                                }))}
                                optionLabel="label"
                                optionValue="value"
                                disabled={saving}
                            />
                        </div>
                    )}

                    {!isEditing && (
                        <div className="cc-mode-switcher" role="group" aria-label="Tipo de lançamento">
                            <button
                                type="button"
                                className={`cc-mode-btn${mode === 'SINGLE_OR_INSTALLMENT' ? ' cc-mode-btn--active' : ''}`}
                                onClick={() => setMode('SINGLE_OR_INSTALLMENT')}
                                disabled={saving}
                            >
                                <i className="pi pi-shopping-bag" aria-hidden="true" />
                                <span>À vista ou parcelado</span>
                            </button>
                            <button
                                type="button"
                                className={`cc-mode-btn${mode === 'RECURRING' ? ' cc-mode-btn--active' : ''}`}
                                onClick={() => setMode('RECURRING')}
                                disabled={saving}
                            >
                                <i className="pi pi-sync" aria-hidden="true" />
                                <span>Gasto recorrente</span>
                            </button>
                        </div>
                    )}

                    {isEditing && editingTransaction?.recurringTransactionUuid && (
                        <div className="cc-info-banner">
                            <i className="pi pi-sync" aria-hidden="true" />
                            <span>
                                Ocorrência de gasto recorrente. Alterações aqui afetam somente este mês.
                            </span>
                        </div>
                    )}

                    {isEditing && (editingTransaction?.installments ?? 1) > 1 && (
                        <div className="cc-info-banner">
                            <i className="pi pi-clone" aria-hidden="true" />
                            <span>
                                Parcela {editingTransaction?.installmentNumber ?? 1}/{editingTransaction?.installments}.
                                Alterações afetam apenas esta parcela.
                            </span>
                        </div>
                    )}

                    {mode === 'SINGLE_OR_INSTALLMENT' ? (
                        <>
                            <div className="transaction-form-row">
                                <div className="transaction-field">
                                    <label htmlFor="cc-expense-date" className="transaction-field-label">
                                        Data da compra<span className="transaction-field-required" aria-hidden="true">*</span>
                                    </label>
                                    <Calendar
                                        inputId="cc-expense-date"
                                        value={date}
                                        dateFormat="dd/mm/yy"
                                        showIcon
                                        disabled={saving}
                                        onChange={e => {
                                            if (e.value instanceof Date) setDate(e.value);
                                        }}
                                    />
                                </div>

                                <div className="transaction-field">
                                    <label htmlFor="cc-expense-amount" className="transaction-field-label">
                                        {!isEditing && (installments ?? 1) > 1 ? 'Valor total' : 'Valor'}
                                        <span className="transaction-field-required" aria-hidden="true">*</span>
                                    </label>
                                    <InputNumber
                                        inputId="cc-expense-amount"
                                        value={amount}
                                        onValueChange={e => setAmount(e.value ?? null)}
                                        mode="currency"
                                        currency="BRL"
                                        locale="pt-BR"
                                        min={0.01}
                                        disabled={saving}
                                        placeholder="R$ 0,00"
                                    />
                                </div>
                            </div>

                            <div className="transaction-form-row">
                                <div className="transaction-field">
                                    <label htmlFor="cc-expense-installments" className="transaction-field-label">
                                        Parcelas
                                    </label>
                                    <InputNumber
                                        inputId="cc-expense-installments"
                                        value={installments}
                                        onValueChange={e => setInstallments(e.value ?? null)}
                                        min={minInstallments}
                                        max={120}
                                        maxFractionDigits={0}
                                        useGrouping={false}
                                        disabled={saving || Boolean(editingTransaction?.recurringTransactionUuid)}
                                        aria-describedby="cc-expense-installments-hint"
                                    />
                                    <small id="cc-expense-installments-hint" className="cc-field-hint">
                                        {editingTransaction?.recurringTransactionUuid
                                            ? 'Gastos recorrentes têm uma parcela por lançamento.'
                                            : isEditing
                                                ? 'Alterações afetam apenas este lançamento.'
                                                : 'Use 1 para compra em uma única parcela.'}
                                    </small>
                                    {installmentPreviewValue !== null && (
                                        <small className="cc-field-hint">
                                            {installments}x de aprox. {formatCurrency(installmentPreviewValue)}
                                        </small>
                                    )}
                                </div>

                                <div className="transaction-field">
                                    <label htmlFor="cc-expense-status" className="transaction-field-label">
                                        Status
                                    </label>
                                    <Dropdown
                                        inputId="cc-expense-status"
                                        value={'PAID'}
                                        onChange={e => setStatus(e.value)}
                                        options={[{ label: 'Paga com crédito', value: 'PAID' }]}
                                        optionLabel="label"
                                        optionValue="value"
                                        disabled
                                    />
                                </div>
                            </div>

                            {invoicePreview && (
                                <div className={`cc-info-banner${isDifferentCompetence ? ' cc-info-banner--warning' : ''}`}>
                                    <i className="pi pi-calendar" aria-hidden="true" />
                                    <span>
                                        {(installments ?? 1) > 1 ? '1ª parcela entra' : 'Entra'} na fatura de{' '}
                                        <strong>
                                            {MONTH_NAMES_PT[invoicePreview.month - 1]}/{invoicePreview.year}
                                        </strong>{' '}
                                        (vencimento {invoicePreview.paymentDate.toLocaleDateString('pt-BR')}).
                                        {isDifferentCompetence && ' Não comporá o total da competência exibida atualmente.'}
                                    </span>
                                </div>
                            )}
                        </>
                    ) : (
                        <>
                            <div className="transaction-form-row">
                                <div className="transaction-field">
                                    <label htmlFor="cc-recurring-day" className="transaction-field-label">
                                        Dia do mês<span className="transaction-field-required" aria-hidden="true">*</span>
                                    </label>
                                    <InputNumber
                                        inputId="cc-recurring-day"
                                        value={dayOfMonth}
                                        onValueChange={e => setDayOfMonth(e.value ?? null)}
                                        min={1}
                                        max={31}
                                        useGrouping={false}
                                        disabled={saving}
                                    />
                                </div>

                                <div className="transaction-field">
                                    <label htmlFor="cc-recurring-amount" className="transaction-field-label">
                                        Valor mensal<span className="transaction-field-required" aria-hidden="true">*</span>
                                    </label>
                                    <InputNumber
                                        inputId="cc-recurring-amount"
                                        value={amount}
                                        onValueChange={e => setAmount(e.value ?? null)}
                                        mode="currency"
                                        currency="BRL"
                                        locale="pt-BR"
                                        min={0.01}
                                        disabled={saving}
                                        placeholder="R$ 0,00"
                                    />
                                </div>
                            </div>

                            <div className="cc-info-banner">
                                <i className="pi pi-sync" aria-hidden="true" />
                                <span>
                                    Será cadastrado como gasto recorrente no cartão e replicado nos meses ativos.
                                    Alterar o status em um mês não altera os demais meses.
                                </span>
                            </div>
                        </>
                    )}

                    <div className="transaction-field">
                        <label htmlFor="cc-expense-responsible" className="transaction-field-label">
                            Responsável<span className="transaction-field-required" aria-hidden="true">*</span>
                        </label>
                        <InputText
                            id="cc-expense-responsible"
                            value={responsiblePerson}
                            onChange={e => setResponsiblePerson(e.target.value)}
                            placeholder="Ex.: Wilson, Gabrielle"
                            maxLength={255}
                            disabled={saving}
                            required
                        />
                    </div>

                    <div className="transaction-field">
                        <label htmlFor="cc-expense-description" className="transaction-field-label">
                            Descrição<span className="transaction-field-required" aria-hidden="true">*</span>
                        </label>
                        <InputTextarea
                            id="cc-expense-description"
                            value={description}
                            onChange={e => setDescription(e.target.value)}
                            placeholder="Ex.: Streaming, Supermercado, Notebook"
                            autoResize
                            rows={3}
                            maxLength={255}
                            disabled={saving}
                            required
                        />
                    </div>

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
                        label={
                            isEditing
                                ? 'Salvar alterações'
                                : mode === 'RECURRING'
                                    ? 'Cadastrar recorrente'
                                    : 'Salvar gasto'
                        }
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

export default GastoCartaoDialog;
