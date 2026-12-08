import React, { useCallback, useEffect, useState } from 'react';
import { Button } from 'primereact/button';
import { Dialog } from 'primereact/dialog';
import { InputText } from 'primereact/inputtext';
import { TabPanel, TabView } from 'primereact/tabview';
import { Link, useNavigate, useParams, useSearchParams } from 'react-router-dom';
import { useAppDispatch, useAppSelector } from '../../redux/hooks';
import { adicionarMes, atualizarCarteira, removerMes } from '../Carteira/carteiraSlice';
import { api, apiErrorMessage } from '../../services/api';
import { Mes as MesDomain } from '../../domain/Mes';
import { Carteira } from '../../domain/Carteira';
import ConfirmDeleteDialog from '../../components/ConfirmDeleteDialog';
import CartoesCreditoTab from '../../components/CartoesCreditoTab';
import FinancialDashboard from '../../components/FinancialDashboard';
import CollapsibleBalance from '../../components/CollapsibleBalance';
import './mes.css';
import './resumo.css';

const monthNames = ['Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
    'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro'];
const englishMonthNames = ['january', 'february', 'march', 'april', 'may', 'june',
    'july', 'august', 'september', 'october', 'november', 'december'];
const normalizeName = (name: string) => name.trim().normalize('NFD').replace(/[\u0300-\u036f]/g, '').toLowerCase();
const monthPosition = (name: string) => {
    const normalized = normalizeName(name);
    const index = monthNames.findIndex((month, index) =>
        normalizeName(month) === normalized || englishMonthNames[index] === normalized
    );
    return index === -1 ? 12 : index;
};

