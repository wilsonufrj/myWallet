import React, { useEffect, useMemo, useState } from 'react';
import { Sidebar } from 'primereact/sidebar';
import { Dropdown } from 'primereact/dropdown';
import { Button } from 'primereact/button';
import { Tag } from 'primereact/tag';
import {
    AssociarGastosCartaoPayload,
    BancoCartao,
    CartaoCredito,
    GastosSemCartao,
} from '../domain/CartaoCredito';

interface AssociarGastosCartaoDialogProps {
    visible: boolean;
    cards: CartaoCredito[];
    defaultCardUuid: string;
    unassigned: GastosSemCartao;
    saving: boolean;
    apiError: string | null;
    onHide: () => void;
    onAssign: (creditCardUuid: string, payload: AssociarGastosCartaoPayload) => Promise<boolean>;
}

const BANK_LABELS: Record<BancoCartao, string> = {
    NUBANK: 'Nubank',
    ITAU: 'Itaú',
    PICPAY: 'PicPay',
};

const formatCurrency = (value: number) => {
    const safe = Number.isFinite(value) ? value : 0;
    return safe.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
};

const formatDate = (value?: string) => {
    if (!value) return '—';
    const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value);
    if (match) return `${match[3]}/${match[2]}/${match[1]}`;
    return value;
};

