import { combineReducers, configureStore } from '@reduxjs/toolkit'
import type { AnyAction } from '@reduxjs/toolkit'
import homeSlice from '../pages/Home/homeSlice'
import authReducer from '../pages/Login/authSlice'
import carteiraReducer from '../pages/Carteira/carteiraSlice'
import metasReducer from '../pages/Metas/metasSlice'
import recorrentesReducer from '../pages/Recorrentes/recorrentesSlice'
import cartoesReducer from '../pages/Cartoes/cartoesSlice'
import { logout, sessionExpired } from '../pages/Login/authSlice'
import { setSessionExpiredHandler } from '../services/api'

const reducers = combineReducers({
  home: homeSlice,
  auth: authReducer,
  carteira: carteiraReducer,
  metas: metasReducer,
  recorrentes: recorrentesReducer,
  cartoes: cartoesReducer,
});

const reducer = (state: ReturnType<typeof reducers> | undefined, action: AnyAction) => {
  if (sessionExpired.match(action) || logout.fulfilled.match(action) || logout.rejected.match(action)) {
    state = undefined;
  }
  return reducers(state, action);
};

export const store = configureStore({
  reducer,
})

setSessionExpiredHandler(() => store.dispatch(sessionExpired()));

export type RootState = ReturnType<typeof store.getState>
export type AppDispatch = typeof store.dispatch