const Mes: React.FC = () => {
    const navigate = useNavigate();
    const dispatch = useAppDispatch();
    const { id } = useParams<{ id: string }>();
    const [searchParams, setSearchParams] = useSearchParams();
    const carteira = useAppSelector(state => state.carteira.carteiras.find(wallet => wallet.uuid === id));
    const meses = carteira?.months || [];
    const currentYear = new Date().getFullYear();
    const years = Array.from(new Set([...meses.map(month => month.year), ...(carteira?.years || []).map(year => year.year)])).sort((a, b) => b - a);
    const requestedYear = Number(searchParams.get('ano'));
    const selectedYear = years.includes(requestedYear) ? requestedYear
        : years.includes(currentYear) ? currentYear : years[0] || currentYear;
    const visibleMonths = meses.filter(month => month.year === selectedYear).sort((a, b) =>
        monthPosition(a.name) - monthPosition(b.name) || a.name.localeCompare(b.name, 'pt-BR')
    );
    const selectedYearUuid = carteira?.years?.find(year => year.year === selectedYear)?.uuid
        || visibleMonths.find(month => month.walletYearUuid)?.walletYearUuid;
    const [financialVersion, setFinancialVersion] = useState(0);
    const [nomeMes, setNomeMes] = useState('');
    const [anoMes, setAnoMes] = useState(String(currentYear));
    const validYear = /^\d{1,4}$/.test(anoMes) && Number(anoMes) >= 1;
    const [dialog, setDialog] = useState(false);
    const [monthToDelete, setMonthToDelete] = useState<MesDomain | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [loading, setLoading] = useState(false);

    const reloadWallet = useCallback(() => {
        if (!id) return;
        api.get<Carteira>(`/api/wallet/${id}`)
            .then(response => { dispatch(atualizarCarteira(response.data)); setFinancialVersion(value => value + 1); })
            .catch(() => { /* keep existing state on background refresh failure */ });
    }, [id, dispatch]);

    useEffect(() => {
        let active = true;
        setLoading(true);
        setError(null);
        setDialog(false);
        setMonthToDelete(null);
        setNomeMes('');
        api.get<Carteira>(`/api/wallet/${id}`)
            .then(response => { if (active) dispatch(atualizarCarteira(response.data)); })
            .catch(error => { if (active) setError(apiErrorMessage(error, 'Não foi possível carregar os meses.')); })
            .finally(() => { if (active) setLoading(false); });
        return () => { active = false; };
    }, [id, dispatch]);

    const openDialog = () => {
        setError(null);
        setNomeMes('');
        setAnoMes(String(selectedYear));
        setDialog(true);
    };

    const saveMonth = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (loading || !nomeMes.trim() || !validYear || !id) return;
        setLoading(true);
        setError(null);
        try {
            const { data } = await api.post<MesDomain>('/api/month', {
                name: nomeMes.trim(),
                year: Number(anoMes),
                wallet: { uuid: id },
            });
            dispatch(adicionarMes({ walletUuid: id, month: data }));
            setFinancialVersion(value => value + 1);
            setSearchParams({ ano: String(data.year) });
            setDialog(false);
            setNomeMes('');
        } catch (error) {
            setError(apiErrorMessage(error, 'Não foi possível criar o mês.'));
        } finally {
            setLoading(false);
        }
    };

    const deleteMonth = async (monthUuid: string) => {
        if (loading || !id) return;
        setLoading(true);
        setError(null);
        try {
            await api.delete(`/api/month/${monthUuid}`);
            dispatch(removerMes({ walletUuid: id, monthUuid }));
            setFinancialVersion(value => value + 1);
        } catch (error) {
            setError(apiErrorMessage(error, 'Não foi possível excluir o mês.'));
        } finally {
            setLoading(false);
        }
    };

    const confirmDeleteMonth = async () => {
        if (!monthToDelete || loading || !id) return;
        await deleteMonth(monthToDelete.uuid);
        setMonthToDelete(null);
    };

    return (
        <section className="month-home" aria-label={carteira ? `Meses da carteira ${carteira.name}` : 'Meses'}>
            <nav className="month-breadcrumb" aria-label="Caminho da carteira">
                <Link to="/carteira">Carteiras</Link>
                <i className="pi pi-angle-right" aria-hidden="true" />
                <span aria-current="page">{carteira?.name || 'Carteira'}</span>
            </nav>
            <header className="month-header">
                <span className="month-header-icon"><i className="pi pi-wallet" aria-hidden="true" /></span>
                <div>
                    <h1>{carteira?.name || 'Carteira'}</h1>
                    <p>Suas finanças, um mês de cada vez.</p>
                </div>
            </header>
            <TabView className="resumo-tabs" scrollable>
                <TabPanel header="Meses" leftIcon="pi pi-calendar">
                    <div className="month-toolbar">
                        <div>
                            <h2 className="month-section-title">Meses por ano</h2>
                            <p className="month-total">{visibleMonths.length} {visibleMonths.length === 1 ? 'mês cadastrado' : 'meses cadastrados'} em {selectedYear}</p>
                        </div>
                        <div className="month-toolbar-actions">
                            <Button label="Recorrentes" icon="pi pi-sync" outlined className="month-recurring-button"
                                disabled={loading || !id} onClick={() => navigate(`/recorrentes?wallet=${id}`)} />
                            <Button label="Novo mês" icon="pi pi-plus" className="month-create-button"
                                disabled={loading} onClick={openDialog} />
                        </div>
                    </div>
                    {loading && <p role="status" className="month-status">Carregando...</p>}
                    {error && !dialog && <p role="alert" className="month-error">{error}</p>}
                    {years.length > 0 && <div className="month-years" role="group" aria-label="Selecionar ano">
                        {years.map(year => <button key={year} type="button" className="month-year-option"
                            aria-pressed={year === selectedYear} aria-controls="month-year-content"
                            onClick={() => setSearchParams({ ano: String(year) })}>
                            {year}
                        </button>)}
                    </div>}
                    <div id="month-year-content">
                        {selectedYearUuid && <CollapsibleBalance key={selectedYearUuid} title={`Balanço do ano ${selectedYear}`}>
                            <FinancialDashboard scope="year" uuid={selectedYearUuid} refreshVersion={financialVersion} />
                        </CollapsibleBalance>}
                        <div className="month-grid" role="region" aria-label={`Meses de ${selectedYear}`} aria-busy={loading}>
                            {visibleMonths.map(month => {
                                const transactionCount = month.transactions?.length || 0;
                                return (
                                    <article className="month-card" key={month.uuid} aria-labelledby={`month-title-${month.uuid}`}>
                                        <div className="month-card-body">
                                            <span className="month-card-icon"><i className="pi pi-calendar" aria-hidden="true" /></span>
                                            <div className="month-card-details">
                                                <h3 id={`month-title-${month.uuid}`} className="month-card-name">{month.name}</h3>
                                                <p className="month-card-meta"><i className="pi pi-list" aria-hidden="true" />
                                                    {transactionCount === 0 ? 'Nenhum lançamento' : `${transactionCount} ${transactionCount === 1 ? 'lançamento' : 'lançamentos'}`}
                                                </p>
                                            </div>
                                        </div>
                                        <div className="month-card-footer">
                                            <Link className="month-access" to={`/resumo/${month.uuid}`} aria-label={`Acessar ${month.name} ${month.year}`}>
                                                Acessar mês <i className="pi pi-arrow-right" aria-hidden="true" />
                                            </Link>
                                            <Button icon="pi pi-trash" text rounded severity="danger" className="month-delete-button"
                                                aria-label={`Excluir ${month.name} ${month.year}`} disabled={loading}
                                                onClick={() => setMonthToDelete(month)} />
                                        </div>
                                    </article>
                                );
                            })}
                        </div>
                    </div>
                    {!loading && !error && meses.length === 0 && <div className="month-empty">
                        <span className="month-empty-icon"><i className="pi pi-calendar" aria-hidden="true" /></span>
                        <h2>Um novo mês para se organizar</h2>
                        <p>Adicione um mês para acompanhar os lançamentos desta carteira.</p>
                        <Button label="Criar mês" icon="pi pi-plus" onClick={openDialog} />
                    </div>}
                </TabPanel>
                <TabPanel header="Cartões de crédito" leftIcon="pi pi-credit-card">
                    {id && <CartoesCreditoTab walletUuid={id} onTransactionsChanged={reloadWallet} />}
                </TabPanel>
            </TabView>
            <Dialog visible={dialog} header="Novo mês" className="month-dialog" modal
                closable={!loading} closeOnEscape={!loading} onHide={() => { if (!loading) setDialog(false); }}>
                <form onSubmit={saveMonth} aria-busy={loading}>
                    <label htmlFor="month-name" className="month-field-label">Nome do mês</label>
                    <InputText id="month-name" value={nomeMes} required autoFocus disabled={loading}
                        placeholder="Ex.: Janeiro" className="month-name-input" list="month-name-options"
                        onChange={event => setNomeMes(event.target.value)} />
                    <datalist id="month-name-options">{monthNames.map(name => <option key={name} value={name} />)}</datalist>
                    <label htmlFor="month-year" className="month-field-label">Ano</label>
                    <InputText id="month-year" type="number" min="1" max="9999" step="1" value={anoMes}
                        required disabled={loading} className="month-name-input"
                        onChange={event => setAnoMes(event.target.value)} />
                    {error && <p role="alert" className="month-error">{error}</p>}
                    <div className="month-dialog-actions">
                        <Button label="Cancelar" type="button" outlined severity="secondary" disabled={loading} onClick={() => setDialog(false)} />
                        <Button label="Criar mês" type="submit" icon="pi pi-check" loading={loading} disabled={loading || !nomeMes.trim() || !validYear} />
                    </div>
                </form>
            </Dialog>
            <ConfirmDeleteDialog
                visible={Boolean(monthToDelete)}
                title="Excluir mês"
                message={<>Tem certeza que deseja excluir o mês <strong>{monthToDelete ? `${monthToDelete.name} ${monthToDelete.year}` : ''}</strong>?</>}
                loading={loading}
                onConfirm={confirmDeleteMonth}
                onCancel={() => setMonthToDelete(null)}
            />
        </section>
    );
};

export default Mes;
