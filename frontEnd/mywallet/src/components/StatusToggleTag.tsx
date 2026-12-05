import React from 'react';
import { Tag } from 'primereact/tag';

interface StatusToggleTagProps {
    isPaid: boolean;
    itemDescription: string;
    disabled?: boolean;
    onToggle: () => void;
}

const StatusToggleTag: React.FC<StatusToggleTagProps> = ({
    isPaid,
    itemDescription,
    disabled = false,
    onToggle,
}) => {
    return (
        <button
            type="button"
            className="resumo-status-toggle"
            disabled={disabled}
            onClick={onToggle}
            aria-label={`Alterar status de ${itemDescription} para ${isPaid ? 'Não Pago' : 'Pago'}`}
            title="Clique para alternar o status"
        >
            <Tag
                value={isPaid ? 'Pago' : 'Não Pago'}
                severity={isPaid ? 'success' : 'danger'}
                icon={isPaid ? 'pi pi-check' : 'pi pi-clock'}
                rounded
            />
        </button>
    );
};

export default StatusToggleTag;
