import React, { useState } from 'react';
import { Button } from 'primereact/button';
import { Card } from 'primereact/card';
import { FloatLabel } from 'primereact/floatlabel';
import { InputText } from 'primereact/inputtext';
import { Password } from 'primereact/password';
import { useAppDispatch, useAppSelector } from '../../redux/hooks';
import { loginUser } from './authSlice';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import './login.css';

interface LoginLocationState {
    registrationSuccess?: boolean;
    username?: string;
}

const Login: React.FC = () => {
    const dispatch = useAppDispatch();
    const navigate = useNavigate();
    const location = useLocation();
    const locationState = (location.state as LoginLocationState | null) || null;
    const [username, setUsername] = useState(locationState?.username || '');
    const [password, setPassword] = useState('');
    const { isAuthenticated, loading, error } = useAppSelector(state => state.auth);

    if (isAuthenticated) return <Navigate to="/carteira" replace />;

    const handleLogin = (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (!loading && username.trim() && password) {
            dispatch(loginUser({ username: username.trim(), password }));
        }
    };

    return (
        <div className="flex justify-content-center align-items-center h-screen">
            <Card title="Login Carteira">
                <form onSubmit={handleLogin} aria-busy={loading}>
                    {locationState?.registrationSuccess && (
                        <p role="status" className="text-green-600 mt-0 mb-3">
                            Cadastro realizado com sucesso! Faça login para continuar.
                        </p>
                    )}
                    <FloatLabel className="mt-4 mb-4">
                        <InputText id="username" name="username" autoComplete="username"
                            value={username} onChange={event => setUsername(event.target.value)}
                            className="w-full" required disabled={loading} />
                        <label htmlFor="username">Usuário</label>
                    </FloatLabel>
                    <FloatLabel className="mb-3">
                        <Password inputId="password" name="password" autoComplete="current-password"
                            value={password} onChange={event => setPassword(event.target.value)}
                            feedback={false} toggleMask required disabled={loading} />
                        <label htmlFor="password">Senha</label>
                    </FloatLabel>
                    {error && <p role="alert" className="text-red-600">{error}</p>}
                    <div className="flex flex-column gap-2 mt-3">
                        <Button type="submit" label="Entrar" loading={loading}
                            disabled={loading || !username.trim() || !password} className="w-full" />
                        <Button type="button" label="Cadastrar" severity="secondary" outlined
                            disabled={loading} onClick={() => navigate('/cadastro')} className="w-full" />
                    </div>
                </form>
            </Card>
        </div>
    );
};

export default Login;
