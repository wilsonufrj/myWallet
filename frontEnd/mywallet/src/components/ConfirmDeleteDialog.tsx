import React from 'react';
import { Dialog } from 'primereact/dialog';
import { Button } from 'primereact/button';
import './confirmDeleteDialog.css';

interface ConfirmDeleteDialogProps {
    visible: boolean;
    title: string;
    message: React.ReactNode;
    loading?: boolean;
    confirmLabel?: string;
    cancelLabel?: string;
    onConfirm: () => void;
    onCancel: () => void;
}

const ConfirmDeleteDialog: React.FC<ConfirmDeleteDialogProps> = ({
    visible,
    title,
    message,
    loading = false,
    confirmLabel = 'Excluir',
    cancelLabel = 'Cancelar',
    onConfirm,
    onCancel,
}) => {
    const handleHide = () => {
        if (!loading) onCancel();
    };

    return (
        <Dialog
            visible={visible}
            header={title}
            className="confirm-delete-dialog"
            modal
            closable={!loading}
            closeOnEscape={!loading}
            onHide={handleHide}
        >
            <div className="confirm-delete-body">
                <span className="confirm-delete-icon" aria-hidden="true">
                    <i className="pi pi-exclamation-triangle" />
                </span>
                <div className="confirm-delete-content">
                    <p className="confirm-delete-message">{message}</p>
                    <p className="confirm-delete-warning">Esta ação não pode ser desfeita.</p>
                </div>
            </div>
            <div className="confirm-delete-actions">
                <Button
                    label={cancelLabel}
                    type="button"
                    outlined
                    severity="secondary"
                    disabled={loading}
                    onClick={handleHide}
                />
                <Button
                    label={confirmLabel}
                    type="button"
                    icon="pi pi-trash"
                    severity="danger"
                    loading={loading}
                    disabled={loading}
                    onClick={onConfirm}
                />
            </div>
        </Dialog>
    );
};

export default ConfirmDeleteDialog;
