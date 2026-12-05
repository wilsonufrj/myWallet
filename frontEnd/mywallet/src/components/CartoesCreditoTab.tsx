import React, { useCallback, useEffect, useMemo, useState } from 'react';
import { Button } from 'primereact/button';
import { Column } from 'primereact/column';
import { ColumnGroup } from 'primereact/columngroup';
import { DataTable } from 'primereact/datatable';
import { Dialog } from 'primereact/dialog';
import { Dropdown } from 'primereact/dropdown';
import { InputText } from 'primereact/inputtext';
import { Row } from 'primereact/row';
import { useAppDispatch, useAppSelector } from '../redux/hooks';
import {
    AssociarGastosCartaoPayload,
    BancoCartao,
    CartaoCredito,
    CartaoCreditoPayload,
    GastoCartaoCreditoPayload,
} from '../domain/CartaoCredito';
import { Transacao } from '../domain/Transacao';
import { TransacaoRecorrentePayload } from '../domain/TransacaoRecorrente';
import {
    associarGastosAoCartao,
    atualizarGastoCartao,
    criarCartao,
    criarGastoCartao,
    criarGastoRecorrenteCartao,
    deletarCartao,
    deletarGastoCartao,
    deletarGrupoParcelas,
    editarCartao,
    fetchCartoes,
    fetchFaturaCartao,
    fetchGastosSemCartao,
    limparErroCartoes,
    limparFaturaAtual,
} from '../pages/Cartoes/cartoesSlice';
import CloneTransactionsButton from './CloneTransactionsButton';
import AssociarGastosCartaoDialog from './AssociarGastosCartaoDialog';
import CartaoCreditoDialog from './CartaoCreditoDialog';
import GastoCartaoDialog, { computeInvoiceCompetence } from './GastoCartaoDialog';
import ConfirmDeleteDialog from './ConfirmDeleteDialog';
import InvoicePaymentButton from './InvoicePaymentButton';
import './cartoesCredito.css';

interface CartoesCreditoTabProps {
    walletUuid: string;
    refreshVersion?: number;
    competenceYear?: number;
    competenceMonth?: number;
    onTransactionsChanged?: () => void;
}

const BANK_LABELS: Record<BancoCartao, string> = {
    NUBANK: 'Nubank',
    ITAU: 'Itaú',
    PICPAY: 'PicPay',
};

const MONTH_NAMES_PT = [
    'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
    'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
];

const formatCurrency = (value: number | null | undefined) => {
    const safe = typeof value === 'number' && Number.isFinite(value) ? value : 0;
    return safe.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
};

const formatDate = (value?: string) => {
    if (!value) return '—';
    const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value);
    if (match) {
        return `${match[3]}/${match[2]}/${match[1]}`;
    }
    const parsed = new Date(value);
    if (Number.isNaN(parsed.getTime())) return '—';
    return parsed.toLocaleDateString('pt-BR', {
        day: '2-digit',
        month: '2-digit',
        year: 'numeric',
    });
};

const parseIsoLocalDate = (value?: string): Date => {
    if (!value) return new Date();
    const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value);
    if (match) {
        return new Date(Number(match[1]), Number(match[2]) - 1, Number(match[3]));
    }
    const parsed = new Date(value);
    return Number.isNaN(parsed.getTime()) ? new Date() : parsed;
};

const formatCompetenceLabel = (year: number, month: number) =>
    `${MONTH_NAMES_PT[Math.max(0, Math.min(11, month - 1))]} de ${year}`;

const shiftYearMonth = (year: number, month: number, delta: number): { year: number; month: number } => {
    const shifted = new Date(year, month - 1 + delta, 1);
    return { year: shifted.getFullYear(), month: shifted.getMonth() + 1 };
};

