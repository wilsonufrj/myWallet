import React, { useState } from 'react';
import { Button } from 'primereact/button';
import { Sidebar } from 'primereact/sidebar';
import { InputText } from 'primereact/inputtext';
import { useNavigate } from 'react-router-dom';
import { useAppDispatch, useAppSelector } from '../../redux/hooks';
import { Carteira as Wallet } from '../../domain/Carteira';
import { criarCarteira, deletarCarteira, editarCarteira, limparErroCarteira } from './carteiraSlice';
import ConfirmDeleteDialog from '../../components/ConfirmDeleteDialog';
import './carteira.css';

const Carteira: React.FC = () => {
    const dispatch = useAppDispatch();
    const navigate = useNavigate();
    const { carteiras, loading, error } = useAppSelector(state => state.carteira);
    const [editorVisible, setEditorVisible] = useState(false);
    const [editingWallet, setEditingWallet] = useState<Wallet | null>(null);
    const [nomeCarteira, setNomeCarteira] = useState('');
    const [walletToDelete, setWalletToDelete] = useState<Wallet | null>(null);

    const openEditor = (wallet: Wallet | null = null) => {
        dispatch(limparErroCarteira());
        setEditingWallet(wallet);
        setNomeCarteira(wallet?.name || '');
        setEditorVisible(true);
    };

    const closeEditor = () => {
        if (loading) return;
        setEditorVisible(false);
        dispatch(limparErroCarteira());
    };

    const saveWallet = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        const name = nomeCarteira.trim();
        if (!name || loading || (editingWallet && name === editingWallet.name)) return;
        const result = editingWallet
            ? await dispatch(editarCarteira({ uuid: editingWallet.uuid, name }))
            : await dispatch(criarCarteira({ name }));
        if (editarCarteira.fulfilled.match(result) || criarCarteira.fulfilled.match(result)) {
            setEditorVisible(false);
            setNomeCarteira('');
            setEditingWallet(null);
        }
    };

    const confirmDeleteWallet = async () => {
        if (!walletToDelete || loading) return;
        await dispatch(deletarCarteira(walletToDelete.uuid));
        setWalletToDelete(null);
    };

    return (
        <section className="wallet-home" aria-label="Carteiras">
            <div className="wallet-toolbar">
                <span className="wallet-total">{carteiras.length} {carteiras.length === 1 ? 'carteira' : 'carteiras'}</span>
                <Button label="Nova carteira" icon="pi pi-plus" className="wallet-create-button"
                    aria-label="Adicionar carteira" disabled={loading} onClick={() => openEditor()} />
            </div>
            {loading && <p role="status" className="wallet-status">Carregando...</p>}
            {error && !editorVisible && <p role="alert" className="wallet-error">{error}</p>}
            <div className="wallet-grid">
                {carteiras.map(wallet => {
                    const monthCount = wallet.months?.length || 0;
                    return (
                        <article className="wallet-card" key={wallet.uuid} aria-labelledby={`wallet-title-${wallet.uuid}`}>
                            <div className="wallet-card-body">
                                <div className="wallet-card-top">
                                    <span className="wallet-card-icon"><i className="pi pi-wallet" aria-hidden="true" /></span>
                                    <Button label="Editar" icon="pi pi-pencil" text className="wallet-edit-button"
                                        aria-label={`Editar ${wallet.name}`} disabled={loading} onClick={() => openEditor(wallet)} />
                                </div>
                                <h2 id={`wallet-title-${wallet.uuid}`} className="wallet-card-name">{wallet.name}</h2>
                                <p className="wallet-card-meta"><i className="pi pi-calendar" aria-hidden="true" />
                                    {monthCount === 0 ? 'Nenhum mês cadastrado' : `${monthCount} ${monthCount === 1 ? 'mês cadastrado' : 'meses cadastrados'}`}
                                </p>
                            </div>
                            <div className="wallet-card-footer">
                                <button type="button" className="wallet-access" onClick={() => navigate(`/mes/${wallet.uuid}`)}>
                                    Acessar carteira <i className="pi pi-arrow-right" aria-hidden="true" />
                                </button>
                                <Button icon="pi pi-trash" text rounded severity="danger" className="wallet-delete-button"
                                    aria-label={`Excluir ${wallet.name}`} disabled={loading}
                                    onClick={() => setWalletToDelete(wallet)} />
                            </div>
                        </article>
                    );
                })}
            </div>
            {!loading && !error && carteiras.length === 0 && <div className="wallet-empty">
                <span className="wallet-empty-icon"><i className="pi pi-wallet" aria-hidden="true" /></span>
                <h2>Sua primeira carteira começa aqui</h2>
                <p>Crie uma carteira e organize suas finanças mês a mês.</p>
                <Button label="Criar carteira" icon="pi pi-plus" onClick={() => openEditor()} />
            </div>}
            <Sidebar visible={editorVisible} position="right" className="wallet-editor" blockScroll
                header={<h2 id="wallet-editor-title">{editingWallet ? 'Editar carteira' : 'Nova carteira'}</h2>}
                aria-labelledby="wallet-editor-title" ariaCloseLabel="Fechar painel"
                dismissable={!loading} closeOnEscape={!loading} showCloseIcon={!loading} onHide={closeEditor}>
                <form className="wallet-editor-form" onSubmit={saveWallet} aria-busy={loading}>
                    <div className="wallet-editor-fields">
                        <div className="wallet-editor-intro">
                            <span className="wallet-card-icon"><i className="pi pi-wallet" aria-hidden="true" /></span>
                            <p>{editingWallet ? 'Atualize o nome da sua carteira.' : 'Um novo espaço para organizar suas finanças.'}</p>
                        </div>
                        <label htmlFor="wallet-name" className="wallet-field-label">Nome da carteira</label>
                        <InputText id="wallet-name" name="name" value={nomeCarteira} required autoFocus disabled={loading}
                            className="wallet-name-input" placeholder="Ex.: Dia a dia, Casa, Viagens"
                            aria-invalid={Boolean(error)} aria-describedby={error ? 'wallet-editor-error' : undefined}
                            onChange={event => setNomeCarteira(event.target.value)} />
                        {editingWallet && <div className="wallet-editor-summary">
                            <i className="pi pi-calendar" aria-hidden="true" />
                            <span>Meses cadastrados</span><strong>{editingWallet.months?.length || 0}</strong>
                        </div>}
                        {error && <p id="wallet-editor-error" role="alert" className="wallet-error">{error}</p>}
                    </div>
                    <div className="wallet-editor-actions">
                        <Button label="Cancelar" type="button" outlined severity="secondary" disabled={loading} onClick={closeEditor} />
                        <Button label={editingWallet ? 'Salvar alterações' : 'Criar carteira'} type="submit" icon="pi pi-check"
                            loading={loading} disabled={loading || !nomeCarteira.trim() || Boolean(editingWallet && nomeCarteira.trim() === editingWallet.name)} />
                    </div>
                </form>
            </Sidebar>
            <ConfirmDeleteDialog
                visible={Boolean(walletToDelete)}
                title="Excluir carteira"
                message={<>Tem certeza que deseja excluir a carteira <strong>{walletToDelete?.name}</strong>?</>}
                loading={loading}
                onConfirm={confirmDeleteWallet}
                onCancel={() => setWalletToDelete(null)}
            />
        </section>
    );
};

export default Carteira;
