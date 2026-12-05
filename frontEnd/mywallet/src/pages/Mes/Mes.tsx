import React, { useCallback, useEffect, useState } from 'react';
import { Button } from 'primereact/button';
import { Dialog } from 'primereact/dialog';
import { InputText } from 'primereact/inputtext';
import { TabPanel, TabView } from 'primereact/tabview';
import { useNavigate, useParams } from 'react-router-dom';
import { useAppDispatch, useAppSelector } from '../../redux/hooks';
import { adicionarMes, atualizarCarteira, removerMes } from '../Carteira/carteiraSlice';
import { api, apiErrorMessage } from '../../services/api';
import { Mes as MesDomain } from '../../domain/Mes';
import { Carteira } from '../../domain/Carteira';
import ConfirmDeleteDialog from '../../components/ConfirmDeleteDialog';
import CartoesCreditoTab from '../../components/CartoesCreditoTab';
import './mes.css';
import './resumo.css';

const Mes: React.FC = () => {
    const navigate = useNavigate();
    const dispatch = useAppDispatch();
    const { id } = useParams<{ id: string }>();
    const carteira = useAppSelector(state => state.carteira.carteiras.find(wallet => wallet.uuid === id));
    const meses = carteira?.months || [];
    const [nomeMes, setNomeMes] = useState('');
    const [dialog, setDialog] = useState(false);
    const [monthToDelete, setMonthToDelete] = useState<MesDomain | null>(null);
    const [error, setError] = useState<string | null>(null);
    const [loading, setLoading] = useState(false);

    const reloadWallet = useCallback(() => {
        if (!id) return;
        api.get<Carteira>(`/api/wallet/${id}`)
            .then(response => { dispatch(atualizarCarteira(response.data)); })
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
        setDialog(true);
    };

    const saveMonth = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (loading || !nomeMes.trim() || !id) return;
        setLoading(true);
        setError(null);
        try {
            const { data } = await api.post<MesDomain>('/api/month', {
                name: nomeMes.trim(),
                year: new Date().getFullYear(),
                wallet: { uuid: id },
            });
            dispatch(adicionarMes({ walletUuid: id, month: data }));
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
            <TabView className="resumo-tabs">
                <TabPanel header="Meses" leftIcon="pi pi-calendar">
                    <div className="month-toolbar">
                        <span className="month-total">{meses.length} {meses.length === 1 ? 'mês' : 'meses'}</span>
                        <div className="month-toolbar-actions">
                            <Button label="Recorrentes" icon="pi pi-sync" outlined className="month-recurring-button"
                                disabled={loading || !id} onClick={() => navigate(`/recorrentes?wallet=${id}`)} />
                            <Button label="Novo mês" icon="pi pi-plus" className="month-create-button"
                                disabled={loading} onClick={openDialog} />
                        </div>
                    </div>
                    {loading && <p role="status" className="month-status">Carregando...</p>}
                    {error && !dialog && <p role="alert" className="month-error">{error}</p>}
                    <div className="month-grid">
                        {meses.map(month => {
                            const transactionCount = month.transactions?.length || 0;
                            return (
                                <article className="month-card" key={month.uuid} aria-labelledby={`month-title-${month.uuid}`}>
                                    <div className="month-card-body">
                                        <div className="month-card-top">
                                            <span className="month-card-icon"><i className="pi pi-calendar" aria-hidden="true" /></span>
                                            <span className="month-card-year">{month.year}</span>
                                        </div>
                                        <h2 id={`month-title-${month.uuid}`} className="month-card-name">{month.name}</h2>
                                        <p className="month-card-meta"><i className="pi pi-list" aria-hidden="true" />
                                            {transactionCount === 0 ? 'Nenhum lançamento' : `${transactionCount} ${transactionCount === 1 ? 'lançamento' : 'lançamentos'}`}
                                        </p>
                                    </div>
                                    <div className="month-card-footer">
                                        <button type="button" className="month-access" onClick={() => navigate(`/resumo/${month.uuid}`)}>
                                            Acessar mês <i className="pi pi-arrow-right" aria-hidden="true" />
                                        </button>
                                        <Button icon="pi pi-trash" text rounded severity="danger" className="month-delete-button"
                                            aria-label={`Excluir ${month.name} ${month.year}`} disabled={loading}
                                            onClick={() => setMonthToDelete(month)} />
                                    </div>
                                </article>
                            );
                        })}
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
                        placeholder="Ex.: Janeiro" className="month-name-input"
                        onChange={event => setNomeMes(event.target.value)} />
                    {error && <p role="alert" className="month-error">{error}</p>}
                    <div className="month-dialog-actions">
                        <Button label="Cancelar" type="button" outlined severity="secondary" disabled={loading} onClick={() => setDialog(false)} />
                        <Button label="Criar mês" type="submit" icon="pi pi-check" loading={loading} disabled={loading || !nomeMes.trim()} />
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