const CartoesCreditoTab: React.FC<CartoesCreditoTabProps> = ({
    walletUuid,
    refreshVersion,
    competenceYear,
    competenceMonth,
    onTransactionsChanged,
}) => {
    const dispatch = useAppDispatch();
    const { cartoes, faturaAtual, gastosSemCartao, loading, invoiceLoading, saving, error } = useAppSelector(
        state => state.cartoes
    );
    const user = useAppSelector(state => state.auth.user);

    const now = useMemo(() => new Date(), []);
    const defaultYear = competenceYear ?? now.getFullYear();
    const defaultMonth = competenceMonth ?? (now.getMonth() + 1);

    const [viewedPeriod, setViewedPeriod] = useState<{ year: number; month: number }>({
        year: defaultYear,
        month: defaultMonth,
    });
    const [notice, setNotice] = useState<string | null>(null);

    useEffect(() => {
        setViewedPeriod({ year: defaultYear, month: defaultMonth });
        setNotice(null);
    }, [defaultYear, defaultMonth]);

    const activeYear = viewedPeriod.year;
    const activeMonth = viewedPeriod.month;
    const isDefaultCompetence = activeYear === defaultYear && activeMonth === defaultMonth;
    const competenceLabel = formatCompetenceLabel(activeYear, activeMonth);

    const [selectedCardUuid, setSelectedCardUuid] = useState<string>('');
    const [searchTerm, setSearchTerm] = useState('');

    // Card CRUD dialog states
    const [cardDialogVisible, setCardDialogVisible] = useState(false);
    const [editingCard, setEditingCard] = useState<CartaoCredito | null>(null);
    const [cardToDelete, setCardToDelete] = useState<CartaoCredito | null>(null);

    // Expense CRUD & assignment dialog states
    const [expenseDialogVisible, setExpenseDialogVisible] = useState(false);
    const [assignDialogVisible, setAssignDialogVisible] = useState(false);
    const [editingExpense, setEditingExpense] = useState<Transacao | null>(null);
    const [expenseToDelete, setExpenseToDelete] = useState<Transacao | null>(null);

    useEffect(() => {
        if (!walletUuid) return;
        dispatch(fetchCartoes(walletUuid));
        dispatch(fetchGastosSemCartao(walletUuid));
    }, [dispatch, walletUuid]);

    useEffect(() => {
        if (cartoes.length === 0) {
            setSelectedCardUuid('');
            dispatch(limparFaturaAtual());
            return;
        }
        if (!selectedCardUuid || !cartoes.some(card => card.uuid === selectedCardUuid)) {
            setSelectedCardUuid(cartoes[0].uuid);
        }
    }, [cartoes, selectedCardUuid, dispatch]);

    const selectedCard = useMemo(
        () => cartoes.find(card => card.uuid === selectedCardUuid) || null,
        [cartoes, selectedCardUuid]
    );

    const reloadInvoiceAndCards = useCallback(
        async (cardUuid: string, targetYear = activeYear, targetMonth = activeMonth) => {
            await Promise.all([
                dispatch(fetchCartoes(walletUuid)),
                dispatch(fetchFaturaCartao({ creditCardUuid: cardUuid, year: targetYear, month: targetMonth })),
                dispatch(fetchGastosSemCartao(walletUuid)),
            ]);
            onTransactionsChanged?.();
        },
        [dispatch, walletUuid, activeYear, activeMonth, onTransactionsChanged]
    );

    useEffect(() => {
        if (!selectedCardUuid) return;
        dispatch(
            fetchFaturaCartao({
                creditCardUuid: selectedCardUuid,
                year: activeYear,
                month: activeMonth,
            })
        );
    }, [dispatch, selectedCardUuid, activeYear, activeMonth, refreshVersion]);

    const invoiceTransactions = useMemo(
        () => (faturaAtual && faturaAtual.creditCardUuid === selectedCardUuid ? faturaAtual.transactions || [] : []),
        [faturaAtual, selectedCardUuid]
    );

    const filteredTransactions = useMemo(() => {
        const term = searchTerm.trim().toLowerCase();
        if (!term) return invoiceTransactions;
        return invoiceTransactions.filter(item =>
            (item.description || '').toLowerCase().includes(term) ||
            (item.responsiblePerson || '').toLowerCase().includes(term)
        );
    }, [invoiceTransactions, searchTerm]);

    const totalMes = useMemo(() => {
        if (faturaAtual && faturaAtual.creditCardUuid === selectedCardUuid && typeof faturaAtual.total === 'number') {
            return faturaAtual.total;
        }
        return invoiceTransactions.reduce((sum, item) => sum + (Number(item.amount) || 0), 0);
    }, [faturaAtual, selectedCardUuid, invoiceTransactions]);

    const totalPago = faturaAtual?.creditCardUuid === selectedCardUuid ? faturaAtual.paidTotal || 0 : 0;
    const totalPendente = faturaAtual?.creditCardUuid === selectedCardUuid ? faturaAtual.unpaidTotal || 0 : 0;


    // Card CRUD handlers
    const openCreateCard = () => {
        dispatch(limparErroCartoes());
        setEditingCard(null);
        setCardDialogVisible(true);
    };

    const openEditCard = (card: CartaoCredito) => {
        dispatch(limparErroCartoes());
        setEditingCard(card);
        setCardDialogVisible(true);
    };

    const handleSaveCard = async (payload: CartaoCreditoPayload, editingUuid?: string): Promise<boolean> => {
        const result = editingUuid
            ? await dispatch(editarCartao({ uuid: editingUuid, payload }))
            : await dispatch(criarCartao(payload));

        if (criarCartao.fulfilled.match(result)) {
            setSelectedCardUuid(result.payload.uuid);
            return true;
        }
        if (editarCartao.fulfilled.match(result)) {
            if (result.payload.uuid === selectedCardUuid) {
                dispatch(
                    fetchFaturaCartao({
                        creditCardUuid: result.payload.uuid,
                        year: activeYear,
                        month: activeMonth,
                    })
                );
            }
            return true;
        }
        return false;
    };

    const handleConfirmDeleteCard = async () => {
        if (!cardToDelete || saving) return;
        const result = await dispatch(deletarCartao(cardToDelete.uuid));
        if (deletarCartao.fulfilled.match(result)) {
            setCardToDelete(null);
        } else {
            setCardToDelete(null);
        }
    };

    // Expense CRUD handlers
    const openCreateExpense = () => {
        if (!selectedCard) return;
        dispatch(limparErroCartoes());
        setEditingExpense(null);
        setExpenseDialogVisible(true);
    };

    const openEditExpense = (tx: Transacao) => {
        dispatch(limparErroCartoes());
        setEditingExpense(tx);
        setExpenseDialogVisible(true);
    };

    const handleCreateExpense = async (
        creditCardUuid: string,
        payload: GastoCartaoCreditoPayload
    ): Promise<boolean> => {
        const result = await dispatch(
            criarGastoCartao({ creditCardUuid, payload })
        );
        if (criarGastoCartao.fulfilled.match(result)) {
            const targetCard = cartoes.find(c => c.uuid === creditCardUuid) || selectedCard;
            let nextYear = activeYear;
            let nextMonth = activeMonth;

            if (targetCard) {
                const purchaseDate = parseIsoLocalDate(result.payload?.[0]?.date || payload.date);
                const invoiceComp = computeInvoiceCompetence(purchaseDate, targetCard);
                if (invoiceComp.year !== activeYear || invoiceComp.month !== activeMonth) {
                    nextYear = invoiceComp.year;
                    nextMonth = invoiceComp.month;
                    setViewedPeriod({ year: nextYear, month: nextMonth });
                    setNotice(
                        `Gasto salvo na fatura de ${formatCompetenceLabel(nextYear, nextMonth)} ` +
                        `(compra em ${formatDate(payload.date)}, fechamento em ${invoiceComp.closingDate.toLocaleDateString('pt-BR')}).`
                    );
                } else {
                    setNotice(null);
                }
            }

            if (creditCardUuid !== selectedCardUuid) {
                setSelectedCardUuid(creditCardUuid);
            }
            await reloadInvoiceAndCards(creditCardUuid, nextYear, nextMonth);
            return true;
        }
        return false;
    };

    const handleCreateRecurring = async (payload: TransacaoRecorrentePayload): Promise<boolean> => {
        const targetCardUuid = payload.creditCardUuid || selectedCard?.uuid;
        if (!targetCardUuid) return false;
        const result = await dispatch(criarGastoRecorrenteCartao(payload));
        if (criarGastoRecorrenteCartao.fulfilled.match(result)) {
            const targetCard = cartoes.find(c => c.uuid === targetCardUuid) || selectedCard;
            let nextYear = activeYear;
            let nextMonth = activeMonth;

            if (targetCard) {
                const lastDay = new Date(now.getFullYear(), now.getMonth() + 1, 0).getDate();
                const currentOccurrenceDate = new Date(
                    now.getFullYear(),
                    now.getMonth(),
                    Math.min(payload.dayOfMonth, lastDay)
                );
                const invoiceComp = computeInvoiceCompetence(currentOccurrenceDate, targetCard);
                if (invoiceComp.year !== activeYear || invoiceComp.month !== activeMonth) {
                    nextYear = invoiceComp.year;
                    nextMonth = invoiceComp.month;
                    setViewedPeriod({ year: nextYear, month: nextMonth });
                    setNotice(
                        `Recorrência salva! A ocorrência deste mês (dia ${payload.dayOfMonth}) entra na fatura de ` +
                        `${formatCompetenceLabel(nextYear, nextMonth)}.`
                    );
                } else {
                    setNotice(null);
                }
            }

            if (targetCardUuid !== selectedCardUuid) {
                setSelectedCardUuid(targetCardUuid);
            }
            await reloadInvoiceAndCards(targetCardUuid, nextYear, nextMonth);
            return true;
        }
        return false;
    };

    const handleAssignExisting = async (
        creditCardUuid: string,
        payload: AssociarGastosCartaoPayload
    ): Promise<boolean> => {
        const result = await dispatch(associarGastosAoCartao({ creditCardUuid, payload }));
        if (associarGastosAoCartao.fulfilled.match(result)) {
            if (creditCardUuid !== selectedCardUuid) {
                setSelectedCardUuid(creditCardUuid);
            }
            await reloadInvoiceAndCards(creditCardUuid);
            return true;
        }
        return false;
    };

    const openAssignDialog = () => {
        dispatch(limparErroCartoes());
        dispatch(fetchGastosSemCartao(walletUuid));
        setAssignDialogVisible(true);
    };

    const unassignedCount =
        (gastosSemCartao.transactions?.length || 0) +
        (gastosSemCartao.recurringTransactions?.length || 0);

    const handleUpdateTransaction = async (uuid: string, payload: Partial<Transacao>): Promise<boolean> => {
        if (!selectedCard) return false;
        const result = await dispatch(atualizarGastoCartao({ uuid, payload }));
        if (atualizarGastoCartao.fulfilled.match(result)) {
            await reloadInvoiceAndCards(selectedCard.uuid);
            return true;
        }
        return false;
    };

    const handleDeleteSingleExpense = async () => {
        if (!expenseToDelete || !selectedCard || saving) return;
        const result = await dispatch(deletarGastoCartao(expenseToDelete.uuid));
        if (deletarGastoCartao.fulfilled.match(result)) {
            setExpenseToDelete(null);
            await reloadInvoiceAndCards(selectedCard.uuid);
        } else {
            setExpenseToDelete(null);
        }
    };

    const handleDeleteAllInstallments = async () => {
        if (!expenseToDelete?.installmentGroupUuid || !selectedCard || saving) return;
        const result = await dispatch(
            deletarGrupoParcelas({
                creditCardUuid: selectedCard.uuid,
                groupUuid: expenseToDelete.installmentGroupUuid,
            })
        );
        if (deletarGrupoParcelas.fulfilled.match(result)) {
            setExpenseToDelete(null);
            await reloadInvoiceAndCards(selectedCard.uuid);
        } else {
            setExpenseToDelete(null);
        }
    };

    const cardOptions = useMemo(
        () =>
            cartoes.map(card => ({
                label: `${card.name} (${BANK_LABELS[card.bank] || card.bank})`,
                value: card.uuid,
            })),
        [cartoes]
    );

    const footerGroup = (
        <ColumnGroup>
            <Row>
                <Column footer="Total na competência" colSpan={4} footerStyle={{ textAlign: 'left' }} />
                <Column footer={formatCurrency(totalMes)} footerStyle={{ textAlign: 'right' }} />
                <Column footer="" />
            </Row>
        </ColumnGroup>
    );

    const isInstallmentDelete = Boolean(
        expenseToDelete?.installmentGroupUuid && (expenseToDelete?.installments ?? 1) > 1
    );

    return (
        <div className="cc-tab" aria-label="Cartões de crédito">
            {/* Section 1: Credit Cards CRUD */}
            <section className="cc-section" aria-label="Cartões cadastrados">
                <div className="cc-toolbar">
                    <div>
                        <h2 className="cc-section-title">Cartões cadastrados</h2>
                        <span className="cc-section-count">
                            {cartoes.length} {cartoes.length === 1 ? 'cartão' : 'cartões'}
                        </span>
                    </div>
                    <Button
                        label="Novo cartão"
                        icon="pi pi-plus"
                        className="resumo-action-btn"
                        disabled={loading || saving}
                        onClick={openCreateCard}
                    />
                </div>

                {error && !cardDialogVisible && !expenseDialogVisible && !assignDialogVisible && (
                    <p role="alert" className="resumo-error">{error}</p>
                )}

                {loading && cartoes.length === 0 && (
                    <p role="status" className="resumo-status">Carregando cartões...</p>
                )}

                {!loading && cartoes.length === 0 ? (
                    <div className="cc-empty">
                        <span className="cc-empty-icon">
                            <i className="pi pi-credit-card" aria-hidden="true" />
                        </span>
                        <h3>Nenhum cartão de crédito cadastrado</h3>
                        <p>
                            Cadastre seus cartões para acompanhar limites e gerenciar gastos da competência do mês.
                        </p>
                        <Button label="Cadastrar cartão" icon="pi pi-plus" onClick={openCreateCard} />
                    </div>
                ) : (
                    <div className="cc-cards-grid">
                        {cartoes.map(card => {
                            const isSelected = card.uuid === selectedCardUuid;
                            const totalLimit = card.creditLimit ?? 0;
                            const used = card.usedLimit ?? 0;
                            const usagePercent = totalLimit > 0 ? Math.min(100, Math.round((used / totalLimit) * 100)) : 0;

                            return (
                                <article
                                    key={card.uuid}
                                    className={`cc-card${isSelected ? ' cc-card--selected' : ''}`}
                                    aria-labelledby={`cc-card-title-${card.uuid}`}
                                >
                                    <div
                                        className="cc-card-body"
                                        onClick={() => setSelectedCardUuid(card.uuid)}
                                    >
                                        <div className="cc-card-top">
                                            <span className="cc-bank-badge">
                                                <i className="pi pi-credit-card" aria-hidden="true" />
                                                {BANK_LABELS[card.bank] || card.bank}
                                            </span>
                                            <span className="cc-due-badge">
                                                Vence dia {card.paymentDay}
                                            </span>
                                        </div>

                                        <h3 id={`cc-card-title-${card.uuid}`} className="cc-card-name">
                                            {card.name}
                                        </h3>

                                        <div className="cc-limits">
                                            <div className="cc-limit-row">
                                                <span>Limite total</span>
                                                <strong>
                                                    {card.creditLimit === null
                                                        ? 'Não configurado'
                                                        : formatCurrency(card.creditLimit)}
                                                </strong>
                                            </div>
                                            <div className="cc-limit-row">
                                                <span>Utilizado</span>
                                                <strong className="cc-limit-used">{formatCurrency(used)}</strong>
                                            </div>
                                            <div className="cc-limit-row">
                                                <span>Disponível</span>
                                                <strong className="cc-limit-available">
                                                    {card.availableLimit === null
                                                        ? '—'
                                                        : formatCurrency(card.availableLimit)}
                                                </strong>
                                            </div>
                                        </div>

                                        {card.creditLimit !== null && (
                                            <div className="cc-progress-wrap" aria-label={`Uso do limite: ${usagePercent}%`}>
                                                <div className="cc-progress-track">
                                                    <div
                                                        className={`cc-progress-bar${usagePercent >= 85 ? ' cc-progress-bar--danger' : ''}`}
                                                        style={{ width: `${usagePercent}%` }}
                                                    />
                                                </div>
                                                <span className="cc-progress-label">{usagePercent}% utilizado</span>
                                            </div>
                                        )}
                                    </div>

                                    <div className="cc-card-footer">
                                        <button
                                            type="button"
                                            className={`cc-select-btn${isSelected ? ' cc-select-btn--active' : ''}`}
                                            onClick={() => setSelectedCardUuid(card.uuid)}
                                        >
                                            {isSelected ? 'Selecionado' : 'Ver gastos'}
                                            <i className={isSelected ? 'pi pi-check' : 'pi pi-arrow-right'} aria-hidden="true" />
                                        </button>
                                        <div className="resumo-row-actions">
                                            <Button
                                                icon="pi pi-pencil"
                                                text
                                                rounded
                                                className="resumo-row-btn"
                                                aria-label={`Editar cartão ${card.name}`}
                                                disabled={saving}
                                                onClick={() => openEditCard(card)}
                                            />
                                            <Button
                                                icon="pi pi-trash"
                                                text
                                                rounded
                                                severity="danger"
                                                className="resumo-row-btn"
                                                aria-label={`Excluir cartão ${card.name}`}
                                                disabled={saving}
                                                onClick={() => setCardToDelete(card)}
                                            />
                                        </div>
                                    </div>
                                </article>
                            );
                        })}
                    </div>
                )}
            </section>

            {/* Section 2: Credit Card Expenses for Current/Selected Competence Month */}
            {selectedCard && (
                <section className="cc-section" aria-label="Gastos do cartão de crédito">
                    <div className="rateio-filter-bar">
                        <div className="rateio-filter-field">
                            <label htmlFor="cc-card-selector" className="rateio-filter-label">
                                Cartão selecionado
                            </label>
                            <Dropdown
                                inputId="cc-card-selector"
                                value={selectedCardUuid}
                                onChange={e => setSelectedCardUuid(e.value)}
                                options={cardOptions}
                                optionLabel="label"
                                optionValue="value"
                                placeholder="Selecione um cartão"
                                className="rateio-filter-dropdown"
                            />
                        </div>

                        <div className="cc-competence-meta">
                            <div className="cc-competence-nav">
                                <Button
                                    icon="pi pi-chevron-left"
                                    text
                                    rounded
                                    size="small"
                                    aria-label="Competência anterior"
                                    disabled={invoiceLoading}
                                    onClick={() => {
                                        setNotice(null);
                                        setViewedPeriod(prev => shiftYearMonth(prev.year, prev.month, -1));
                                    }}
                                />
                                <span className="resumo-pill resumo-pill--primary">
                                    <i className="pi pi-calendar" aria-hidden="true" />
                                    Competência: {competenceLabel}
                                </span>
                                <Button
                                    icon="pi pi-chevron-right"
                                    text
                                    rounded
                                    size="small"
                                    aria-label="Próxima competência"
                                    disabled={invoiceLoading}
                                    onClick={() => {
                                        setNotice(null);
                                        setViewedPeriod(prev => shiftYearMonth(prev.year, prev.month, 1));
                                    }}
                                />
                                {!isDefaultCompetence && (
                                    <button
                                        type="button"
                                        className="cc-link-btn"
                                        onClick={() => {
                                            setNotice(null);
                                            setViewedPeriod({ year: defaultYear, month: defaultMonth });
                                        }}
                                    >
                                        Voltar para {formatCompetenceLabel(defaultYear, defaultMonth)}
                                    </button>
                                )}
                            </div>
                            {faturaAtual && faturaAtual.creditCardUuid === selectedCardUuid && (
                                <span className="cc-cycle-hint">
                                    Ciclo: {formatDate(faturaAtual.periodStart)} a {formatDate(faturaAtual.closingDate)}
                                    {' · '}Vencimento: {formatDate(faturaAtual.paymentDate)}
                                </span>
                            )}
                        </div>
                    </div>

                    {notice && (
                        <div role="status" className="cc-info-banner cc-info-banner--dismissible">
                            <i className="pi pi-info-circle" aria-hidden="true" />
                            <span>{notice}</span>
                            <button
                                type="button"
                                className="cc-link-btn"
                                aria-label="Fechar aviso"
                                onClick={() => setNotice(null)}
                            >
                                Fechar
                            </button>
                        </div>
                    )}

                    <div className="resumo-meta-pills" aria-label="Estado da fatura">
                        <span className="resumo-pill">{faturaAtual?.status === 'PAID' ? 'Fatura paga'
                            : faturaAtual?.status === 'CLOSED' ? 'Fatura fechada · pagamento pendente' : 'Fatura aberta'}</span>
                        {faturaAtual?.uuid && faturaAtual.paymentTransactionUuid && faturaAtual.status !== 'OPEN' && (
                            <InvoicePaymentButton invoiceUuid={faturaAtual.uuid} paid={faturaAtual.status === 'PAID'}
                                onChanged={() => { if (selectedCard) void reloadInvoiceAndCards(selectedCard.uuid); }} />
                        )}
                    </div>
                    <div className="resumo-kpi-grid" aria-label="Resumo da fatura no mês">
                        <article className="resumo-kpi-card">
                            <div className="resumo-kpi-top">
                                <span className="resumo-kpi-label">Total no mês</span>
                                <span className="resumo-card-icon">
                                    <i className="pi pi-credit-card" aria-hidden="true" />
                                </span>
                            </div>
                            <span className="resumo-kpi-value">{formatCurrency(totalMes)}</span>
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
                                <span className="resumo-kpi-label">Total pendente</span>
                                <span className="resumo-card-icon resumo-card-icon--danger">
                                    <i className="pi pi-clock" aria-hidden="true" />
                                </span>
                            </div>
                            <span className={`resumo-kpi-value ${totalPendente > 0 ? 'resumo-kpi-value--negative' : 'resumo-kpi-value--primary'}`}>
                                {formatCurrency(totalPendente)}
                            </span>
                        </article>
                    </div>

                    <section className="resumo-card" aria-label={`Lançamentos de ${selectedCard.name}`}>
                        <div className="resumo-card-header">
                            <div className="resumo-card-heading">
                                <span className="resumo-card-icon resumo-card-icon--danger">
                                    <i className="pi pi-list" aria-hidden="true" />
                                </span>
                                <div>
                                    <h3 className="resumo-card-title">
                                        Gastos — {selectedCard.name}
                                    </h3>
                                    <div className="resumo-meta-pills">
                                        <span className="resumo-pill">
                                            {filteredTransactions.length}{' '}
                                            {filteredTransactions.length === 1 ? 'lançamento' : 'lançamentos'}
                                        </span>
                                        <span className="resumo-pill resumo-pill--primary">
                                            A quitação é feita na fatura do cartão
                                        </span>
                                    </div>
                                </div>
                            </div>

                            <div className="resumo-table-actions">
                                <span className="resumo-search-box">
                                    <i className="pi pi-search" aria-hidden="true" />
                                    <InputText
                                        value={searchTerm}
                                        onChange={e => setSearchTerm(e.target.value)}
                                        placeholder="Buscar gasto..."
                                        aria-label="Buscar gasto no cartão"
                                        className="resumo-search-input"
                                    />
                                </span>
                                <Button
                                    label={unassignedCount > 0 ? `Associar existentes (${unassignedCount})` : 'Associar existentes'}
                                    icon="pi pi-link"
                                    outlined
                                    className="resumo-action-btn"
                                    disabled={saving}
                                    onClick={openAssignDialog}
                                />
                                <Button
                                    label="Novo gasto"
                                    icon="pi pi-plus"
                                    className="resumo-action-btn"
                                    disabled={saving}
                                    onClick={openCreateExpense}
                                />
                            </div>
                        </div>

                        <div className="resumo-table-wrapper">
                            <DataTable
                                value={filteredTransactions}
                                loading={invoiceLoading}
                                className="resumo-table"
                                paginator={filteredTransactions.length > 10}
                                rows={10}
                                dataKey="uuid"
                                footerColumnGroup={filteredTransactions.length > 0 ? footerGroup : undefined}
                                emptyMessage={
                                    <div className="resumo-empty">
                                        <span className="resumo-empty-icon">
                                            <i className="pi pi-credit-card" aria-hidden="true" />
                                        </span>
                                        <h3>
                                            {searchTerm.trim()
                                                ? 'Nenhum gasto encontrado'
                                                : `Nenhum gasto em ${competenceLabel}`}
                                        </h3>
                                        <p>
                                            {searchTerm.trim()
                                                ? 'Tente ajustar o termo de busca.'
                                                : 'Cadastre compras à vista, parceladas ou recorrentes neste cartão.'}
                                        </p>
                                        {!searchTerm.trim() && (
                                            <Button
                                                label="Novo gasto"
                                                icon="pi pi-plus"
                                                className="resumo-action-btn"
                                                onClick={openCreateExpense}
                                            />
                                        )}
                                    </div>
                                }
                            >
                                <Column
                                    field="date"
                                    header="Data"
                                    sortable
                                    body={(item: Transacao) => formatDate(item.date)}
                                    style={{ width: '8rem' }}
                                />
                                <Column
                                    field="description"
                                    header="Descrição"
                                    sortable
                                    body={(item: Transacao) => (
                                        <span className="resumo-desc-cell">
                                            <span>{item.description}</span>
                                            {item.recurringCategory && (
                                                <span className="resumo-recurring-tag" title="Gasto recorrente">
                                                    <i className="pi pi-sync" aria-hidden="true" /> Recorrente
                                                </span>
                                            )}
                                            {(item.installments ?? 1) > 1 && (
                                                <span className="cc-installment-tag" title="Compra parcelada">
                                                    <i className="pi pi-clone" aria-hidden="true" />{' '}
                                                    {item.installmentNumber ?? 1}/{item.installments}
                                                </span>
                                            )}
                                        </span>
                                    )}
                                />
                                <Column
                                    field="responsiblePerson"
                                    header="Responsável"
                                    sortable
                                    style={{ width: '10rem' }}
                                />
                                <Column
                                    field="status"
                                    header="Status"
                                    sortable
                                    style={{ width: '9rem' }}
                                    body={(item: Transacao) => (
                                        <span className="resumo-pill">Paga com crédito</span>
                                    )}
                                />
                                <Column
                                    field="amount"
                                    header="Valor"
                                    sortable
                                    align="right"
                                    alignHeader="right"
                                    style={{ width: '9.5rem' }}
                                    body={(item: Transacao) => (
                                        <span className="resumo-currency resumo-currency--negative">
                                            {formatCurrency(Number(item.amount))}
                                        </span>
                                    )}
                                />
                                <Column
                                    header="Ações"
                                    exportable={false}
                                    align="right"
                                    alignHeader="right"
                                    style={{ width: '9rem', minWidth: '9rem' }}
                                    body={(item: Transacao) => (
                                        <div className="resumo-row-actions">
                                            <CloneTransactionsButton
                                                items={[{ uuid: item.uuid, description: item.description }]}
                                                sourceWalletUuid={walletUuid}
                                                ariaLabel={`Clonar gasto ${item.description}`}
                                                className="resumo-row-btn"
                                                disabled={saving}
                                            />
                                            <Button
                                                icon="pi pi-pencil"
                                                text
                                                rounded
                                                className="resumo-row-btn"
                                                aria-label={`Editar gasto ${item.description}`}
                                                disabled={saving || faturaAtual?.status === "PAID"}
                                                onClick={() => openEditExpense(item)}
                                            />
                                            <Button
                                                icon="pi pi-trash"
                                                text
                                                rounded
                                                severity="danger"
                                                className="resumo-row-btn"
                                                aria-label={`Excluir gasto ${item.description}`}
                                                disabled={saving || faturaAtual?.status === "PAID"}
                                                onClick={() => setExpenseToDelete(item)}
                                            />
                                        </div>
                                    )}
                                />
                            </DataTable>
                        </div>
                    </section>
                </section>
            )}

            <CartaoCreditoDialog
                visible={cardDialogVisible}
                card={editingCard}
                walletUuid={walletUuid}
                saving={saving}
                apiError={error}
                onHide={() => setCardDialogVisible(false)}
                onSave={handleSaveCard}
            />

            <GastoCartaoDialog
                visible={expenseDialogVisible}
                card={selectedCard}
                cards={cartoes}
                walletUuid={walletUuid}
                editingTransaction={editingExpense}
                defaultResponsiblePerson={user?.name || user?.username || ''}
                competenceYear={activeYear}
                competenceMonth={activeMonth}
                saving={saving}
                apiError={error}
                onHide={() => setExpenseDialogVisible(false)}
                onCreateExpense={handleCreateExpense}
                onCreateRecurring={handleCreateRecurring}
                onUpdateTransaction={handleUpdateTransaction}
            />

            <AssociarGastosCartaoDialog
                visible={assignDialogVisible}
                cards={cartoes}
                defaultCardUuid={selectedCardUuid}
                unassigned={gastosSemCartao}
                saving={saving}
                apiError={error}
                onHide={() => setAssignDialogVisible(false)}
                onAssign={handleAssignExisting}
            />

            <ConfirmDeleteDialog
                visible={Boolean(cardToDelete)}
                title="Excluir cartão de crédito"
                message={
                    <>
                        Tem certeza que deseja excluir o cartão <strong>{cardToDelete?.name}</strong>?
                    </>
                }
                loading={saving}
                onConfirm={handleConfirmDeleteCard}
                onCancel={() => setCardToDelete(null)}
            />

            {!isInstallmentDelete ? (
                <ConfirmDeleteDialog
                    visible={Boolean(expenseToDelete)}
                    title="Excluir gasto do cartão"
                    message={
                        <>
                            Tem certeza que deseja excluir o gasto <strong>{expenseToDelete?.description}</strong>?
                        </>
                    }
                    loading={saving}
                    onConfirm={handleDeleteSingleExpense}
                    onCancel={() => setExpenseToDelete(null)}
                />
            ) : (
                <Dialog
                    visible={Boolean(expenseToDelete)}
                    header="Excluir compra parcelada"
                    className="confirm-delete-dialog"
                    modal
                    closable={!saving}
                    closeOnEscape={!saving}
                    dismissableMask={!saving}
                    onHide={() => { if (!saving) setExpenseToDelete(null); }}
                >
                    <div className="confirm-delete-body">
                        <span className="confirm-delete-icon" aria-hidden="true">
                            <i className="pi pi-exclamation-triangle" />
                        </span>
                        <p className="confirm-delete-message">
                            O gasto <strong>{expenseToDelete?.description}</strong> faz parte de uma compra parcelada (
                            {expenseToDelete?.installmentNumber ?? 1}/{expenseToDelete?.installments}). Deseja excluir
                            apenas esta parcela ou todas as parcelas?
                        </p>
                    </div>
                    <div className="confirm-delete-actions">
                        <Button
                            label="Cancelar"
                            type="button"
                            outlined
                            severity="secondary"
                            disabled={saving}
                            onClick={() => setExpenseToDelete(null)}
                        />
                        <Button
                            label="Apenas esta parcela"
                            type="button"
                            outlined
                            severity="danger"
                            disabled={saving}
                            onClick={handleDeleteSingleExpense}
                        />
                        <Button
                            label="Todas as parcelas"
                            type="button"
                            icon="pi pi-trash"
                            severity="danger"
                            loading={saving}
                            disabled={saving}
                            onClick={handleDeleteAllInstallments}
                        />
                    </div>
                </Dialog>
            )}
        </div>
    );
};

export default CartoesCreditoTab;
