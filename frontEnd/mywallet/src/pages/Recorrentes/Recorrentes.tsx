import React, { useEffect, useMemo, useState } from 'react';
import { Button } from 'primereact/button';
import { Dialog } from 'primereact/dialog';
import { InputText } from 'primereact/inputtext';
import { Sidebar } from 'primereact/sidebar';
import { useNavigate, useSearchParams } from 'react-router-dom';
import { useAppDispatch, useAppSelector } from '../../redux/hooks';
import {
    BancoRecorrente,
    CategoriaRecorrente,
    FormaPagamentoRecorrente,
    TipoTransacaoRecorrente,
    TransacaoRecorrente,
    TransacaoRecorrentePayload,
} from '../../domain/TransacaoRecorrente';
import { CartaoCredito } from '../../domain/CartaoCredito';
import { api } from '../../services/api';
import {
    criarRecorrente,
    deletarRecorrente,
    editarRecorrente,
    fetchRecorrentes,
    limparErroRecorrentes,
    limparRecorrentes,
} from './recorrentesSlice';
import CloneTransactionsButton from '../../components/CloneTransactionsButton';
import ConfirmDeleteDialog from '../../components/ConfirmDeleteDialog';
import './recorrentes.css';

type AbaCategoria = 'ALL' | CategoriaRecorrente;

const CATEGORIAS: {
    value: CategoriaRecorrente;
    label: string;
    shortLabel: string;
    icon: string;
    description: string;
}[] = [
    {
        value: 'FIXED_EXPENSE',
        label: 'Despesa fixa',
        shortLabel: 'Despesas fixas',
        icon: 'pi pi-home',
        description: 'Contas essenciais que se repetem todo mês (aluguel, luz, internet).',
    },
    {
        value: 'NON_NEGOTIABLE_LUXURY',
        label: 'Luxo inegociável',
        shortLabel: 'Luxos inegociáveis',
        icon: 'pi pi-star',
        description: 'Assinaturas e cuidados recorrentes que fazem parte da sua rotina.',
    },
    {
        value: 'RECURRING_INCOME',
        label: 'Receita recorrente',
        shortLabel: 'Receitas recorrentes',
        icon: 'pi pi-arrow-down-left',
        description: 'Entradas mensais previsíveis (salário, freelas fixos, rendimentos).',
    },
];

const BANCOS: { value: BancoRecorrente; label: string }[] = [
    { value: 'NUBANK', label: 'Nubank' },
    { value: 'ITAU', label: 'Itaú' },
    { value: 'PICPAY', label: 'PicPay' },
];

const FORMAS_PAGAMENTO: { value: FormaPagamentoRecorrente; label: string; icon: string }[] = [
    { value: 'PIX', label: 'PIX', icon: 'pi pi-bolt' },
    { value: 'CARD', label: 'Cartão', icon: 'pi pi-credit-card' },
    { value: 'CASH', label: 'Dinheiro', icon: 'pi pi-money-bill' },
];

const TIPOS_TRANSACAO: { value: TipoTransacaoRecorrente; label: string }[] = [
    { value: 'DEBIT', label: 'Débito' },
    { value: 'CREDIT', label: 'Crédito' },
];

const DIAS_RAPIDOS = [1, 5, 10, 15, 20, 25];

const currencyFormatter = new Intl.NumberFormat('pt-BR', {
    style: 'currency',
    currency: 'BRL',
});

function formatCurrency(value: number): string {
    return currencyFormatter.format(Number.isFinite(value) ? value : 0);
}

function getCategoryMeta(category: CategoriaRecorrente) {
    return CATEGORIAS.find(item => item.value === category) || CATEGORIAS[0];
}

function getBankLabel(bank: BancoRecorrente): string {
    return BANCOS.find(item => item.value === bank)?.label || bank;
}

function getPaymentMethodLabel(method: FormaPagamentoRecorrente): string {
    return FORMAS_PAGAMENTO.find(item => item.value === method)?.label || method;
}

function getTransactionTypeLabel(type: TipoTransacaoRecorrente): string {
    return TIPOS_TRANSACAO.find(item => item.value === type)?.label || type;
}

function allowedTransactionTypes(category: CategoriaRecorrente): TipoTransacaoRecorrente[] {
    if (category === 'FIXED_EXPENSE' || category === 'RECURRING_INCOME') return ['DEBIT'];
    return ['DEBIT', 'CREDIT'];
}

function allowedPaymentMethods(
    category: CategoriaRecorrente,
    transactionType: TipoTransacaoRecorrente
): FormaPagamentoRecorrente[] {
    if (category === 'RECURRING_INCOME') return ['PIX', 'CASH'];
    if (category === 'NON_NEGOTIABLE_LUXURY' && transactionType === 'CREDIT') return ['CARD'];
    return ['PIX', 'CARD', 'CASH'];
}

