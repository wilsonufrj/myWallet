import { useEffect, useState } from 'react';
import { NavLink, Outlet, useMatch } from 'react-router-dom';
import { useAppDispatch, useAppSelector } from '../redux/hooks';
import { fetchCarteiras } from '../pages/Carteira/carteiraSlice';
import LogoutButton from './LogoutButton';
import './authenticatedLayout.css';

const AuthenticatedLayout = () => {
    const dispatch = useAppDispatch();
    const { carteiras, loading, error } = useAppSelector(state => state.carteira);
    const user = useAppSelector(state => state.auth.user);
    const [menuOpen, setMenuOpen] = useState(false);
    const [collapsedWallets, setCollapsedWallets] = useState<string[]>([]);
    const walletRoute = useMatch('/mes/:id');
    const monthRoute = useMatch('/resumo/:id');
    const activeWalletUuid = walletRoute?.params.id || carteiras.find(wallet =>
        wallet.months?.some(month => month.uuid === monthRoute?.params.id)
    )?.uuid;

    useEffect(() => { dispatch(fetchCarteiras()); }, [dispatch]);

    useEffect(() => {
        if (activeWalletUuid) {
            setCollapsedWallets(previous => previous.includes(activeWalletUuid)
                ? previous.filter(uuid => uuid !== activeWalletUuid) : previous);
        }
    }, [activeWalletUuid]);

    const closeMenu = () => setMenuOpen(false);
    const toggleWallet = (uuid: string) => setCollapsedWallets(previous =>
        previous.includes(uuid) ? previous.filter(item => item !== uuid) : [...previous, uuid]
    );

    return (
        <div className="app-shell">
            <a className="app-skip-link" href="#app-content">Ir para o conteúdo</a>
            <header className="app-mobile-header">
                <span className="app-brand"><i className="pi pi-wallet" aria-hidden="true" /> MyWallet</span>
                <button type="button" className="app-menu-toggle" aria-controls="app-sidebar"
                    aria-expanded={menuOpen} onClick={() => setMenuOpen(previous => !previous)}>
                    <i className={menuOpen ? 'pi pi-times' : 'pi pi-bars'} aria-hidden="true" />
                    {menuOpen ? 'Fechar menu' : 'Abrir menu'}
                </button>
            </header>
            <aside id="app-sidebar" className={`app-sidebar${menuOpen ? ' app-sidebar--open' : ''}`}
                aria-label="Menu lateral">
                <NavLink to="/carteira" className="app-brand app-sidebar-brand" onClick={closeMenu}>
                    <i className="pi pi-wallet" aria-hidden="true" /> MyWallet
                </NavLink>
                <nav className="app-navigation" aria-label="Carteiras e meses">
                    <NavLink to="/carteira" end className="app-nav-link app-nav-overview" onClick={closeMenu}>
                        <i className="pi pi-th-large" aria-hidden="true" /> Todas as carteiras
                    </NavLink>
                    <NavLink to="/metas" className="app-nav-link app-nav-goals" onClick={closeMenu}>
                        <i className="pi pi-flag" aria-hidden="true" /> Planejamento de metas
                    </NavLink>
                    <NavLink to="/recorrentes" className="app-nav-link app-nav-recurring" onClick={closeMenu}>
                        <i className="pi pi-sync" aria-hidden="true" /> Transações recorrentes
                    </NavLink>
                    <p className="app-nav-section">Suas carteiras</p>
                    {loading && carteiras.length === 0 && <p role="status" className="app-nav-message">Carregando carteiras...</p>}
                    {error && <div className="app-nav-message">
                        <p role="alert">{error}</p>
                        <button type="button" className="app-nav-retry" disabled={loading}
                            onClick={() => dispatch(fetchCarteiras())}>Tentar novamente</button>
                    </div>}
                    {!loading && !error && carteiras.length === 0 &&
                        <p className="app-nav-message">Suas carteiras aparecerão aqui.</p>}
                    <ul className="app-wallet-list">
                        {carteiras.map(wallet => {
                            const expanded = !collapsedWallets.includes(wallet.uuid);
                            return <li key={wallet.uuid} className={activeWalletUuid === wallet.uuid ? 'app-wallet-current' : ''}>
                                <div className="app-wallet-row">
                                    <NavLink to={`/mes/${wallet.uuid}`} className="app-nav-link" onClick={closeMenu}>
                                        <i className="pi pi-wallet" aria-hidden="true" />
                                        <span className="app-nav-label">{wallet.name}</span>
                                    </NavLink>
                                    <button type="button" className="app-wallet-toggle" aria-expanded={expanded}
                                        aria-controls={`wallet-months-${wallet.uuid}`}
                                        aria-label={`${expanded ? 'Recolher' : 'Expandir'} meses de ${wallet.name}`}
                                        onClick={() => toggleWallet(wallet.uuid)}>
                                        <i className={expanded ? 'pi pi-chevron-down' : 'pi pi-chevron-right'} aria-hidden="true" />
                                    </button>
                                </div>
                                <ul id={`wallet-months-${wallet.uuid}`} className="app-month-list" hidden={!expanded}>
                                    {(wallet.months || []).map(month => <li key={month.uuid}>
                                        <NavLink to={`/resumo/${month.uuid}`} className="app-nav-link app-month-link" onClick={closeMenu}>
                                            <i className="pi pi-calendar" aria-hidden="true" />
                                            <span className="app-nav-label">{month.name} <span className="app-month-year">{month.year}</span></span>
                                        </NavLink>
                                    </li>)}
                                    {!wallet.months?.length && <li className="app-nav-empty">Nenhum mês cadastrado</li>}
                                </ul>
                            </li>;
                        })}
                    </ul>
                </nav>
                <div className="app-sidebar-footer">
                    <div className="app-user"><i className="pi pi-user" aria-hidden="true" />
                        <span>{user?.name || user?.username}</span>
                    </div>
                    <LogoutButton />
                </div>
            </aside>
            <main id="app-content" className="app-content" tabIndex={-1}><Outlet /></main>
        </div>
    );
};

export default AuthenticatedLayout;
