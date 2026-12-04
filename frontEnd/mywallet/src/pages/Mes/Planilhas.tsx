import React from "react";
import DataTableGanhos from "../../components/DataTableGanhos";
import DataTableGastos from "../../components/DataTableGastos";
import { ITransacao, ITransacaoGastos } from "./Rateio";

interface IPropsPlanilhas {
    dadosGanhos: ITransacao[];
    dadosGastos: ITransacaoGastos[];
}

const Planilhas: React.FC<IPropsPlanilhas> = ({ dadosGanhos, dadosGastos }) => {
    return (
        <div className="resumo-section">
            <DataTableGanhos titulo="Ganhos" transacoes={dadosGanhos} />
            <DataTableGastos titulo="Gastos" transacoes={dadosGastos} />
        </div>
    );
};

export default Planilhas;