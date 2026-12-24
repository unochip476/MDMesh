import { fireEvent, screen, waitFor, within } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { AppRoutes } from '../App';
import { renderInConsole, settled, stubApi } from '../test/console';

const main = () => within(screen.getByRole('main'));
const rows = [
  { id: 1, number: 'TEST-1', description: 'Reception', lastUpdate: 1 },
  { id: 2, number: 'TEST-2', description: 'Office', lastUpdate: 2 },
];

function setup(total = rows.length) {
  return stubApi((path) => {
    if (path.endsWith('/devices/search')) return { devices: { items: rows, totalItemsCount: total } };
    if (path.endsWith('/configurations/search')) return [];
    if (path.endsWith('/devices/exportSimInventory')) throw new Error('test export');
    return null;
  });
}

describe('SIM inventory export', () => {
  it('sends the selected IDs rather than every row', async () => {
    const fetch = setup();
    renderInConsole(<AppRoutes />, { path: '/devices' });
    await main().findByText('Reception');
    fireEvent.click(main().getByRole('checkbox', { name: 'Select TEST-1' }));
    const button = main().getByRole('button', { name: 'Export selected devices (CSV)' });
    await waitFor(() => expect((button as HTMLButtonElement).disabled).toBe(false));
    fireEvent.click(button);
    await waitFor(() => expect(fetch.mock.calls.some(([path, init]) =>
      String(path).endsWith('/devices/exportSimInventory') &&
      JSON.stringify(JSON.parse(String(init?.body))) === JSON.stringify({ ids: [1], value: '' }),
    )).toBe(true));
    await settled();
  });

  it('does not silently export a truncated inventory', async () => {
    const fetch = setup(1001);
    renderInConsole(<AppRoutes />, { path: '/devices' });
    await main().findByText('Office');
    const button = main().getByRole('button', { name: 'Export device identifiers (CSV)' });
    expect((button as HTMLButtonElement).disabled).toBe(true);
    fireEvent.click(button);
    expect(fetch.mock.calls.some(([path]) => String(path).endsWith('/devices/exportSimInventory'))).toBe(false);
  });
});
