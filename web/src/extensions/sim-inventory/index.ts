import { defineExtension, ORDER } from '@mdmesh/console';

type SimRecord = {
  iccid?: unknown;
  slotIndex?: unknown;
  carrierName?: unknown;
  embedded?: unknown;
  service?: unknown;
};

type SimService = {
  voiceState?: unknown;
  dataRegistered?: unknown;
  roaming?: unknown;
};

function serviceText(value: unknown): string | undefined {
  if (!value || typeof value !== 'object' || Array.isArray(value)) return undefined;
  const service = value as SimService;
  const voice =
    service.voiceState === 'inService' ? 'In service' :
    service.voiceState === 'outOfService' ? 'No voice service' :
    service.voiceState === 'emergencyOnly' ? 'Emergency calls only' :
    service.voiceState === 'powerOff' ? 'Radio off' :
    'Unknown';
  const data =
    service.dataRegistered === true ? 'Registered' :
    service.dataRegistered === false ? 'Not registered' :
    'Unknown';
  const roaming =
    service.roaming === true ? 'Yes' :
    service.roaming === false ? 'No' :
    'Unknown';
  return `Voice: ${voice} · Data: ${data} · Roaming: ${roaming}`;
}

function simRows(value: unknown) {
  if (!Array.isArray(value)) return [];

  return value.flatMap((entry, index) => {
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
        : 'Unknown carrier';

    const kind =
      sim.embedded === true ? 'eSIM' :
      sim.embedded === false ? 'Physical SIM' :
      'Unknown type';

    const iccid =
      typeof sim.iccid === 'string' && sim.iccid.trim()
        ? sim.iccid
        : 'Unavailable';

    const identity = {
      key: `sim-${index}`,
      label: `${slot} · ${carrier} · ${kind}`,
      value: `ICCID: ${iccid}`,
      mono: true,
    };
    const service = serviceText(sim.service);
    return service === undefined ? [identity] : [
      identity,
      { key: `sim-${index}-service`, label: `${slot} · Service`, value: service, mono: false },
    ];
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