const AssociarGastosCartaoDialog: React.FC<AssociarGastosCartaoDialogProps> = ({
    visible,
    cards,
    defaultCardUuid,
    unassigned,
    saving,
    apiError,
    onHide,
    onAssign,
}) => {
    const [targetCardUuid, setTargetCardUuid] = useState(defaultCardUuid);
    const [selectedTxUuids, setSelectedTxUuids] = useState<string[]>([]);
    const [selectedRecurringUuids, setSelectedRecurringUuids] = useState<string[]>([]);
    const [formError, setFormError] = useState<string | null>(null);

    useEffect(() => {
        if (!visible) return;
        setTargetCardUuid(defaultCardUuid || cards[0]?.uuid || '');
        setSelectedTxUuids([]);
        setSelectedRecurringUuids([]);
        setFormError(null);
    }, [visible, defaultCardUuid, cards]);

    const cardOptions = useMemo(
        () =>
            cards.map(card => ({
                label: `${card.name} (${BANK_LABELS[card.bank] || card.bank})`,
                value: card.uuid,
            })),
        [cards]
    );

    const toggleTx = (uuid: string) => {
        setSelectedTxUuids(prev =>
            prev.includes(uuid) ? prev.filter(id => id !== uuid) : [...prev, uuid]
        );
    };

    const toggleRecurring = (uuid: string) => {
        setSelectedRecurringUuids(prev =>
            prev.includes(uuid) ? prev.filter(id => id !== uuid) : [...prev, uuid]
        );
    };

    const totalSelected = selectedTxUuids.length + selectedRecurringUuids.length;
    const totalAvailable = unassigned.transactions.length + unassigned.recurringTransactions.length;

    const handleSubmit = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (!targetCardUuid) {
            setFormError('Selecione um cartão de crédito.');
            return;
        }
        if (totalSelected === 0) {
            setFormError('Selecione ao menos um gasto no crédito ou recorrente para associar.');
            return;
        }
        setFormError(null);
        const ok = await onAssign(targetCardUuid, {
            transactionUuids: selectedTxUuids,
            recurringTransactionUuids: selectedRecurringUuids,
        });
        if (ok) {
            onHide();
        }
    };

    const displayedError = formError || apiError;

    return (
        <Sidebar
            visible={visible}
            position="right"
            className="transaction-editor cc-assign-sidebar"
            blockScroll
            dismissable={!saving}
            closeOnEscape={!saving}
            showCloseIcon={!saving}
            header={<h2 id="cc-assign-title">Associar gastos existentes ao cartão</h2>}
            aria-labelledby="cc-assign-title"
            ariaCloseLabel="Fechar painel"
            onHide={() => { if (!saving) onHide(); }}
        >
            <form className="transaction-editor-form" onSubmit={handleSubmit} aria-busy={saving}>
                <div className="transaction-editor-fields">
                    <div className="transaction-editor-intro">
                        <span className="resumo-card-icon">
                            <i className="pi pi-link" aria-hidden="true" />
                        </span>
                        <p>
                            Vincule gastos no crédito (recorrentes ou avulsos) já cadastrados na carteira a um cartão existente.
                            O banco e o método de pagamento serão alinhados automaticamente ao cartão escolhido.
                        </p>
                    </div>

                    <div className="transaction-field">
                        <label htmlFor="cc-assign-card" className="transaction-field-label">
                            Cartão de destino<span className="transaction-field-required" aria-hidden="true">*</span>
                        </label>
                        <Dropdown
                            inputId="cc-assign-card"
                            value={targetCardUuid}
                            onChange={e => setTargetCardUuid(e.value)}
                            options={cardOptions}
                            optionLabel="label"
                            optionValue="value"
                            disabled={saving}
                        />
                    </div>

                    {totalAvailable === 0 ? (
                        <div className="cc-info-banner">
                            <i className="pi pi-check-circle" aria-hidden="true" />
                            <span>
                                Todos os gastos no crédito (recorrentes e avulsos) desta carteira já estão associados a um cartão.
                            </span>
                        </div>
                    ) : (
                        <>
                            {unassigned.recurringTransactions.length > 0 && (
                                <div className="cc-assign-group">
                                    <div className="cc-assign-group-header">
                                        <h3>Gastos recorrentes no crédito ({unassigned.recurringTransactions.length})</h3>
                                        <button
                                            type="button"
                                            className="cc-link-btn"
                                            disabled={saving}
                                            onClick={() =>
                                                setSelectedRecurringUuids(
                                                    selectedRecurringUuids.length === unassigned.recurringTransactions.length
                                                        ? []
                                                        : unassigned.recurringTransactions.map(r => r.uuid)
                                                )
                                            }
                                        >
                                            {selectedRecurringUuids.length === unassigned.recurringTransactions.length
                                                ? 'Desmarcar todos'
                                                : 'Selecionar todos'}
                                        </button>
                                    </div>
                                    <ul className="cc-assign-list" aria-label="Gastos recorrentes no crédito sem cartão">
                                        {unassigned.recurringTransactions.map(item => {
                                            const checked = selectedRecurringUuids.includes(item.uuid);
                                            return (
                                                <li key={item.uuid} className={`cc-assign-item${checked ? ' cc-assign-item--checked' : ''}`}>
                                                    <label className="cc-assign-label">
                                                        <input
                                                            type="checkbox"
                                                            checked={checked}
                                                            disabled={saving}
                                                            onChange={() => toggleRecurring(item.uuid)}
                                                        />
                                                        <div className="cc-assign-info">
                                                            <span className="cc-assign-desc">
                                                                {item.description}
                                                                <span className="resumo-recurring-tag">
                                                                    <i className="pi pi-sync" aria-hidden="true" /> Todo dia {item.dayOfMonth}
                                                                </span>
                                                            </span>
                                                            <span className="cc-assign-meta">
                                                                {item.responsiblePerson} · {formatCurrency(Number(item.amount))}
                                                            </span>
                                                        </div>
                                                    </label>
                                                </li>
                                            );
                                        })}
                                    </ul>
                                </div>
                            )}

                            {unassigned.transactions.length > 0 && (
                                <div className="cc-assign-group">
                                    <div className="cc-assign-group-header">
                                        <h3>Gastos no crédito avulsos ({unassigned.transactions.length})</h3>
                                        <button
                                            type="button"
                                            className="cc-link-btn"
                                            disabled={saving}
                                            onClick={() =>
                                                setSelectedTxUuids(
                                                    selectedTxUuids.length === unassigned.transactions.length
                                                        ? []
                                                        : unassigned.transactions.map(t => t.uuid)
                                                )
                                            }
                                        >
                                            {selectedTxUuids.length === unassigned.transactions.length
                                                ? 'Desmarcar todos'
                                                : 'Selecionar todos'}
                                        </button>
                                    </div>
                                    <ul className="cc-assign-list" aria-label="Gastos no crédito sem cartão">
                                        {unassigned.transactions.map(item => {
                                            const checked = selectedTxUuids.includes(item.uuid);
                                            return (
                                                <li key={item.uuid} className={`cc-assign-item${checked ? ' cc-assign-item--checked' : ''}`}>
                                                    <label className="cc-assign-label">
                                                        <input
                                                            type="checkbox"
                                                            checked={checked}
                                                            disabled={saving}
                                                            onChange={() => toggleTx(item.uuid)}
                                                        />
                                                        <div className="cc-assign-info">
                                                            <span className="cc-assign-desc">
                                                                {item.description}
                                                                <Tag
                                                                    value={item.status === 'PAID' ? 'Pago' : 'Não Pago'}
                                                                    severity={item.status === 'PAID' ? 'success' : 'danger'}
                                                                    rounded
                                                                />
                                                            </span>
                                                            <span className="cc-assign-meta">
                                                                {formatDate(item.date)} · {item.responsiblePerson} · {formatCurrency(Number(item.amount))}
                                                            </span>
                                                        </div>
                                                    </label>
                                                </li>
                                            );
                                        })}
                                    </ul>
                                </div>
                            )}
                        </>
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
                        label={totalSelected > 0 ? `Associar (${totalSelected})` : 'Associar ao cartão'}
                        type="submit"
                        icon="pi pi-link"
                        loading={saving}
                        disabled={saving || totalSelected === 0}
                    />
                </div>
            </form>
        </Sidebar>
    );
};

export default AssociarGastosCartaoDialog;
