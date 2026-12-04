import { Button } from 'primereact/button';
import { useAppDispatch, useAppSelector } from '../redux/hooks';
import { logout } from '../pages/Login/authSlice';

const LogoutButton = () => {
    const dispatch = useAppDispatch();
    const loading = useAppSelector(state => state.auth.loading);
    return <Button className="ml-2" label="Sair" icon="pi pi-sign-out"
        loading={loading} disabled={loading} onClick={() => dispatch(logout())} />;
};

export default LogoutButton;
