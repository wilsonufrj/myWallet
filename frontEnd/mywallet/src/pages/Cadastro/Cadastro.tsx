import React, { useState } from 'react';
import { Button } from 'primereact/button';
import { Card } from 'primereact/card';
import { FloatLabel } from 'primereact/floatlabel';
import { InputText } from 'primereact/inputtext';
import { Password } from 'primereact/password';
import { Navigate, useNavigate } from 'react-router-dom';
import { useAppSelector } from '../../redux/hooks';
import { apiErrorMessage, register } from '../../services/api';
import './cadastro.css';

const USERNAME_PATTERN = /^[a-z0-9._-]{3,32}$/;
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;

function utf8ByteLength(value: string): number {
    if (typeof TextEncoder !== 'undefined') {
        return new TextEncoder().encode(value).length;
    }
    return unescape(encodeURIComponent(value)).length;
}

function todayIsoDate(): string {
    const now = new Date();
    const year = now.getFullYear();
    const month = String(now.getMonth() + 1).padStart(2, '0');
    const day = String(now.getDate()).padStart(2, '0');
    return `${year}-${month}-${day}`;
}

const Cadastro: React.FC = () => {
    const navigate = useNavigate();
    const isAuthenticated = useAppSelector(state => state.auth.isAuthenticated);

    const [name, setName] = useState('');
    const [username, setUsername] = useState('');
    const [email, setEmail] = useState('');
    const [birthDate, setBirthDate] = useState('');
    const [password, setPassword] = useState('');
    const [confirmPassword, setConfirmPassword] = useState('');
    const [loading, setLoading] = useState(false);
    const [error, setError] = useState<string | null>(null);

    if (isAuthenticated) return <Navigate to="/carteira" replace />;

    const maxBirthDate = todayIsoDate();

    const validateForm = (): string | null => {
        const trimmedName = name.trim();
        const normalizedUsername = username.trim().toLowerCase();
        const normalizedEmail = email.trim().toLowerCase();

        if (!trimmedName) return 'Informe o nome completo.';
        if (trimmedName.length > 255) return 'O nome deve ter no máximo 255 caracteres.';
        if (!USERNAME_PATTERN.test(normalizedUsername)) {
            return 'O usuário deve ter de 3 a 32 caracteres (letras, números, ponto, hífen ou underscore).';
        }
        if (normalizedEmail.length > 254 || !EMAIL_PATTERN.test(normalizedEmail)) {
            return 'Informe um e-mail válido.';
        }
        if (birthDate && birthDate > maxBirthDate) {
            return 'A data de nascimento não pode ser no futuro.';
        }
        const passwordLength = Array.from(password).length;
        if (passwordLength < 12 || utf8ByteLength(password) > 72) {
            return 'A senha deve ter entre 12 caracteres e 72 bytes.';
        }
        if (password !== confirmPassword) {
            return 'As senhas não coincidem.';
        }
        return null;
    };

    const handleRegister = async (event: React.FormEvent<HTMLFormElement>) => {
        event.preventDefault();
        if (loading) return;

        const validationError = validateForm();
        if (validationError) {
            setError(validationError);
            return;
        }

        const normalizedUsername = username.trim().toLowerCase();
        setLoading(true);
        setError(null);
        try {
            await register({
                name: name.trim(),
                username: normalizedUsername,
                email: email.trim().toLowerCase(),
                password,
                birthDate: birthDate || null,
            });
            navigate('/login', {
                replace: true,
                state: {
                    registrationSuccess: true,
                    username: normalizedUsername,
                },
            });
        } catch (err) {
            setError(apiErrorMessage(err, 'Não foi possível concluir o cadastro. Tente novamente.'));
        } finally {
            setLoading(false);
        }
    };

    const canSubmit = !loading
        && Boolean(name.trim())
        && Boolean(username.trim())
        && Boolean(email.trim())
        && Boolean(password)
        && Boolean(confirmPassword);

    return (
        <div className="cadastro-container flex justify-content-center align-items-center">
            <Card title="Cadastrar Usuário" className="cadastro-card">
                <form onSubmit={handleRegister} aria-busy={loading} noValidate>
                    <FloatLabel className="mt-4 mb-4">
                        <InputText
                            id="name"
                            name="name"
                            autoComplete="name"
                            value={name}
                            onChange={event => setName(event.target.value)}
                            className="w-full"
                            maxLength={255}
                            required
                            disabled={loading}
                        />
                        <label htmlFor="name">Nome completo</label>
                    </FloatLabel>

                    <FloatLabel className="mb-4">
                        <InputText
                            id="username"
                            name="username"
                            autoComplete="username"
                            value={username}
                            onChange={event => setUsername(event.target.value)}
                            className="w-full"
                            maxLength={32}
                            required
                            disabled={loading}
                        />
                        <label htmlFor="username">Usuário</label>
                    </FloatLabel>

                    <FloatLabel className="mb-4">
                        <InputText
                            id="email"
                            name="email"
                            type="email"
                            autoComplete="email"
                            value={email}
                            onChange={event => setEmail(event.target.value)}
                            className="w-full"
                            maxLength={254}
                            required
                            disabled={loading}
                        />
                        <label htmlFor="email">E-mail</label>
                    </FloatLabel>

                    <div className="mb-4">
                        <label htmlFor="birthDate" className="block mb-2 text-sm">
                            Data de nascimento (opcional)
                        </label>
                        <InputText
                            id="birthDate"
                            name="birthDate"
                            type="date"
                            max={maxBirthDate}
                            value={birthDate}
                            onChange={event => setBirthDate(event.target.value)}
                            className="w-full"
                            disabled={loading}
                        />
                    </div>

                    <div className="mb-4">
                        <FloatLabel>
                            <Password
                                inputId="password"
                                name="password"
                                autoComplete="new-password"
                                value={password}
                                onChange={event => setPassword(event.target.value)}
                                feedback={false}
                                toggleMask
                                required
                                disabled={loading}
                            />
                            <label htmlFor="password">Senha</label>
                        </FloatLabel>
                        <small className="cadastro-hint">Mínimo de 12 caracteres.</small>
                    </div>

                    <FloatLabel className="mb-3">
                        <Password
                            inputId="confirmPassword"
                            name="confirmPassword"
                            autoComplete="new-password"
                            value={confirmPassword}
                            onChange={event => setConfirmPassword(event.target.value)}
                            feedback={false}
                            toggleMask
                            required
                            disabled={loading}
                        />
                        <label htmlFor="confirmPassword">Confirmar senha</label>
                    </FloatLabel>

                    {error && <p role="alert" className="text-red-600">{error}</p>}

                    <div className="flex flex-column gap-2 mt-3">
                        <Button
                            type="submit"
                            label="Cadastrar"
                            loading={loading}
                            disabled={!canSubmit}
                            className="w-full"
                        />
                        <Button
                            type="button"
                            label="Voltar para login"
                            severity="secondary"
                            outlined
                            disabled={loading}
                            onClick={() => navigate('/login')}
                            className="w-full"
                        />
                    </div>
                </form>
            </Card>
        </div>
    );
};

export default Cadastro;
