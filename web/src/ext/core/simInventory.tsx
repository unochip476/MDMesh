import { defineMessages, useIntl } from 'react-intl';
import type { KeyValueItem } from '../../ui/KeyValueList';

export const SIM_VALUES = defineMessages<{
  slot: { number: number };
  sim: { number: number };
  label: { slot: string; carrier: string; kind: string };
  iccid: { iccid: string };
  serviceLabel: { slot: string };
  serviceSummary: { voice: string; data: string; roaming: string };
}>({
  slot: { id: 'device.simInventory.slot', defaultMessage: 'Slot {number}' },
  sim: { id: 'device.simInventory.sim', defaultMessage: 'SIM {number}' },
  label: { id: 'device.simInventory.label', defaultMessage: '{slot} · {carrier} · {kind}' },
  iccid: { id: 'device.simInventory.iccid', defaultMessage: 'ICCID: {iccid}' },
  serviceLabel: { id: 'device.simInventory.serviceLabel', defaultMessage: '{slot} · Service' },
  serviceSummary: {
    id: 'device.simInventory.serviceSummary',
    defaultMessage: 'Voice: {voice} · Data: {data} · Roaming: {roaming}',
  },
});

export const SIM_MESSAGES = defineMessages({
  title: { id: 'device.simInventory.title', defaultMessage: 'SIM inventory' },
  unknownCarrier: { id: 'device.simInventory.unknownCarrier', defaultMessage: 'Unknown carrier' },
  esim: { id: 'device.simInventory.esim', defaultMessage: 'eSIM' },
  physical: { id: 'device.simInventory.physical', defaultMessage: 'Physical SIM' },
  unknownType: { id: 'device.simInventory.unknownType', defaultMessage: 'Unknown type' },
  unavailable: { id: 'device.simInventory.unavailable', defaultMessage: 'Unavailable' },
  inService: { id: 'device.simInventory.inService', defaultMessage: 'In service' },
  outOfService: { id: 'device.simInventory.outOfService', defaultMessage: 'No voice service' },
  emergencyOnly: { id: 'device.simInventory.emergencyOnly', defaultMessage: 'Emergency calls only' },
  powerOff: { id: 'device.simInventory.powerOff', defaultMessage: 'Radio off' },
  registered: { id: 'device.simInventory.registered', defaultMessage: 'Registered' },
  notRegistered: { id: 'device.simInventory.notRegistered', defaultMessage: 'Not registered' },
  yes: { id: 'device.simInventory.yes', defaultMessage: 'Yes' },
  no: { id: 'device.simInventory.no', defaultMessage: 'No' },
  unknown: { id: 'device.simInventory.unknown', defaultMessage: 'Unknown' },
});

type SimRecord = {
  iccid?: unknown;
  slotIndex?: unknown;
  carrierName?: unknown;
  embedded?: unknown;
  service?: unknown;
};

function nonBlankString(value: unknown): string | undefined {
  if (typeof value !== 'string') return undefined;
  const trimmed = value.trim();
  return trimmed ? trimmed : undefined;
}

function SimInventoryLabel({
  sim,
  index,
  service = false,
}: {
  sim: SimRecord;
  index: number;
  service?: boolean;
}) {
  const intl = useIntl();
  const slot =
    typeof sim.slotIndex === 'number' && Number.isInteger(sim.slotIndex) && sim.slotIndex >= 0
      ? intl.formatMessage(SIM_VALUES.slot, { number: sim.slotIndex + 1 })
      : intl.formatMessage(SIM_VALUES.sim, { number: index + 1 });
  if (service) {
    return intl.formatMessage(SIM_VALUES.serviceLabel, { slot });
  }
  const carrier = nonBlankString(sim.carrierName) ?? intl.formatMessage(SIM_MESSAGES.unknownCarrier);
  const kind = intl.formatMessage(
    sim.embedded === true ? SIM_MESSAGES.esim : sim.embedded === false ? SIM_MESSAGES.physical : SIM_MESSAGES.unknownType,
  );
  return <span className="v2-siminv__label">{intl.formatMessage(SIM_VALUES.label, { slot, carrier, kind })}</span>;
}

function SimInventoryIccid({ iccid }: { iccid: unknown }) {
  const intl = useIntl();
  return intl.formatMessage(SIM_VALUES.iccid, {
    iccid: nonBlankString(iccid) ?? intl.formatMessage(SIM_MESSAGES.unavailable),
  });
}

type SimService = {
  voiceState?: unknown;
  dataRegistered?: unknown;
  roaming?: unknown;
};

function isService(value: unknown): value is SimService {
  return value !== null && typeof value === 'object' && !Array.isArray(value);
}

function SimInventoryService({ service }: { service: SimService }) {
  const intl = useIntl();
  const voice =
    service.voiceState === 'inService' ? SIM_MESSAGES.inService :
    service.voiceState === 'outOfService' ? SIM_MESSAGES.outOfService :
    service.voiceState === 'emergencyOnly' ? SIM_MESSAGES.emergencyOnly :
    service.voiceState === 'powerOff' ? SIM_MESSAGES.powerOff :
    SIM_MESSAGES.unknown;

  const data =
    service.dataRegistered === true ? SIM_MESSAGES.registered :
    service.dataRegistered === false ? SIM_MESSAGES.notRegistered :
    SIM_MESSAGES.unknown;

  const roaming =
    service.roaming === true ? SIM_MESSAGES.yes :
    service.roaming === false ? SIM_MESSAGES.no :
    SIM_MESSAGES.unknown;

  return intl.formatMessage(SIM_VALUES.serviceSummary, {
    voice: intl.formatMessage(voice),
    data: intl.formatMessage(data),
    roaming: intl.formatMessage(roaming),
  });
}

export function simInventoryItems(subscriptions: unknown): KeyValueItem[] {
  if (!Array.isArray(subscriptions)) return [];

  return subscriptions.flatMap((entry, index) => {
    const sim: SimRecord = entry && typeof entry === 'object' && !Array.isArray(entry) ? (entry as SimRecord) : {};
    const items: KeyValueItem[] = [{
      key: `sim-${index}`,
      label: <SimInventoryLabel sim={sim} index={index} />,
      value: <SimInventoryIccid iccid={sim.iccid} />,
      mono: true,
    }];

    if (isService(sim.service)) {
      items.push({
        key: `sim-${index}-service`,
        label: <SimInventoryLabel sim={sim} index={index} service />,
        value: <SimInventoryService service={sim.service} />,
      });
    }

    return items;
  });
}
