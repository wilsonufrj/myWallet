import { useEffect, useState } from 'react';
import { Link, NavLink, Outlet, useMatch } from 'react-router-dom';
import { useAppDispatch, useAppSelector } from '../redux/hooks';
import { fetchCarteiras } from '../pages/Carteira/carteiraSlice';
import LogoutButton from './LogoutButton';
import './authenticatedLayout.css';

const AuthenticatedLayout = () => {
    const dispatch = useAppDispatch();
    const { carteiras, loading, error } = useAppSelector(state => state.carteira);
    const user = useAppSelector(state => state.auth.user);
    const [menuOpen, setMenuOpen] = useState(false);
    const [walletsExpanded, setWalletsExpanded] = useState(true);
    const walletRoute = useMatch('/mes/:id');
    const monthRoute = useMatch('/resumo/:id');
    const activeWalletUuid = walletRoute?.params.id || carteiras.find(wallet =>
        wallet.months?.some(month => month.uuid === monthRoute?.params.id)
    )?.uuid;

    useEffect(() => { dispatch(fetchCarteiras()); }, [dispatch]);

    const closeMenu = () => setMenuOpen(false);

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
                <nav className="app-navigation" aria-label="Navegação principal">
                    <NavLink to="/carteira" end className="app-nav-link app-nav-overview" onClick={closeMenu}>
                        <i className="pi pi-th-large" aria-hidden="true" /> Todas as carteiras
                    </NavLink>
                    <NavLink to="/metas" className="app-nav-link app-nav-goals" onClick={closeMenu}>
                        <i className="pi pi-flag" aria-hidden="true" /> Planejamento de metas
                    </NavLink>
                    <NavLink to="/recorrentes" className="app-nav-link app-nav-recurring" onClick={closeMenu}>
                        <i className="pi pi-sync" aria-hidden="true" /> Transações recorrentes
                    </NavLink>
                    <button type="button" className="app-nav-section app-wallets-toggle"
                        aria-expanded={walletsExpanded} aria-controls="app-wallets"
                        onClick={() => setWalletsExpanded(previous => !previous)}>
                        Suas carteiras
                        <i className={walletsExpanded ? 'pi pi-chevron-down' : 'pi pi-chevron-right'} aria-hidden="true" />
                    </button>
                    <div id="app-wallets" hidden={!walletsExpanded}>
                        {loading && carteiras.length === 0 && <p role="status" className="app-nav-message">Carregando carteiras...</p>}
                        {error && <div className="app-nav-message">
                            <p role="alert">{error}</p>
                            <button type="button" className="app-nav-retry" disabled={loading}
                                onClick={() => dispatch(fetchCarteiras())}>Tentar novamente</button>
                        </div>}
                        {!loading && !error && carteiras.length === 0 &&
                            <p className="app-nav-message">Suas carteiras aparecerão aqui.</p>}
                        <ul className="app-wallet-list">
                            {carteiras.map(wallet => <li key={wallet.uuid}>
                                <Link to={`/mes/${wallet.uuid}`} onClick={closeMenu} title={wallet.name}
                                    aria-current={activeWalletUuid === wallet.uuid ? 'page' : undefined}
                                    className={`app-nav-link${activeWalletUuid === wallet.uuid ? ' app-wallet-current' : ''}`}>
                                    <i className="pi pi-wallet" aria-hidden="true" />
                                    <span className="app-nav-label">{wallet.name}</span>
                                </Link>
                            </li>)}
                        </ul>
                    </div>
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
