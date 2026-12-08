import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import '@testing-library/jest-dom';
import { Provider } from 'react-redux';
import { configureStore } from '@reduxjs/toolkit';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import authReducer, { sessionExpired } from '../Login/authSlice';
import Login from '../Login/Login';
import Cadastro from './Cadastro';
import { apiErrorMessage, register } from '../../services/api';

jest.mock('../../services/api', () => ({
    login: jest.fn(),
    register: jest.fn(),
    restoreSession: jest.fn(),
    endSession: jest.fn(),
    setSessionExpiredHandler: jest.fn(),
    apiErrorMessage: jest.fn((_, fallback: string) => fallback),
    api: { get: jest.fn(), post: jest.fn(), put: jest.fn(), delete: jest.fn() },
}));

function renderRoutes(initialEntry = '/login') {
    const testStore = configureStore({ reducer: { auth: authReducer } });
    testStore.dispatch(sessionExpired());
    return render(
        <Provider store={testStore}>
            <MemoryRouter initialEntries={[initialEntry]}>
                <Routes>
                    <Route path="/login" element={<Login />} />
                    <Route path="/cadastro" element={<Cadastro />} />
                </Routes>
            </MemoryRouter>
        </Provider>
    );
}

function fillValidRegistrationForm() {
    fireEvent.change(screen.getByLabelText('Nome completo'), { target: { value: 'Maria Silva' } });
    fireEvent.change(screen.getByLabelText('Usuário'), { target: { value: 'Maria.Silva' } });
    fireEvent.change(screen.getByLabelText('E-mail'), { target: { value: 'Maria@Example.com' } });
    fireEvent.change(screen.getByLabelText('Data de nascimento (opcional)'), { target: { value: '1995-04-20' } });
    fireEvent.change(screen.getByLabelText('Senha'), { target: { value: 'senha-segura-123' } });
    fireEvent.change(screen.getByLabelText('Confirmar senha'), { target: { value: 'senha-segura-123' } });
}

beforeEach(() => {
    jest.clearAllMocks();
    (apiErrorMessage as jest.Mock).mockImplementation((_, fallback: string) => fallback);
});

test('navigates from login to registration page when clicking Cadastrar', () => {
    renderRoutes('/login');
    fireEvent.click(screen.getByRole('button', { name: 'Cadastrar' }));
    expect(screen.getByText('Cadastrar Usuário')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Cadastrar' })).toBeDisabled();
});

test('validates short passwords and mismatched confirmation before calling the API', async () => {
    renderRoutes('/cadastro');
    fillValidRegistrationForm();
    fireEvent.change(screen.getByLabelText('Senha'), { target: { value: 'curta123' } });
    fireEvent.change(screen.getByLabelText('Confirmar senha'), { target: { value: 'curta123' } });
    fireEvent.submit(screen.getByRole('button', { name: 'Cadastrar' }).closest('form')!);

    expect(await screen.findByRole('alert')).toHaveTextContent('A senha deve ter entre 12 caracteres e 72 bytes.');
    expect(register).not.toHaveBeenCalled();

    fireEvent.change(screen.getByLabelText('Senha'), { target: { value: 'senha-segura-123' } });
    fireEvent.change(screen.getByLabelText('Confirmar senha'), { target: { value: 'outra-senha-123' } });
    fireEvent.submit(screen.getByRole('button', { name: 'Cadastrar' }).closest('form')!);

    expect(await screen.findByRole('alert')).toHaveTextContent('As senhas não coincidem.');
    expect(register).not.toHaveBeenCalled();
});

test.each(['a'.repeat(73), 'é'.repeat(37)])('rejects a password above 72 UTF-8 bytes before calling the API: %s', async password => {
    renderRoutes('/cadastro');
    fillValidRegistrationForm();
    fireEvent.change(screen.getByLabelText('Senha'), { target: { value: password } });
    fireEvent.change(screen.getByLabelText('Confirmar senha'), { target: { value: password } });
    fireEvent.submit(screen.getByRole('button', { name: 'Cadastrar' }).closest('form')!);

    expect(await screen.findByRole('alert')).toHaveTextContent('A senha deve ter entre 12 caracteres e 72 bytes.');
    expect(register).not.toHaveBeenCalled();
});

test('submits registration, blocks duplicate submits, and redirects to login with success message', async () => {
    let complete!: (value: unknown) => void;
    (register as jest.Mock).mockImplementation(() => new Promise(resolve => { complete = resolve; }));

    renderRoutes('/cadastro');
    fillValidRegistrationForm();
    fireEvent.submit(screen.getByRole('button', { name: 'Cadastrar' }).closest('form')!);

    expect(screen.getByLabelText('Nome completo')).toBeDisabled();
    fireEvent.submit(screen.getByRole('button', { name: 'Cadastrar' }).closest('form')!);
    expect(register).toHaveBeenCalledTimes(1);
    expect(register).toHaveBeenCalledWith({
        name: 'Maria Silva',
        username: 'maria.silva',
        email: 'maria@example.com',
        password: 'senha-segura-123',
        birthDate: '1995-04-20',
    });

    complete({
        uuid: 'new-user-uuid',
        username: 'maria.silva',
        name: 'Maria Silva',
        email: 'maria@example.com',
        birthDate: '1995-04-20',
    });

    expect(await screen.findByRole('status')).toHaveTextContent('Cadastro realizado com sucesso! Faça login para continuar.');
    expect(screen.getByLabelText('Usuário')).toHaveValue('maria.silva');
});

test('shows server error message when registration fails', async () => {
    (register as jest.Mock).mockRejectedValue(new Error('Conflict'));
    (apiErrorMessage as jest.Mock).mockReturnValue('Usuário ou e-mail já cadastrado.');

    renderRoutes('/cadastro');
    fillValidRegistrationForm();
    fireEvent.submit(screen.getByRole('button', { name: 'Cadastrar' }).closest('form')!);

    expect(await screen.findByRole('alert')).toHaveTextContent('Usuário ou e-mail já cadastrado.');
});

test('returns to login page when clicking Voltar para login', async () => {
    renderRoutes('/cadastro');
    fireEvent.click(screen.getByRole('button', { name: 'Voltar para login' }));
    await waitFor(() => expect(screen.getByText('Login Carteira')).toBeInTheDocument());
});
