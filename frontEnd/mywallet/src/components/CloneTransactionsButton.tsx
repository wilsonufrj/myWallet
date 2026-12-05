import React, { useEffect, useState } from 'react';
import { Button } from 'primereact/button';
import { Dialog } from 'primereact/dialog';
import { Carteira } from '../domain/Carteira';
import { CartaoCredito } from '../domain/CartaoCredito';
import { api, apiErrorMessage } from '../services/api';
import './cloneTransactions.css';

interface CloneTransactionsButtonProps {
    items: { uuid?: string; description: string }[];
    sourceWalletUuid?: string;
    recurring?: boolean;
    label?: string;
    ariaLabel: string;
    className?: string;
    disabled?: boolean;
}

const CloneTransactionsButton: React.FC<CloneTransactionsButtonProps> = ({
    items, sourceWalletUuid, recurring = false, label, ariaLabel, className, disabled,
}) => {
    const [visible, setVisible] = useState(false);
    const [wallets, setWallets] = useState<Carteira[]>([]);
    const [targetWalletUuid, setTargetWalletUuid] = useState('');
    const [targetMonthUuid, setTargetMonthUuid] = useState('');
    const [targetCreditCardUuid, setTargetCreditCardUuid] = useState('');
    const [targetCards, setTargetCards] = useState<CartaoCredito[]>([]);
    const [loading, setLoading] = useState(false);
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const [success, setSuccess] = useState(false);
    const [loadAttempt, setLoadAttempt] = useState(0);
    const persisted = items.length > 0 && items.every(item => item.uuid);

    useEffect(() => {
        if (!visible) return;
        let active = true;
        setLoading(true);
        setError(null);
        api.get<Carteira[]>('/api/wallet')
            .then(({ data }) => {
                if (active) setWallets(data.filter(wallet => wallet.uuid !== sourceWalletUuid));
            })
            .catch(err => {
                if (active) setError(apiErrorMessage(err, 'Não foi possível carregar as carteiras de destino.'));
            })
            .finally(() => { if (active) setLoading(false); });
        return () => { active = false; };
    }, [visible, sourceWalletUuid, loadAttempt]);

    useEffect(() => {
        setTargetCreditCardUuid('');
        setTargetCards([]);
        if (!targetWalletUuid) return;
        let active = true;
        api.get<CartaoCredito[]>('/api/credit-card', { params: { walletUuid: targetWalletUuid } })
            .then(({ data }) => { if (active) setTargetCards(data); })
            .catch(() => { if (active) setError('Não foi possível carregar os cartões de destino.'); });
        return () => { active = false; };
    }, [targetWalletUuid]);

    const targetWallet = wallets.find(wallet => wallet.uuid === targetWalletUuid);
    const months = targetWallet?.months || [];
    const canSubmit = !loading && !saving && !success && persisted && Boolean(targetWallet)
        && (recurring || months.some(month => month.uuid === targetMonthUuid));

    const open = () => {
        setWallets([]);
        setTargetWalletUuid('');
        setTargetMonthUuid('');
        setSuccess(false);
        setError(null);
        setVisible(true);
    };

    const clone = async (event: React.FormEvent) => {
        event.preventDefault();
        if (!canSubmit) return;
        setSaving(true);
        setError(null);
        try {
            const uuids = items.map(item => item.uuid!);
            if (recurring) {
                await api.post('/api/recurring-transaction/clone', {
                    recurringTransactionUuids: uuids, targetWalletUuid, targetCreditCardUuid: targetCreditCardUuid || undefined,
                });
            } else {
                await api.post('/api/transaction/clone', {
                    transactionUuids: uuids, targetMonthUuid, targetCreditCardUuid: targetCreditCardUuid || undefined,
                });
            }
            setSuccess(true);
        } catch (err) {
            setError(apiErrorMessage(err, 'Não foi possível clonar. Tente novamente.'));
        } finally {
            setSaving(false);
        }
    };

    return (
        <>
            <Button
                icon="pi pi-clone"
                label={label}
                text={!label}
                rounded={!label}
                outlined={Boolean(label)}
                className={className}
                aria-label={ariaLabel}
                title={persisted ? ariaLabel : 'Salve a transação antes de clonar.'}
                disabled={disabled || !persisted || !sourceWalletUuid}
                onClick={open}
            />
            {visible && (
                <Dialog
                    visible
                    header={recurring ? 'Clonar recorrência' : 'Clonar transações'}
                    className="clone-transactions-dialog"
                    modal
                    blockScroll
                    closable={!saving}
                    closeOnEscape={!saving}
                    onHide={() => { if (!saving) setVisible(false); }}
                >
                    {success ? (
                        <div className="clone-transactions-content">
                            <p role="status">
                                <i className="pi pi-check-circle" aria-hidden="true" />{' '}
                                {recurring ? 'Recorrência clonada' : 'Transações clonadas'} com sucesso para <strong>{targetWallet?.name}</strong>
                                {!recurring && ` · ${months.find(month => month.uuid === targetMonthUuid)?.name} / ${months.find(month => month.uuid === targetMonthUuid)?.year}`}.
                            </p>
                            <div className="clone-transactions-actions">
                                <Button label="Concluir" onClick={() => setVisible(false)} />
                            </div>
                        </div>
                    ) : (
                        <form className="clone-transactions-content" onSubmit={clone}>
                            <p>
                                {recurring ? 'Copie a recorrência ' : 'Copie os lançamentos '}
                                {items.length === 1 ? <strong>{items[0].description}</strong> : <strong>{items.length} transações selecionadas</strong>}
                                {recurring ? ' para outra carteira.' : ' para um mês de outra carteira.'}
                            </p>
                            <p className="clone-transactions-hint">
                                {recurring
                                    ? 'A cópia mantém as regras de repetição e gera lançamentos pendentes nos meses atuais e futuros do destino. Para crédito, selecione um cartão da carteira de destino.'
                                    : 'A cópia mantém a data original e o status. Somente os lançamentos selecionados serão copiados, com o cartão de destino selecionado para crédito, sem vínculo com a recorrência ou grupo de parcelas de origem.'}
                            </p>
                            {loading && <p role="status">Carregando carteiras...</p>}
                            {error && <p role="alert" className="clone-transactions-error">{error}</p>}
                            {!loading && wallets.length === 0 && (
                                error ? <Button label="Tentar novamente" type="button" outlined onClick={() => setLoadAttempt(value => value + 1)} />
                                    : <p role="status">Crie outra carteira para receber o clone.</p>
                            )}
                            <label>
                                Carteira de destino
                                <select
                                    value={targetWalletUuid}
                                    disabled={loading || saving || wallets.length === 0}
                                    onChange={event => {
                                        setTargetWalletUuid(event.target.value);
                                        setTargetMonthUuid('');
                                        setError(null);
                                    }}
                                    required
                                >
                                    <option value="">Selecione a carteira</option>
                                    {wallets.map(wallet => <option key={wallet.uuid} value={wallet.uuid}>{wallet.name}</option>)}
                                </select>
                            </label>
                            {targetWallet && <label>
                                Cartão de destino (obrigatório para crédito)
                                <select value={targetCreditCardUuid} disabled={saving} onChange={e => setTargetCreditCardUuid(e.target.value)}>
                                    <option value="">Selecione um cartão para despesas no crédito</option>
                                    {targetCards.map(card => <option key={card.uuid} value={card.uuid}>{card.name}</option>)}
                                </select>
                            </label>}
                            {!recurring && (
                                <>
                                    <label>
                                        Mês de destino
                                        <select
                                            value={targetMonthUuid}
                                            disabled={loading || saving || months.length === 0}
                                            onChange={event => setTargetMonthUuid(event.target.value)}
                                            required
                                        >
                                            <option value="">Selecione o mês</option>
                                            {months.map(month => <option key={month.uuid} value={month.uuid}>{month.name} / {month.year}</option>)}
                                        </select>
                                    </label>
                                    {targetWallet && months.length === 0 && <p role="status">Crie um mês na carteira de destino para receber as transações.</p>}
                                </>
                            )}
                            <div className="clone-transactions-actions">
                                <Button label="Cancelar" type="button" outlined severity="secondary" disabled={saving} onClick={() => setVisible(false)} />
                                <Button label={recurring ? 'Clonar recorrência' : 'Clonar transações'} icon="pi pi-clone" type="submit" loading={saving} disabled={!canSubmit} />
                            </div>
                        </form>
                    )}
                </Dialog>
            )}
        </>
    );
};

export default CloneTransactionsButton;
