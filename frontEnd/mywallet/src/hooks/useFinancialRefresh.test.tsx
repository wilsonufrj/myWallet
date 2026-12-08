import React from 'react';
import '@testing-library/jest-dom';
import { act, render, screen } from '@testing-library/react';
import { financialReferenceMonth, useFinancialRefresh } from './useFinancialRefresh';

function Probe() {
    const version = useFinancialRefresh();
    return <output data-testid="version">{version}</output>;
}

afterEach(() => jest.useRealTimers());

it('refreshes at the month boundary in Sao Paulo, rather than UTC midnight', () => {
    jest.useFakeTimers('modern');
    jest.setSystemTime(new Date('2027-01-01T02:59:40Z'));
    render(<Probe />);
    expect(financialReferenceMonth()).toBe('2026-12');
    expect(screen.getByTestId('version')).toHaveTextContent('0');
    act(() => { jest.advanceTimersByTime(30000); });
    expect(financialReferenceMonth()).toBe('2027-01');
    expect(screen.getByTestId('version')).toHaveTextContent('1');
    act(() => { jest.advanceTimersByTime(30000); });
    expect(screen.getByTestId('version')).toHaveTextContent('1');
});