const Recorrentes: React.FC = () => {
    const dispatch = useAppDispatch();
    const navigate = useNavigate();
    const [searchParams, setSearchParams] = useSearchParams();

    const { carteiras, loading: walletsLoading } = useAppSelector(state => state.carteira);
    const { recorrentes, loading, saving, error } = useAppSelector(state => state.recorrentes);
    const user = useAppSelector(state => state.auth.user);

    const requestedWallet = searchParams.get('wallet') || '';
    const selectedWalletUuid = useMemo(() => {
        if (requestedWallet && carteiras.some(wallet => wallet.uuid === requestedWallet)) {
            return requestedWallet;
        }
        return carteiras[0]?.uuid || '';
    }, [requestedWallet, carteiras]);

    const selectedWallet = useMemo(
        () => carteiras.find(wallet => wallet.uuid === selectedWalletUuid) || null,
        [carteiras, selectedWalletUuid]
    );

    const [activeCategory, setActiveCategory] = useState<AbaCategoria>('ALL');
    const [searchTerm, setSearchTerm] = useState('');

    // Editor sidebar state
    const [editorVisible, setEditorVisible] = useState(false);
    const [editingItem, setEditingItem] = useState<TransacaoRecorrente | null>(null);
    const [formWalletUuid, setFormWalletUuid] = useState('');
    const [category, setCategory] = useState<CategoriaRecorrente>('FIXED_EXPENSE');
    const [description, setDescription] = useState('');
    const [amount, setAmount] = useState('');
    const [dayOfMonth, setDayOfMonth] = useState<number>(5);
    const [bank, setBank] = useState<BancoRecorrente>('NUBANK');
    const [transactionType, setTransactionType] = useState<TipoTransacaoRecorrente>('DEBIT');
    const [paymentMethod, setPaymentMethod] = useState<FormaPagamentoRecorrente>('PIX');
    const [creditCardUuid, setCreditCardUuid] = useState<string>('');
    const [responsiblePerson, setResponsiblePerson] = useState('');
    const [formError, setFormError] = useState<string | null>(null);

    // Detail & Delete modal states
    const [viewingItem, setViewingItem] = useState<TransacaoRecorrente | null>(null);
    const [itemToDelete, setItemToDelete] = useState<TransacaoRecorrente | null>(null);
    const [cardsByWallet, setCardsByWallet] = useState<Record<string, CartaoCredito[]>>({});

    const loadCardsForWallet = (walletUuid: string) => {
        if (!walletUuid) return;
        api.get<CartaoCredito[]>('/api/credit-card', { params: { walletUuid } })
            .then(response => {
                if (Array.isArray(response.data)) {
                    setCardsByWallet(prev => ({ ...prev, [walletUuid]: response.data }));
                }
            })
            .catch(() => { /* fallback to wallet.creditCards if available */ });
    };

    useEffect(() => {
        if (selectedWalletUuid) {
            dispatch(fetchRecorrentes(selectedWalletUuid));
            loadCardsForWallet(selectedWalletUuid);
        } else {
            dispatch(limparRecorrentes());
        }
    }, [dispatch, selectedWalletUuid]);

    useEffect(() => {
        if (editorVisible && formWalletUuid) {
            loadCardsForWallet(formWalletUuid);
        }
    }, [editorVisible, formWalletUuid]);

    const getWalletCards = (walletUuid: string): CartaoCredito[] => {
        if (!walletUuid) return [];
        const loaded = cardsByWallet[walletUuid];
        if (loaded && loaded.length > 0) return loaded;
        return carteiras.find(w => w.uuid === walletUuid)?.creditCards || loaded || [];
    };

    const selectedWalletCards = useMemo(
        () => getWalletCards(selectedWalletUuid),
        // eslint-disable-next-line react-hooks/exhaustive-deps
        [selectedWalletUuid, cardsByWallet, carteiras]
    );

    const formWalletCards = useMemo(
        () => getWalletCards(formWalletUuid),
        // eslint-disable-next-line react-hooks/exhaustive-deps
        [formWalletUuid, cardsByWallet, carteiras]
    );

    const findCardName = (cardUuid?: string | null, walletUuid?: string): string | null => {
        if (!cardUuid) return null;
        const list = walletUuid ? getWalletCards(walletUuid) : selectedWalletCards;
        return list.find(c => c.uuid === cardUuid)?.name || null;
    };

    const handleWalletChange = (walletUuid: string) => {
        setSearchParams(walletUuid ? { wallet: walletUuid } : {});
    };

    const handleCategorySelect = (nextCategory: CategoriaRecorrente) => {
        setCategory(nextCategory);
        const validTypes = allowedTransactionTypes(nextCategory);
        const nextType = validTypes.includes(transactionType) ? transactionType : validTypes[0];
        setTransactionType(nextType);

        const validMethods = allowedPaymentMethods(nextCategory, nextType);
        if (!validMethods.includes(paymentMethod)) {
            setPaymentMethod(validMethods[0]);
        }
        if (nextCategory !== 'NON_NEGOTIABLE_LUXURY' || nextType !== 'CREDIT') {
            setCreditCardUuid('');
        }
    };

    const handleTransactionTypeSelect = (nextType: TipoTransacaoRecorrente) => {
        setTransactionType(nextType);
        const validMethods = allowedPaymentMethods(category, nextType);
        if (!validMethods.includes(paymentMethod)) {
            setPaymentMethod(validMethods[0]);
        }
        if (nextType !== 'CREDIT') {
            setCreditCardUuid('');
        }
    };

    const handlePaymentMethodSelect = (nextMethod: FormaPagamentoRecorrente) => {
        setPaymentMethod(nextMethod);
        if (category === 'NON_NEGOTIABLE_LUXURY' && nextMethod !== 'CARD' && transactionType === 'CREDIT') {
            setTransactionType('DEBIT');
        }
        if (nextMethod !== 'CARD') {
            setCreditCardUuid('');
        }
    };

    const openEditor = (
        item: TransacaoRecorrente | null = null,
        defaultCategory: CategoriaRecorrente = 'FIXED_EXPENSE'
    ) => {
        dispatch(limparErroRecorrentes());
        setFormError(null);
        setEditingItem(item);

        if (item) {
            setFormWalletUuid(item.wallet?.uuid || selectedWalletUuid);
            setCategory(item.category);
            setDescription(item.description);
            setAmount(String(item.amount));
            setDayOfMonth(item.dayOfMonth);
            setBank(item.bank);
            setTransactionType(item.transactionType);
            setPaymentMethod(item.paymentMethod);
            setCreditCardUuid(item.creditCardUuid || '');
            setResponsiblePerson(item.responsiblePerson);
        } else {
            const validTypes = allowedTransactionTypes(defaultCategory);
            const initialType = validTypes[0];
            const validMethods = allowedPaymentMethods(defaultCategory, initialType);
            setFormWalletUuid(selectedWalletUuid);
            setCategory(defaultCategory);
            setDescription('');
            setAmount('');
            setDayOfMonth(5);
            setBank('NUBANK');
            setTransactionType(initialType);
            setPaymentMethod(validMethods[0]);
            setCreditCardUuid('');
            setResponsiblePerson(user?.name || user?.username || '');
        }
        setEditorVisible(true);
    };

    const closeEditor = () => {
        if (saving) return;
        setEditorVisible(false);
        setFormError(null);
        dispatch(limparErroRecorrentes());
    };

    const handleSave = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (saving) return;

        const targetWalletUuid = editingItem ? (editingItem.wallet?.uuid || selectedWalletUuid) : formWalletUuid;
        const trimmedDescription = description.trim();
        const trimmedResponsible = responsiblePerson.trim();
        const parsedAmount = Number(String(amount).replace(',', '.'));
        const parsedDay = Number(dayOfMonth);

        if (!targetWalletUuid) {
            setFormError('Selecione uma carteira.');
            return;
        }
        if (!trimmedDescription) {
            setFormError('Informe uma descrição para a transação recorrente.');
            return;
        }
        if (!Number.isFinite(parsedAmount) || parsedAmount <= 0) {
            setFormError('Informe um valor maior que zero.');
            return;
        }
        if (!Number.isInteger(parsedDay) || parsedDay < 1 || parsedDay > 31) {
            setFormError('Informe um dia do mês entre 1 e 31.');
            return;
        }
        if (!trimmedResponsible) {
            setFormError('Informe o responsável.');
            return;
        }

        setFormError(null);
        const isCreditCardRule =
            category === 'NON_NEGOTIABLE_LUXURY' &&
            transactionType === 'CREDIT' &&
            paymentMethod === 'CARD';

        if (isCreditCardRule && !creditCardUuid && (!editingItem || editingItem.creditCardUuid || editingItem.transactionType !== 'CREDIT')) {
            setFormError('Selecione um cartão de crédito.');
            return;
        }
        const payload: TransacaoRecorrentePayload = {
            wallet: { uuid: targetWalletUuid },
            description: trimmedDescription,
            amount: parsedAmount,
            category,
            dayOfMonth: parsedDay,
            bank,
            paymentMethod,
            transactionType,
            responsiblePerson: trimmedResponsible,
            ...(isCreditCardRule && creditCardUuid
                ? { creditCardUuid }
                : editingItem?.creditCardUuid
                    ? { creditCardUuid: null }
                    : {}),
        };

        const result = editingItem
            ? await dispatch(editarRecorrente({ uuid: editingItem.uuid, payload }))
            : await dispatch(criarRecorrente(payload));

        if (criarRecorrente.fulfilled.match(result) || editarRecorrente.fulfilled.match(result)) {
            setEditorVisible(false);
            setEditingItem(null);
            if (!editingItem && targetWalletUuid !== selectedWalletUuid) {
                handleWalletChange(targetWalletUuid);
            }
        }
    };

    const confirmDelete = async () => {
        if (!itemToDelete || saving) return;
        const targetUuid = itemToDelete.uuid;
        const result = await dispatch(deletarRecorrente(targetUuid));
        if (deletarRecorrente.fulfilled.match(result)) {
            if (viewingItem?.uuid === targetUuid) {
                setViewingItem(null);
            }
            setItemToDelete(null);
        }
    };

    const sortedItems = useMemo(() => {
        return [...recorrentes].sort((a, b) => {
            if (a.dayOfMonth !== b.dayOfMonth) return a.dayOfMonth - b.dayOfMonth;
            return a.description.localeCompare(b.description, 'pt-BR');
        });
    }, [recorrentes]);

    const filteredItems = useMemo(() => {
        const term = searchTerm.trim().toLowerCase();
        return sortedItems.filter(item => {
            if (activeCategory !== 'ALL' && item.category !== activeCategory) return false;
            if (!term) return true;
            return (
                item.description.toLowerCase().includes(term) ||
                item.responsiblePerson.toLowerCase().includes(term) ||
                getBankLabel(item.bank).toLowerCase().includes(term) ||
                getPaymentMethodLabel(item.paymentMethod).toLowerCase().includes(term) ||
                getCategoryMeta(item.category).label.toLowerCase().includes(term)
            );
        });
    }, [sortedItems, activeCategory, searchTerm]);

    const summary = useMemo(() => {
        let incomeTotal = 0;
        let incomeCount = 0;
        let fixedTotal = 0;
        let fixedCount = 0;
        let luxuryTotal = 0;
        let luxuryCount = 0;

        recorrentes.forEach(item => {
            const value = Number(item.amount || 0);
            if (item.category === 'RECURRING_INCOME') {
                incomeTotal += value;
                incomeCount += 1;
            } else if (item.category === 'FIXED_EXPENSE') {
                fixedTotal += value;
                fixedCount += 1;
            } else {
                luxuryTotal += value;
                luxuryCount += 1;
            }
        });

        const totalExpenses = fixedTotal + luxuryTotal;
        const monthlyBalance = incomeTotal - totalExpenses;

        return {
            incomeTotal,
            incomeCount,
            fixedTotal,
            fixedCount,
            luxuryTotal,
            luxuryCount,
            monthlyBalance,
            totalCount: recorrentes.length,
        };
    }, [recorrentes]);

    const validTypes = allowedTransactionTypes(category);
    const validMethods = allowedPaymentMethods(category, transactionType);

    return (
        <section className="recurring-page" aria-label="Transações recorrentes">
            <header className="recurring-header">
                <div className="recurring-title-group">
                    <h1>Transações recorrentes</h1>
                    <p className="recurring-subtitle">
                        Cadastre despesas fixas, luxos inegociáveis e receitas mensais aplicadas automaticamente nos meses atuais e futuros.
                    </p>
                </div>

                <div className="recurring-controls">
                    {carteiras.length > 0 && (
                        <select
                            className="recurring-wallet-select"
                            aria-label="Selecionar carteira"
                            value={selectedWalletUuid}
                            onChange={event => handleWalletChange(event.target.value)}
                            disabled={loading || saving}
                        >
                            {carteiras.map(wallet => (
                                <option key={wallet.uuid} value={wallet.uuid}>
                                    {wallet.name}
                                </option>
                            ))}
                        </select>
                    )}

                    {selectedWallet && (
                        <Button
                            label="Ver meses"
                            icon="pi pi-calendar"
                            outlined
                            severity="secondary"
                            className="recurring-secondary-button"
                            onClick={() => navigate(`/mes/${selectedWallet.uuid}`)}
                        />
                    )}

                    <Button
                        label="Nova recorrente"
                        icon="pi pi-plus"
                        className="recurring-create-button"
                        disabled={!selectedWalletUuid || saving}
                        onClick={() => openEditor(null, activeCategory === 'ALL' ? 'FIXED_EXPENSE' : activeCategory)}
                    />
                </div>
            </header>

            {!walletsLoading && carteiras.length === 0 ? (
                <div className="recurring-empty">
                    <span className="recurring-empty-icon">
                        <i className="pi pi-wallet" aria-hidden="true" />
                    </span>
                    <h2>Crie uma carteira para começar</h2>
                    <p>As transações recorrentes ficam vinculadas a uma carteira e são sincronizadas nos meses dela.</p>
                    <Button label="Ir para carteiras" icon="pi pi-arrow-right" onClick={() => navigate('/carteira')} />
                </div>
            ) : (
                <>
                    <div className="recurring-summary-grid" aria-label="Resumo mensal de recorrências">
                        <div className="recurring-summary-card">
                            <span className="recurring-summary-label">
                                <i className="pi pi-arrow-down-left recurring-icon--income" aria-hidden="true" /> Receitas recorrentes
                            </span>
                            <div className="recurring-summary-value recurring-value--income">
                                {formatCurrency(summary.incomeTotal)}
                            </div>
                            <p className="recurring-summary-hint">
                                {summary.incomeCount} {summary.incomeCount === 1 ? 'entrada mensal' : 'entradas mensais'}
                            </p>
                        </div>

                        <div className="recurring-summary-card">
                            <span className="recurring-summary-label">
                                <i className="pi pi-home recurring-icon--fixed" aria-hidden="true" /> Despesas fixas
                            </span>
                            <div className="recurring-summary-value">
                                {formatCurrency(summary.fixedTotal)}
                            </div>
                            <p className="recurring-summary-hint">
                                {summary.fixedCount} {summary.fixedCount === 1 ? 'conta fixa' : 'contas fixas'}
                            </p>
                        </div>

                        <div className="recurring-summary-card">
                            <span className="recurring-summary-label">
                                <i className="pi pi-star recurring-icon--luxury" aria-hidden="true" /> Luxos inegociáveis
                            </span>
                            <div className="recurring-summary-value">
                                {formatCurrency(summary.luxuryTotal)}
                            </div>
                            <p className="recurring-summary-hint">
                                {summary.luxuryCount} {summary.luxuryCount === 1 ? 'item recorrente' : 'itens recorrentes'}
                            </p>
                        </div>

                        <div className="recurring-summary-card">
                            <span className="recurring-summary-label">
                                <i className="pi pi-chart-line" aria-hidden="true" /> Saldo recorrente
                            </span>
                            <div className={`recurring-summary-value ${summary.monthlyBalance >= 0 ? 'recurring-value--income' : 'recurring-value--expense'}`}>
                                {formatCurrency(summary.monthlyBalance)}
                            </div>
                            <p className="recurring-summary-hint">
                                Previsão mensal líquida em {selectedWallet?.name || 'carteira'}
                            </p>
                        </div>
                    </div>

                    <div className="recurring-toolbar">
                        <div className="recurring-tabs" role="tablist" aria-label="Filtrar por categoria">
                            <button
                                type="button"
                                role="tab"
                                aria-selected={activeCategory === 'ALL'}
                                className={`recurring-tab${activeCategory === 'ALL' ? ' recurring-tab--active' : ''}`}
                                onClick={() => setActiveCategory('ALL')}
                            >
                                Todas
                                <span className="recurring-tab-count">{summary.totalCount}</span>
                            </button>
                            {CATEGORIAS.map(cat => {
                                const count = cat.value === 'FIXED_EXPENSE'
                                    ? summary.fixedCount
                                    : cat.value === 'NON_NEGOTIABLE_LUXURY'
                                        ? summary.luxuryCount
                                        : summary.incomeCount;
                                return (
                                    <button
                                        key={cat.value}
                                        type="button"
                                        role="tab"
                                        aria-selected={activeCategory === cat.value}
                                        className={`recurring-tab${activeCategory === cat.value ? ' recurring-tab--active' : ''}`}
                                        onClick={() => setActiveCategory(cat.value)}
                                    >
                                        {cat.shortLabel}
                                        <span className="recurring-tab-count">{count}</span>
                                    </button>
                                );
                            })}
                        </div>

                        <div className="recurring-search">
                            <i className="pi pi-search" aria-hidden="true" />
                            <InputText
                                value={searchTerm}
                                onChange={event => setSearchTerm(event.target.value)}
                                placeholder="Buscar por descrição, banco ou responsável..."
                                aria-label="Buscar transação recorrente"
                                className="recurring-search-input"
                            />
                            {searchTerm && (
                                <button
                                    type="button"
                                    className="recurring-search-clear"
                                    aria-label="Limpar busca"
                                    onClick={() => setSearchTerm('')}
                                >
                                    <i className="pi pi-times" aria-hidden="true" />
                                </button>
                            )}
                        </div>
                    </div>

                    {loading && <p role="status" className="recurring-status">Carregando transações recorrentes...</p>}
                    {error && !editorVisible && <p role="alert" className="recurring-error">{error}</p>}

                    {!loading && recorrentes.length === 0 && !error && (
                        <div className="recurring-empty">
                            <span className="recurring-empty-icon">
                                <i className="pi pi-sync" aria-hidden="true" />
                            </span>
                            <h2>Nenhuma transação recorrente cadastrada</h2>
                            <p>
                                Cadastre em poucos cliques suas despesas fixas, luxos inegociáveis ou receitas mensais para sincronizar automaticamente nos meses de <strong>{selectedWallet?.name}</strong>.
                            </p>
                            <div className="recurring-empty-actions">
                                <Button
                                    label="Nova despesa fixa"
                                    icon="pi pi-home"
                                    onClick={() => openEditor(null, 'FIXED_EXPENSE')}
                                />
                                <Button
                                    label="Novo luxo inegociável"
                                    icon="pi pi-star"
                                    outlined
                                    onClick={() => openEditor(null, 'NON_NEGOTIABLE_LUXURY')}
                                />
                                <Button
                                    label="Nova receita recorrente"
                                    icon="pi pi-arrow-down-left"
                                    outlined
                                    severity="success"
                                    onClick={() => openEditor(null, 'RECURRING_INCOME')}
                                />
                            </div>
                        </div>
                    )}

                    {!loading && recorrentes.length > 0 && filteredItems.length === 0 && (
                        <div className="recurring-empty recurring-empty--compact">
                            <span className="recurring-empty-icon">
                                <i className="pi pi-search" aria-hidden="true" />
                            </span>
                            <h2>Nenhum resultado encontrado</h2>
                            <p>Ajuste o filtro de categoria ou limpe o termo de busca para visualizar suas recorrências.</p>
                            <Button
                                label="Limpar filtros"
                                icon="pi pi-filter-slash"
                                outlined
                                onClick={() => {
                                    setActiveCategory('ALL');
                                    setSearchTerm('');
                                }}
                            />
                        </div>
                    )}

                    {filteredItems.length > 0 && (
                        <div className="recurring-grid">
                            {filteredItems.map(item => {
                                const catMeta = getCategoryMeta(item.category);
                                const isIncome = item.category === 'RECURRING_INCOME' || item.income;
                                const badgeClass = `recurring-badge--${item.category.toLowerCase()}`;

                                return (
                                    <article
                                        key={item.uuid}
                                        className={`recurring-card recurring-card--${item.category.toLowerCase()}`}
                                        aria-labelledby={`recurring-title-${item.uuid}`}
                                    >
                                        <div className="recurring-card-body">
                                            <div className="recurring-card-top">
                                                <span className={`recurring-badge ${badgeClass}`}>
                                                    <i className={catMeta.icon} aria-hidden="true" /> {catMeta.label}
                                                </span>
                                                <span className="recurring-day-pill">
                                                    <i className="pi pi-calendar" aria-hidden="true" /> Todo dia {item.dayOfMonth}
                                                </span>
                                            </div>

                                            <h2 id={`recurring-title-${item.uuid}`} className="recurring-card-title">
                                                {item.description}
                                            </h2>

                                            <div className={`recurring-card-amount ${isIncome ? 'recurring-value--income' : 'recurring-value--expense'}`}>
                                                {isIncome ? '+' : '-'} {formatCurrency(Number(item.amount))}
                                            </div>

                                            <div className="recurring-card-meta">
                                                <span className="recurring-meta-chip">
                                                    <i className="pi pi-building" aria-hidden="true" /> {getBankLabel(item.bank)}
                                                </span>
                                                <span className="recurring-meta-chip">
                                                    <i className="pi pi-credit-card" aria-hidden="true" /> {getTransactionTypeLabel(item.transactionType)} · {getPaymentMethodLabel(item.paymentMethod)}
                                                </span>
                                                {item.creditCardUuid && (
                                                    <span className="recurring-meta-chip">
                                                        <i className="pi pi-link" aria-hidden="true" />{' '}
                                                        {findCardName(item.creditCardUuid, item.wallet?.uuid || selectedWalletUuid) || 'Cartão vinculado'}
                                                    </span>
                                                )}
                                                <span className="recurring-meta-chip">
                                                    <i className="pi pi-user" aria-hidden="true" /> {item.responsiblePerson}
                                                </span>
                                            </div>
                                        </div>

                                        <div className="recurring-card-footer">
                                            <button
                                                type="button"
                                                className="recurring-view-btn"
                                                aria-label={`Visualizar ${item.description}`}
                                                onClick={() => setViewingItem(item)}
                                            >
                                                <i className="pi pi-eye" aria-hidden="true" /> Visualizar
                                            </button>
                                            <div className="recurring-card-actions">
                                                <CloneTransactionsButton
                                                    items={[{ uuid: item.uuid, description: item.description }]}
                                                    sourceWalletUuid={item.wallet?.uuid || selectedWalletUuid}
                                                    recurring
                                                    ariaLabel={`Clonar recorrência ${item.description}`}
                                                    className="recurring-icon-btn"
                                                    disabled={saving}
                                                />
                                                <Button
                                                    icon="pi pi-pencil"
                                                    text
                                                    rounded
                                                    className="recurring-icon-btn"
                                                    aria-label={`Editar ${item.description}`}
                                                    disabled={saving}
                                                    onClick={() => openEditor(item)}
                                                />
                                                <Button
                                                    icon="pi pi-trash"
                                                    text
                                                    rounded
                                                    severity="danger"
                                                    className="recurring-delete-btn"
                                                    aria-label={`Excluir ${item.description}`}
                                                    disabled={saving}
                                                    onClick={() => setItemToDelete(item)}
                                                />
                                            </div>
                                        </div>
                                    </article>
                                );
                            })}
                        </div>
                    )}
                </>
            )}

            <Sidebar
                visible={editorVisible}
                position="right"
                className="recurring-editor"
                blockScroll
                header={<h2 id="recurring-editor-title">{editingItem ? 'Editar transação recorrente' : 'Nova transação recorrente'}</h2>}
                aria-labelledby="recurring-editor-title"
                ariaCloseLabel="Fechar painel"
                dismissable={!saving}
                closeOnEscape={!saving}
                showCloseIcon={!saving}
                onHide={closeEditor}
            >
                <form className="recurring-editor-form" onSubmit={handleSave} aria-busy={saving}>
                    <div className="recurring-editor-fields">
                        <div className="recurring-field">
                            <span className="recurring-field-label">Categoria</span>
                            <div className="recurring-choice-grid" role="group" aria-label="Categoria da recorrência">
                                {CATEGORIAS.map(cat => (
                                    <button
                                        key={cat.value}
                                        type="button"
                                        className={`recurring-choice-btn${category === cat.value ? ' recurring-choice-btn--active' : ''}`}
                                        aria-pressed={category === cat.value}
                                        disabled={saving}
                                        onClick={() => handleCategorySelect(cat.value)}
                                    >
                                        <i className={cat.icon} aria-hidden="true" />
                                        <span>{cat.label}</span>
                                    </button>
                                ))}
                            </div>
                            <small className="recurring-field-hint">{getCategoryMeta(category).description}</small>
                        </div>

                        <div className="recurring-field">
                            <label htmlFor="recurring-description" className="recurring-field-label">Descrição</label>
                            <InputText
                                id="recurring-description"
                                name="description"
                                value={description}
                                required
                                autoFocus
                                maxLength={255}
                                disabled={saving}
                                placeholder={category === 'RECURRING_INCOME' ? 'Ex.: Salário, Freelance mensal' : 'Ex.: Aluguel, Internet, Academia'}
                                className="recurring-input"
                                onChange={event => setDescription(event.target.value)}
                            />
                        </div>

                        <div className="recurring-form-row">
                            <div className="recurring-field">
                                <label htmlFor="recurring-amount" className="recurring-field-label">Valor mensal (R$)</label>
                                <input
                                    id="recurring-amount"
                                    name="amount"
                                    type="number"
                                    min="0.01"
                                    step="0.01"
                                    required
                                    disabled={saving}
                                    placeholder="0,00"
                                    className="p-inputtext p-component recurring-input"
                                    value={amount}
                                    onChange={event => setAmount(event.target.value)}
                                />
                            </div>

                            <div className="recurring-field">
                                <label htmlFor="recurring-day" className="recurring-field-label">Dia do mês</label>
                                <input
                                    id="recurring-day"
                                    name="dayOfMonth"
                                    type="number"
                                    min="1"
                                    max="31"
                                    required
                                    disabled={saving}
                                    className="p-inputtext p-component recurring-input"
                                    value={dayOfMonth}
                                    onChange={event => setDayOfMonth(Number(event.target.value))}
                                />
                            </div>
                        </div>

                        <div className="recurring-quick-days" role="group" aria-label="Atalhos de dia do mês">
                            {DIAS_RAPIDOS.map(day => (
                                <button
                                    key={day}
                                    type="button"
                                    className={`recurring-chip-btn${dayOfMonth === day ? ' recurring-chip-btn--active' : ''}`}
                                    disabled={saving}
                                    onClick={() => setDayOfMonth(day)}
                                >
                                    Dia {day}
                                </button>
                            ))}
                        </div>

                        <div className="recurring-field">
                            <span className="recurring-field-label">Banco</span>
                            <div className="recurring-chip-row" role="group" aria-label="Banco">
                                {BANCOS.map(item => (
                                    <button
                                        key={item.value}
                                        type="button"
                                        className={`recurring-chip-btn${bank === item.value ? ' recurring-chip-btn--active' : ''}`}
                                        aria-pressed={bank === item.value}
                                        disabled={saving}
                                        onClick={() => setBank(item.value)}
                                    >
                                        {item.label}
                                    </button>
                                ))}
                            </div>
                        </div>

                        <div className="recurring-form-row">
                            <div className="recurring-field">
                                <span className="recurring-field-label">Tipo</span>
                                <div className="recurring-chip-row" role="group" aria-label="Tipo de transação">
                                    {TIPOS_TRANSACAO.filter(t => validTypes.includes(t.value)).map(item => (
                                        <button
                                            key={item.value}
                                            type="button"
                                            className={`recurring-chip-btn${transactionType === item.value ? ' recurring-chip-btn--active' : ''}`}
                                            aria-pressed={transactionType === item.value}
                                            disabled={saving}
                                            onClick={() => handleTransactionTypeSelect(item.value)}
                                        >
                                            {item.label}
                                        </button>
                                    ))}
                                </div>
                            </div>

                            <div className="recurring-field">
                                <span className="recurring-field-label">Pagamento</span>
                                <div className="recurring-chip-row" role="group" aria-label="Forma de pagamento">
                                    {FORMAS_PAGAMENTO.filter(m => validMethods.includes(m.value)).map(item => (
                                        <button
                                            key={item.value}
                                            type="button"
                                            className={`recurring-chip-btn${paymentMethod === item.value ? ' recurring-chip-btn--active' : ''}`}
                                            aria-pressed={paymentMethod === item.value}
                                            disabled={saving}
                                            onClick={() => handlePaymentMethodSelect(item.value)}
                                        >
                                            {item.label}
                                        </button>
                                    ))}
                                </div>
                            </div>
                        </div>

                        {category === 'NON_NEGOTIABLE_LUXURY' &&
                            transactionType === 'CREDIT' &&
                            paymentMethod === 'CARD' &&
                            formWalletCards.length > 0 && (
                                <div className="recurring-field">
                                    <label htmlFor="recurring-credit-card" className="recurring-field-label">
                                        Cartão de crédito (opcional)
                                    </label>
                                    <select
                                        id="recurring-credit-card"
                                        className="recurring-select"
                                        value={creditCardUuid}
                                        disabled={saving}
                                        onChange={event => {
                                            const nextCardUuid = event.target.value;
                                            setCreditCardUuid(nextCardUuid);
                                            const matchedCard = formWalletCards.find(c => c.uuid === nextCardUuid);
                                            if (matchedCard) {
                                                setBank(matchedCard.bank);
                                            }
                                        }}
                                    >
                                        <option value="">Sem cartão vinculado</option>
                                        {formWalletCards.map(card => (
                                            <option key={card.uuid} value={card.uuid}>
                                                {card.name} ({getBankLabel(card.bank)})
                                            </option>
                                        ))}
                                    </select>
                                    <small className="recurring-field-hint">
                                        Associar a um cartão vincula a recorrência e seus lançamentos atuais e futuros à fatura do cartão.
                                    </small>
                                </div>
                            )}

                        <div className="recurring-field">
                            <label htmlFor="recurring-responsible" className="recurring-field-label">Responsável</label>
                            <InputText
                                id="recurring-responsible"
                                name="responsiblePerson"
                                value={responsiblePerson}
                                required
                                maxLength={255}
                                disabled={saving}
                                placeholder="Ex.: Wilson"
                                className="recurring-input"
                                onChange={event => setResponsiblePerson(event.target.value)}
                            />
                        </div>

                        {carteiras.length > 1 && (
                            <div className="recurring-field">
                                <label htmlFor="recurring-wallet" className="recurring-field-label">Carteira</label>
                                <select
                                    id="recurring-wallet"
                                    className="recurring-select"
                                    value={formWalletUuid}
                                    disabled={saving || Boolean(editingItem)}
                                    onChange={event => {
                                        setFormWalletUuid(event.target.value);
                                        setCreditCardUuid('');
                                    }}
                                >
                                    {carteiras.map(wallet => (
                                        <option key={wallet.uuid} value={wallet.uuid}>
                                            {wallet.name}
                                        </option>
                                    ))}
                                </select>
                                {editingItem && (
                                    <small className="recurring-field-hint">
                                        A carteira de uma recorrência não pode ser alterada após o cadastro.
                                    </small>
                                )}
                            </div>
                        )}

                        {(formError || error) && (
                            <p role="alert" className="recurring-error">{formError || error}</p>
                        )}
                    </div>

                    <div className="recurring-editor-actions">
                        <Button
                            label="Cancelar"
                            type="button"
                            outlined
                            severity="secondary"
                            disabled={saving}
                            onClick={closeEditor}
                        />
                        <Button
                            label={editingItem ? 'Salvar alterações' : 'Criar recorrente'}
                            type="submit"
                            icon="pi pi-check"
                            loading={saving}
                            disabled={saving}
                        />
                    </div>
                </form>
            </Sidebar>

            <Dialog
                visible={Boolean(viewingItem)}
                header={viewingItem?.description || 'Detalhes da transação recorrente'}
                className="recurring-detail-dialog"
                modal
                onHide={() => setViewingItem(null)}
            >
                {viewingItem && (
                    <div className="recurring-detail">
                        <div className="recurring-detail-hero">
                            <span className={`recurring-badge recurring-badge--${viewingItem.category.toLowerCase()}`}>
                                <i className={getCategoryMeta(viewingItem.category).icon} aria-hidden="true" />{' '}
                                {getCategoryMeta(viewingItem.category).label}
                            </span>
                            <div className={`recurring-detail-amount ${viewingItem.category === 'RECURRING_INCOME' || viewingItem.income ? 'recurring-value--income' : 'recurring-value--expense'}`}>
                                {viewingItem.category === 'RECURRING_INCOME' || viewingItem.income ? '+' : '-'}{' '}
                                {formatCurrency(Number(viewingItem.amount))}
                            </div>
                            <p className="recurring-detail-sync">
                                <i className="pi pi-sync" aria-hidden="true" /> Sincronizada automaticamente todo dia{' '}
                                <strong>{viewingItem.dayOfMonth}</strong> nos meses atuais e futuros.
                            </p>
                        </div>

                        <dl className="recurring-detail-list">
                            <div>
                                <dt>Carteira</dt>
                                <dd>{viewingItem.wallet?.name || selectedWallet?.name || '—'}</dd>
                            </div>
                            <div>
                                <dt>Banco</dt>
                                <dd>{getBankLabel(viewingItem.bank)}</dd>
                            </div>
                            <div>
                                <dt>Tipo</dt>
                                <dd>{getTransactionTypeLabel(viewingItem.transactionType)}</dd>
                            </div>
                            <div>
                                <dt>Forma de pagamento</dt>
                                <dd>{getPaymentMethodLabel(viewingItem.paymentMethod)}</dd>
                            </div>
                            {viewingItem.creditCardUuid && (
                                <div>
                                    <dt>Cartão de crédito</dt>
                                    <dd>{findCardName(viewingItem.creditCardUuid, viewingItem.wallet?.uuid || selectedWalletUuid) || 'Cartão vinculado'}</dd>
                                </div>
                            )}
                            <div>
                                <dt>Responsável</dt>
                                <dd>{viewingItem.responsiblePerson}</dd>
                            </div>
                            <div>
                                <dt>Natureza</dt>
                                <dd>{viewingItem.category === 'RECURRING_INCOME' || viewingItem.income ? 'Receita' : 'Despesa'}</dd>
                            </div>
                        </dl>

                        <div className="recurring-detail-actions">
                            <Button
                                label="Excluir"
                                icon="pi pi-trash"
                                outlined
                                severity="danger"
                                onClick={() => setItemToDelete(viewingItem)}
                            />
                            <Button
                                label="Editar"
                                icon="pi pi-pencil"
                                onClick={() => {
                                    const target = viewingItem;
                                    setViewingItem(null);
                                    openEditor(target);
                                }}
                            />
                        </div>
                    </div>
                )}
            </Dialog>

            <ConfirmDeleteDialog
                visible={Boolean(itemToDelete)}
                title="Excluir transação recorrente"
                message={
                    <>
                        Tem certeza que deseja excluir a transação recorrente{' '}
                        <strong>{itemToDelete?.description}</strong>? Ela deixará de ser aplicada nos meses atuais e futuros.
                    </>
                }
                loading={saving}
                onConfirm={confirmDelete}
                onCancel={() => setItemToDelete(null)}
            />
        </section>
    );
};

export default Recorrentes;
