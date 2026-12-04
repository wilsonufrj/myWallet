import React, { useEffect, useMemo, useState } from 'react';
import { Button } from 'primereact/button';
import { Sidebar } from 'primereact/sidebar';
import { useAppDispatch, useAppSelector } from '../../redux/hooks';
import { Meta, MetaPayload, PeriodoMeta, StatusMeta } from '../../domain/Meta';
import { criarMeta, deletarMeta, editarMeta, fetchMetas, limparErroMetas } from './metasSlice';
import ConfirmDeleteDialog from '../../components/ConfirmDeleteDialog';
import './metas.css';

type AbaFiltro = 'ALL' | PeriodoMeta;

const PERIODOS: { value: PeriodoMeta; label: string; shortLabel: string; months?: string }[] = [
    { value: 'ANNUAL', label: 'Meta anual', shortLabel: 'Anual', months: 'Ano inteiro (Jan–Dez)' },
    { value: 'Q1', label: '1º Trimestre', shortLabel: '1º Tri', months: 'Jan · Fev · Mar' },
    { value: 'Q2', label: '2º Trimestre', shortLabel: '2º Tri', months: 'Abr · Mai · Jun' },
    { value: 'Q3', label: '3º Trimestre', shortLabel: '3º Tri', months: 'Jul · Ago · Set' },
    { value: 'Q4', label: '4º Trimestre', shortLabel: '4º Tri', months: 'Out · Nov · Dez' },
];

const TRIMESTRES = PERIODOS.filter(item => item.value !== 'ANNUAL');

const STATUS_LABELS: Record<StatusMeta, string> = {
    NOT_STARTED: 'Não iniciada',
    IN_PROGRESS: 'Em andamento',
    COMPLETED: 'Concluída',
};

const currencyFormatter = new Intl.NumberFormat('pt-BR', {
    style: 'currency',
    currency: 'BRL',
});

function formatCurrency(value: number): string {
    return currencyFormatter.format(Number.isFinite(value) ? value : 0);
}

function calculateProgress(currentAmount: number, targetAmount: number, status: StatusMeta): number {
    if (status === 'COMPLETED' && targetAmount <= 0) return 100;
    if (targetAmount <= 0) return 0;
    return Math.min(100, Math.max(0, Math.round((currentAmount / targetAmount) * 100)));
}

function periodShortLabel(period: PeriodoMeta): string {
    return PERIODOS.find(item => item.value === period)?.shortLabel || period;
}

