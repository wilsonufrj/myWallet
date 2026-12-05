import React, { useState } from 'react';
import { Button } from 'primereact/button';
import { api, apiErrorMessage } from '../services/api';

interface Props {
    invoiceUuid: string;
    paid: boolean;
    onChanged?: () => void;
}

export default function InvoicePaymentButton({ invoiceUuid, paid, onChanged }: Props) {
    const [saving, setSaving] = useState(false);
    const [error, setError] = useState<string | null>(null);
    const pay = async () => {
        if (saving) return;
        setSaving(true);
        setError(null);
        try {
            await api.put(`/api/credit-card/invoice/${invoiceUuid}/payment`, { status: paid ? 'UNPAID' : 'PAID' });
            onChanged?.();
        } catch (err) {
            setError(apiErrorMessage(err, 'Não foi possível atualizar o pagamento da fatura.'));
        } finally {
            setSaving(false);
        }
    };
    return <span>
        <Button label={paid ? 'Desfazer quitação' : 'Pagar fatura'} icon="pi pi-check"
            loading={saving} disabled={saving} onClick={pay} />
        {error && <span role="alert">{error}</span>}
    </span>;
}
