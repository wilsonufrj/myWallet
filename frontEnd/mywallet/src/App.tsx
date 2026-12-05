import React, { useEffect } from 'react';
import { BrowserRouter as Router, Navigate, Route, Routes } from 'react-router-dom';

import "primereact/resources/themes/lara-light-indigo/theme.css";  //theme
import "primereact/resources/primereact.min.css";                  //core css
import "primeicons/primeicons.css";
import "primeflex/primeflex.css";

import { useAppDispatch, useAppSelector } from './redux/hooks';
import { restoreUser } from './pages/Login/authSlice';
import ProtectedRoute from './routes/ProtectedRoute';
import AuthenticatedLayout from './components/AuthenticatedLayout';
import Login from './pages/Login/Login';
import Cadastro from './pages/Cadastro/Cadastro';
import Carteira from './pages/Carteira/Carteira';
import Mes from './pages/Mes/Mes';
import Resumo from './pages/Mes/Resumo';
import Metas from './pages/Metas/Metas';
import Recorrentes from './pages/Recorrentes/Recorrentes';


function App() {
  const dispatch = useAppDispatch();
  const initialized = useAppSelector(state => state.auth.initialized);

  useEffect(() => { dispatch(restoreUser()); }, [dispatch]);

  if (!initialized) return <p role="status">Verificando sessão...</p>;

  return (
    <Router>
      <Routes>
        <Route path='/' element={<Navigate to="/login" replace />} />
        <Route path='/login' element={<Login />} />
        <Route path='/cadastro' element={<Cadastro />} />
        <Route element={<ProtectedRoute />}>
          <Route element={<AuthenticatedLayout />}>
            <Route path='/carteira' element={<Carteira />} />
            <Route path='/metas' element={<Metas />} />
            <Route path='/recorrentes' element={<Recorrentes />} />
            <Route path='/mes/:id' element={<Mes />} />
            <Route path='/resumo/:id' element={<Resumo />} />
          </Route>
        </Route>
        <Route path='*' element={<Navigate to="/login" replace />} />
      </Routes>
    </Router>
  );
}

export default App;
