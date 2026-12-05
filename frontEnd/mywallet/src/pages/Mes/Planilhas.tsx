import React from "react";
import DataTableGanhos from "../../components/DataTableGanhos";
import DataTableGastos from "../../components/DataTableGastos";
import { CartaoCredito } from "../../domain/CartaoCredito";
import { ITransacao, ITransacaoGastos } from "./Rateio";

interface IPropsPlanilhas {
    dadosGanhos: ITransacao[];
    dadosGastos: ITransacaoGastos[];
    walletUuid?: string;
    monthUuid?: string;
    cartoes?: CartaoCredito[];
    onTransactionsChanged?: () => void;
}

const Planilhas: React.FC<IPropsPlanilhas> = ({
    dadosGanhos,
    dadosGastos,
    walletUuid,
    monthUuid,
    cartoes = [],
    onTransactionsChanged,
}) => {
    return (
        <div className="resumo-section">
            <DataTableGanhos titulo="Ganhos" transacoes={dadosGanhos} walletUuid={walletUuid}
                monthUuid={monthUuid} onTransactionsChanged={onTransactionsChanged} />
            <DataTableGastos
                titulo="Gastos"
                transacoes={dadosGastos}
                walletUuid={walletUuid}
                monthUuid={monthUuid}
                cartoes={cartoes}
                onTransactionsChanged={onTransactionsChanged}
            />
        </div>
    );
};

export default Planilhas;