const Metas: React.FC = () => {
    const dispatch = useAppDispatch();
    const { metas, loading, error } = useAppSelector(state => state.metas);
    const carteiras = useAppSelector(state => state.carteira.carteiras);

    const [selectedYear, setSelectedYear] = useState<number>(() => new Date().getFullYear());
    const [activeTab, setActiveTab] = useState<AbaFiltro>('ALL');
    const [walletFilter, setWalletFilter] = useState<string>('ALL');

    const [editorVisible, setEditorVisible] = useState(false);
    const [editingGoal, setEditingGoal] = useState<Meta | null>(null);
    const [title, setTitle] = useState('');
    const [description, setDescription] = useState('');
    const [year, setYear] = useState<number>(selectedYear);
    const [period, setPeriod] = useState<PeriodoMeta>('ANNUAL');
    const [targetAmount, setTargetAmount] = useState('');
    const [currentAmount, setCurrentAmount] = useState('0');
    const [status, setStatus] = useState<StatusMeta>('NOT_STARTED');
    const [walletUuid, setWalletUuid] = useState<string>('');
    const [formError, setFormError] = useState<string | null>(null);

    const [goalToDelete, setGoalToDelete] = useState<Meta | null>(null);

    useEffect(() => {
        dispatch(fetchMetas(selectedYear));
    }, [dispatch, selectedYear]);

    const filteredMetas = useMemo(() => {
        return metas.filter(meta => {
            if (meta.year !== selectedYear) return false;
            if (walletFilter === 'GENERAL') return !meta.walletUuid;
            if (walletFilter !== 'ALL') return meta.walletUuid === walletFilter;
            return true;
        });
    }, [metas, selectedYear, walletFilter]);

    const annualGoals = useMemo(
        () => filteredMetas.filter(meta => meta.period === 'ANNUAL'),
        [filteredMetas]
    );

    const quarterlyGoals = useMemo(() => {
        const grouped: Record<Exclude<PeriodoMeta, 'ANNUAL'>, Meta[]> = {
            Q1: [],
            Q2: [],
            Q3: [],
            Q4: [],
        };
        filteredMetas.forEach(meta => {
            if (meta.period !== 'ANNUAL') {
                grouped[meta.period].push(meta);
            }
        });
        return grouped;
    }, [filteredMetas]);

    const summary = useMemo(() => {
        const totalTarget = filteredMetas.reduce((acc, item) => acc + Number(item.targetAmount || 0), 0);
        const totalCurrent = filteredMetas.reduce((acc, item) => acc + Number(item.currentAmount || 0), 0);
        const completedCount = filteredMetas.filter(item => item.status === 'COMPLETED').length;
        const progress = totalTarget > 0 ? Math.min(100, Math.round((totalCurrent / totalTarget) * 100)) : 0;
        return { totalTarget, totalCurrent, completedCount, totalCount: filteredMetas.length, progress };
    }, [filteredMetas]);

    const openEditor = (goal: Meta | null = null, defaultPeriod: PeriodoMeta = 'ANNUAL') => {
        dispatch(limparErroMetas());
        setFormError(null);
        setEditingGoal(goal);
        if (goal) {
            setTitle(goal.title);
            setDescription(goal.description || '');
            setYear(goal.year);
            setPeriod(goal.period);
            setTargetAmount(String(goal.targetAmount));
            setCurrentAmount(String(goal.currentAmount));
            setStatus(goal.status);
            setWalletUuid(goal.walletUuid || '');
        } else {
            setTitle('');
            setDescription('');
            setYear(selectedYear);
            setPeriod(defaultPeriod);
            setTargetAmount('');
            setCurrentAmount('0');
            setStatus('NOT_STARTED');
            setWalletUuid(walletFilter !== 'ALL' && walletFilter !== 'GENERAL' ? walletFilter : '');
        }
        setEditorVisible(true);
    };

    const closeEditor = () => {
        if (loading) return;
        setEditorVisible(false);
        setFormError(null);
        dispatch(limparErroMetas());
    };

    const handleSave = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (loading) return;

        const trimmedTitle = title.trim();
        const parsedTarget = Number(targetAmount);
        const parsedCurrent = currentAmount === '' ? 0 : Number(currentAmount);

        if (!trimmedTitle) {
            setFormError('Informe um título para a meta.');
            return;
        }
        if (!Number.isFinite(parsedTarget) || parsedTarget < 0) {
            setFormError('Informe um valor alvo válido (maior ou igual a zero).');
            return;
        }
        if (!Number.isFinite(parsedCurrent) || parsedCurrent < 0) {
            setFormError('Informe um valor atual válido (maior ou igual a zero).');
            return;
        }

        setFormError(null);
        const payload: MetaPayload = {
            title: trimmedTitle,
            description: description.trim() ? description.trim() : null,
            year,
            period,
            targetAmount: parsedTarget,
            currentAmount: parsedCurrent,
            status,
            walletUuid: walletUuid || null,
        };

        const result = editingGoal
            ? await dispatch(editarMeta({ uuid: editingGoal.uuid, payload }))
            : await dispatch(criarMeta(payload));

        if (criarMeta.fulfilled.match(result) || editarMeta.fulfilled.match(result)) {
            setEditorVisible(false);
            setEditingGoal(null);
            if (year !== selectedYear) {
                setSelectedYear(year);
            }
        }
    };

    const confirmDelete = async () => {
        if (!goalToDelete || loading) return;
        await dispatch(deletarMeta(goalToDelete.uuid));
        setGoalToDelete(null);
    };

    const renderGoalCard = (goal: Meta) => {
        const progress = calculateProgress(Number(goal.currentAmount), Number(goal.targetAmount), goal.status);
        const statusClass = `goals-badge--${goal.status.toLowerCase()}`;

        return (
            <article className="goals-card" key={goal.uuid} aria-labelledby={`goal-title-${goal.uuid}`}>
                <div className="goals-card-body">
                    <div className="goals-card-badges">
                        <span className="goals-badge goals-badge--period">{periodShortLabel(goal.period)}</span>
                        <span className={`goals-badge ${statusClass}`}>{STATUS_LABELS[goal.status]}</span>
                        {goal.walletName && (
                            <span className="goals-badge goals-badge--wallet">
                                <i className="pi pi-wallet" aria-hidden="true" /> {goal.walletName}
                            </span>
                        )}
                    </div>
                    <h3 id={`goal-title-${goal.uuid}`} className="goals-card-title">{goal.title}</h3>
                    {goal.description && <p className="goals-card-description">{goal.description}</p>}
                    <div className="goals-amounts">
                        <span className="goals-amount-current">{formatCurrency(Number(goal.currentAmount))}</span>
                        <span className="goals-amount-target">de {formatCurrency(Number(goal.targetAmount))}</span>
                    </div>
                    <div
                        className="goals-progress-track"
                        role="progressbar"
                        aria-valuenow={progress}
                        aria-valuemin={0}
                        aria-valuemax={100}
                        aria-label={`Progresso de ${goal.title}`}
                    >
                        <div
                            className={`goals-progress-fill${goal.status === 'COMPLETED' ? ' goals-progress-fill--completed' : ''}`}
                            style={{ width: `${progress}%` }}
                        />
                    </div>
                    <div className="goals-progress-percent">{progress}%</div>
                </div>
                <div className="goals-card-footer">
                    <span className="goals-summary-hint">{goal.year}</span>
                    <div className="goals-card-actions">
                        <Button
                            label="Editar"
                            icon="pi pi-pencil"
                            text
                            size="small"
                            aria-label={`Editar meta ${goal.title}`}
                            disabled={loading}
                            onClick={() => openEditor(goal)}
                        />
                        <Button
                            icon="pi pi-trash"
                            text
                            rounded
                            severity="danger"
                            aria-label={`Excluir meta ${goal.title}`}
                            disabled={loading}
                            onClick={() => setGoalToDelete(goal)}
                        />
                    </div>
                </div>
            </article>
        );
    };

    const countByTab = (tab: AbaFiltro): number => {
        if (tab === 'ALL') return filteredMetas.length;
        if (tab === 'ANNUAL') return annualGoals.length;
        return quarterlyGoals[tab].length;
    };

    return (
        <section className="goals-page" aria-label="Planejamento de metas">
            <header className="goals-header">
                <div className="goals-title-group">
                    <h1>Planejamento de metas</h1>
                    <p className="goals-subtitle">
                        Organize suas metas financeiras para o ano de {selectedYear} e acompanhe cada trimestre.
                    </p>
                </div>
                <div className="goals-controls">
                    <div className="goals-year-switcher" role="group" aria-label="Selecionar ano">
                        <button
                            type="button"
                            className="goals-year-btn"
                            aria-label="Ano anterior"
                            disabled={loading || selectedYear <= 2000}
                            onClick={() => setSelectedYear(prev => prev - 1)}
                        >
                            <i className="pi pi-chevron-left" aria-hidden="true" />
                        </button>
                        <span className="goals-year-value" aria-live="polite">{selectedYear}</span>
                        <button
                            type="button"
                            className="goals-year-btn"
                            aria-label="Próximo ano"
                            disabled={loading || selectedYear >= 2100}
                            onClick={() => setSelectedYear(prev => prev + 1)}
                        >
                            <i className="pi pi-chevron-right" aria-hidden="true" />
                        </button>
                    </div>
                    <select
                        aria-label="Filtrar por carteira"
                        className="goals-wallet-filter"
                        value={walletFilter}
                        onChange={event => setWalletFilter(event.target.value)}
                    >
                        <option value="ALL">Todas as carteiras</option>
                        <option value="GENERAL">Somente metas gerais</option>
                        {carteiras.map(wallet => (
                            <option key={wallet.uuid} value={wallet.uuid}>{wallet.name}</option>
                        ))}
                    </select>
                    <Button
                        label="Nova meta"
                        icon="pi pi-plus"
                        className="goals-create-button"
                        disabled={loading}
                        onClick={() => openEditor(null, activeTab === 'ALL' ? 'ANNUAL' : activeTab)}
                    />
                </div>
            </header>

            <div className="goals-summary-grid">
                <div className="goals-summary-card">
                    <div className="goals-summary-label">
                        <i className="pi pi-flag" aria-hidden="true" /> Total planejado ({selectedYear})
                    </div>
                    <div className="goals-summary-value">{formatCurrency(summary.totalTarget)}</div>
                    <p className="goals-summary-hint">
                        {summary.totalCount} {summary.totalCount === 1 ? 'meta cadastrada' : 'metas cadastradas'}
                    </p>
                </div>
                <div className="goals-summary-card">
                    <div className="goals-summary-label">
                        <i className="pi pi-chart-line" aria-hidden="true" /> Valor alcançado
                    </div>
                    <div className="goals-summary-value">{formatCurrency(summary.totalCurrent)}</div>
                    <p className="goals-summary-hint">{summary.progress}% da meta global</p>
                </div>
                <div className="goals-summary-card">
                    <div className="goals-summary-label">
                        <i className="pi pi-check-circle" aria-hidden="true" /> Concluídas
                    </div>
                    <div className="goals-summary-value">
                        {summary.completedCount} / {summary.totalCount}
                    </div>
                    <div className="goals-progress-track" style={{ marginTop: '.55rem' }}>
                        <div className="goals-progress-fill" style={{ width: `${summary.progress}%` }} />
                    </div>
                </div>
            </div>

            <div className="goals-tabs" role="tablist" aria-label="Filtrar metas por período">
                <button
                    type="button"
                    role="tab"
                    aria-selected={activeTab === 'ALL'}
                    className={`goals-tab${activeTab === 'ALL' ? ' goals-tab--active' : ''}`}
                    onClick={() => setActiveTab('ALL')}
                >
                    Visão geral <span className="goals-tab-count">{countByTab('ALL')}</span>
                </button>
                {PERIODOS.map(item => (
                    <button
                        type="button"
                        role="tab"
                        key={item.value}
                        aria-selected={activeTab === item.value}
                        className={`goals-tab${activeTab === item.value ? ' goals-tab--active' : ''}`}
                        onClick={() => setActiveTab(item.value)}
                    >
                        {item.value === 'ANNUAL' ? 'Anual' : item.label}
                        <span className="goals-tab-count">{countByTab(item.value)}</span>
                    </button>
                ))}
            </div>

            {loading && <p role="status" className="goals-status">Carregando metas...</p>}
            {error && !editorVisible && <p role="alert" className="goals-error">{error}</p>}

            {(activeTab === 'ALL' || activeTab === 'ANNUAL') && (
                <section className="goals-section" aria-label="Metas anuais">
                    <div className="goals-section-header">
                        <div className="goals-section-title-group">
                            <h2 className="goals-section-title">Metas anuais ({selectedYear})</h2>
                            <span className="goals-section-subtitle">Objetivos para o ano inteiro</span>
                        </div>
                        <button
                            type="button"
                            className="goals-quick-add"
                            disabled={loading}
                            onClick={() => openEditor(null, 'ANNUAL')}
                        >
                            <i className="pi pi-plus" aria-hidden="true" /> Adicionar meta anual
                        </button>
                    </div>
                    {annualGoals.length > 0 ? (
                        <div className="goals-grid">{annualGoals.map(renderGoalCard)}</div>
                    ) : (
                        <div className="goals-empty-inline">
                            Nenhuma meta anual cadastrada para {selectedYear}.
                        </div>
                    )}
                </section>
            )}

            {activeTab === 'ALL' && (
                <section className="goals-section" aria-label="Metas trimestrais">
                    <div className="goals-section-header">
                        <div className="goals-section-title-group">
                            <h2 className="goals-section-title">Planejamento trimestral</h2>
                            <span className="goals-section-subtitle">Acompanhamento de Q1 a Q4</span>
                        </div>
                    </div>
                    <div className="goals-quarters-grid">
                        {TRIMESTRES.map(quarter => {
                            const items = quarterlyGoals[quarter.value as Exclude<PeriodoMeta, 'ANNUAL'>];
                            const qTarget = items.reduce((acc, item) => acc + Number(item.targetAmount || 0), 0);
                            const qCurrent = items.reduce((acc, item) => acc + Number(item.currentAmount || 0), 0);
                            const qProgress = qTarget > 0 ? Math.min(100, Math.round((qCurrent / qTarget) * 100)) : 0;

                            return (
                                <div className="goals-quarter-panel" key={quarter.value}>
                                    <div className="goals-quarter-top">
                                        <div>
                                            <h3 className="goals-quarter-name">{quarter.label}</h3>
                                            <p className="goals-quarter-months">{quarter.months}</p>
                                        </div>
                                        <button
                                            type="button"
                                            className="goals-quick-add"
                                            aria-label={`Nova meta no ${quarter.label}`}
                                            disabled={loading}
                                            onClick={() => openEditor(null, quarter.value)}
                                        >
                                            <i className="pi pi-plus" aria-hidden="true" /> Nova
                                        </button>
                                    </div>
                                    <div className="goals-quarter-progress">
                                        <div className="goals-quarter-progress-meta">
                                            <span>{formatCurrency(qCurrent)} / {formatCurrency(qTarget)}</span>
                                            <span>{qProgress}%</span>
                                        </div>
                                        <div className="goals-progress-track">
                                            <div className="goals-progress-fill" style={{ width: `${qProgress}%` }} />
                                        </div>
                                    </div>
                                    <div className="goals-quarter-list">
                                        {items.length > 0 ? (
                                            items.map(renderGoalCard)
                                        ) : (
                                            <div className="goals-empty-inline">
                                                Sem metas no {quarter.label.toLowerCase()}.
                                            </div>
                                        )}
                                    </div>
                                </div>
                            );
                        })}
                    </div>
                </section>
            )}

            {activeTab !== 'ALL' && activeTab !== 'ANNUAL' && (
                <section className="goals-section" aria-label={`Metas do ${periodShortLabel(activeTab)}`}>
                    <div className="goals-section-header">
                        <div className="goals-section-title-group">
                            <h2 className="goals-section-title">
                                {PERIODOS.find(item => item.value === activeTab)?.label} ({selectedYear})
                            </h2>
                            <span className="goals-section-subtitle">
                                {PERIODOS.find(item => item.value === activeTab)?.months}
                            </span>
                        </div>
                        <button
                            type="button"
                            className="goals-quick-add"
                            disabled={loading}
                            onClick={() => openEditor(null, activeTab)}
                        >
                            <i className="pi pi-plus" aria-hidden="true" /> Adicionar meta
                        </button>
                    </div>
                    {quarterlyGoals[activeTab].length > 0 ? (
                        <div className="goals-grid">{quarterlyGoals[activeTab].map(renderGoalCard)}</div>
                    ) : (
                        <div className="goals-empty-inline">
                            Nenhuma meta cadastrada para este trimestre em {selectedYear}.
                        </div>
                    )}
                </section>
            )}

            <Sidebar
                visible={editorVisible}
                position="right"
                className="goals-editor"
                blockScroll
                header={<h2 id="goal-editor-title">{editingGoal ? 'Editar meta' : 'Nova meta'}</h2>}
                aria-labelledby="goal-editor-title"
                ariaCloseLabel="Fechar painel"
                dismissable={!loading}
                closeOnEscape={!loading}
                showCloseIcon={!loading}
                onHide={closeEditor}
            >
                <form className="goals-editor-form" onSubmit={handleSave}>
                    <div className="goals-editor-fields">
                        {(formError || error) && <p role="alert" className="goals-error">{formError || error}</p>}

                        <div>
                            <label className="goals-field-label" htmlFor="goal-title-input">Título da meta</label>
                            <input
                                id="goal-title-input"
                                type="text"
                                className="goals-input"
                                value={title}
                                maxLength={255}
                                placeholder="Ex.: Reserva de emergência"
                                onChange={event => setTitle(event.target.value)}
                                required
                            />
                        </div>

                        <div>
                            <label className="goals-field-label" htmlFor="goal-description-input">Descrição (opcional)</label>
                            <textarea
                                id="goal-description-input"
                                className="goals-textarea"
                                value={description}
                                maxLength={1000}
                                placeholder="Detalhes ou estratégia para alcançar esta meta"
                                onChange={event => setDescription(event.target.value)}
                            />
                        </div>

                        <div className="goals-field-row">
                            <div>
                                <label className="goals-field-label" htmlFor="goal-year-input">Ano</label>
                                <input
                                    id="goal-year-input"
                                    type="number"
                                    min={2000}
                                    max={2100}
                                    className="goals-input"
                                    value={year}
                                    onChange={event => setYear(Number(event.target.value))}
                                    required
                                />
                            </div>
                            <div>
                                <label className="goals-field-label" htmlFor="goal-period-select">Período</label>
                                <select
                                    id="goal-period-select"
                                    className="goals-select"
                                    value={period}
                                    onChange={event => setPeriod(event.target.value as PeriodoMeta)}
                                >
                                    {PERIODOS.map(item => (
                                        <option key={item.value} value={item.value}>
                                            {item.label}
                                        </option>
                                    ))}
                                </select>
                            </div>
                        </div>

                        <div className="goals-field-row">
                            <div>
                                <label className="goals-field-label" htmlFor="goal-target-input">Valor alvo (R$)</label>
                                <input
                                    id="goal-target-input"
                                    type="number"
                                    min={0}
                                    step="0.01"
                                    className="goals-input"
                                    value={targetAmount}
                                    placeholder="0,00"
                                    onChange={event => setTargetAmount(event.target.value)}
                                    required
                                />
                            </div>
                            <div>
                                <label className="goals-field-label" htmlFor="goal-current-input">Valor atual (R$)</label>
                                <input
                                    id="goal-current-input"
                                    type="number"
                                    min={0}
                                    step="0.01"
                                    className="goals-input"
                                    value={currentAmount}
                                    placeholder="0,00"
                                    onChange={event => setCurrentAmount(event.target.value)}
                                    required
                                />
                            </div>
                        </div>

                        <div className="goals-field-row">
                            <div>
                                <label className="goals-field-label" htmlFor="goal-status-select">Status</label>
                                <select
                                    id="goal-status-select"
                                    className="goals-select"
                                    value={status}
                                    onChange={event => setStatus(event.target.value as StatusMeta)}
                                >
                                    <option value="NOT_STARTED">Não iniciada</option>
                                    <option value="IN_PROGRESS">Em andamento</option>
                                    <option value="COMPLETED">Concluída</option>
                                </select>
                            </div>
                            <div>
                                <label className="goals-field-label" htmlFor="goal-wallet-select">Carteira (opcional)</label>
                                <select
                                    id="goal-wallet-select"
                                    className="goals-select"
                                    value={walletUuid}
                                    onChange={event => setWalletUuid(event.target.value)}
                                >
                                    <option value="">Geral (sem carteira)</option>
                                    {carteiras.map(wallet => (
                                        <option key={wallet.uuid} value={wallet.uuid}>{wallet.name}</option>
                                    ))}
                                </select>
                            </div>
                        </div>
                    </div>

                    <div className="goals-editor-actions">
                        <Button
                            label="Cancelar"
                            type="button"
                            outlined
                            severity="secondary"
                            disabled={loading}
                            onClick={closeEditor}
                        />
                        <Button
                            label={editingGoal ? 'Salvar alterações' : 'Criar meta'}
                            type="submit"
                            icon="pi pi-check"
                            loading={loading}
                            disabled={loading}
                        />
                    </div>
                </form>
            </Sidebar>

            <ConfirmDeleteDialog
                visible={goalToDelete !== null}
                title="Excluir meta"
                message={
                    <>
                        Tem certeza que deseja excluir a meta <strong>{goalToDelete?.title}</strong>?
                    </>
                }
                loading={loading}
                onConfirm={confirmDelete}
                onCancel={() => setGoalToDelete(null)}
            />
        </section>
    );
};

export default Metas;
