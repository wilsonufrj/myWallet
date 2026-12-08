import { useEffect, useState } from 'react';

export function financialReferenceMonth(): string {
    const parts = new Intl.DateTimeFormat('en-US', {
        timeZone: 'America/Sao_Paulo', year: 'numeric', month: '2-digit',
    }).formatToParts(new Date());
    return `${parts.find(part => part.type === 'year')?.value}-${parts.find(part => part.type === 'month')?.value}`;
}

/** Refresh when returning to the page, and at the financial calendar boundary. */
export function useFinancialRefresh(): number {
    const [version, setVersion] = useState(0);
    useEffect(() => {
        let reference = financialReferenceMonth();
        const refresh = () => {
            reference = financialReferenceMonth();
            setVersion(value => value + 1);
        };
        const visibility = () => { if (document.visibilityState === 'visible') refresh(); };
        const timer = window.setInterval(() => {
            if (financialReferenceMonth() !== reference) refresh();
        }, 30000);
        window.addEventListener('focus', refresh);
        document.addEventListener('visibilitychange', visibility);
        return () => {
            window.clearInterval(timer);
            window.removeEventListener('focus', refresh);
            document.removeEventListener('visibilitychange', visibility);
        };
    }, []);
    return version;
}
