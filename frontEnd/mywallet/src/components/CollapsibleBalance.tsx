import React from 'react';
import './collapsibleBalance.css';

interface CollapsibleBalanceProps {
    title: string;
    children: React.ReactNode;
    openLabel?: string;
    closeLabel?: string;
}

export default function CollapsibleBalance({ title, children, openLabel = 'Abrir balanço', closeLabel = 'Fechar balanço' }: CollapsibleBalanceProps) {
    return <details className="balance-panel resumo-card">
        <summary className="balance-panel-toggle">
            <span className="resumo-card-heading">
                <span className="resumo-card-icon"><i className="pi pi-calculator" aria-hidden="true" /></span>
                <span className="resumo-card-title">{title}</span>
            </span>
            <span className="balance-panel-action" aria-hidden="true">
                <span className="balance-panel-show">{openLabel}</span>
                <span className="balance-panel-hide">{closeLabel}</span>
                <i className="pi pi-chevron-down" />
            </span>
        </summary>
        <div className="balance-panel-content">{children}</div>
    </details>;
}
