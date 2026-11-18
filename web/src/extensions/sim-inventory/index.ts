import { defineExtension, ORDER } from '@mdmesh/console';

type SimRecord = {
  iccid?: unknown;
  slotIndex?: unknown;
  carrierName?: unknown;
  embedded?: unknown;
};

function simRows(value: unknown) {
  if (!Array.isArray(value)) return [];

  return value.map((entry, index) => {
    const sim: SimRecord =
      entry && typeof entry === 'object' && !Array.isArray(entry)
        ? entry as SimRecord
        : {};

    const slot =
      typeof sim.slotIndex === 'number' &&
      Number.isInteger(sim.slotIndex) &&
      sim.slotIndex >= 0
        ? `Slot ${sim.slotIndex + 1}`
        : `SIM ${index + 1}`;

    const carrier =
      typeof sim.carrierName === 'string' && sim.carrierName.trim()
        ? sim.carrierName
        : 'Operatore sconosciuto';

    const kind =
      sim.embedded === true ? 'eSIM' :
      sim.embedded === false ? 'SIM fisica' :
      'Tipo sconosciuto';

    const iccid =
      typeof sim.iccid === 'string' && sim.iccid.trim()
        ? sim.iccid
        : 'Non disponibile';

    return {
      key: `sim-${index}`,
      label: `${slot} · ${carrier} · ${kind}`,
      value: `ICCID: ${iccid}`,
      mono: true,
    };
  });
}

export default defineExtension({
  id: 'sim-inventory',
  apiVersion: 1,
  title: 'SIM inventory',
  contributions: [
    {
      slot: 'device.railGroup',
      id: 'sim-inventory',
      order: ORDER.deviceRailGroup.network + 50,
      title: 'SIM inventory',
      items: ({ telemetry }) => {
        const identity = telemetry?.identity as
          | { simSubscriptions?: unknown }
          | undefined;

        return simRows(identity?.simSubscriptions);
      },
    },
  ],
});
