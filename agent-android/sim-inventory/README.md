# SIM inventory

Collects active SIM subscriptions using Android's SubscriptionManager
and subscription-scoped TelephonyManager.

## Features

- ICCID collection and validation
- SIM slot and subscription ID
- Physical SIM / eSIM identification
- Carrier name
- Per-subscription voice service state, cellular data registration and roaming
- Explicit completeness marker for comparing active SIM inventories (Android 11+,
  Device Owner with phone-state permission and all logical slots accounted for).
- Independent console extension
- No database migration or enrollment changes

## Limitations

- Collection depends on Android permissions and OEM behavior.
- Service status is a last-check-in snapshot for active subscriptions. Voice
  state uses Android's ServiceState API (Android 8+); cellular packet registration
  uses WWAN registration info (Android 11+). Data registration does not imply
  internet connectivity. Missing service information is unknown, not no service.
- No new permissions or location data are collected for service status. On
  Android 13+ the location-free service-state request is used. Devices that deny
  the read keep reporting the SIM identity with unknown service status.
- Roaming is the Android-reported indicator, not a billing or data roaming policy.
  A deactivated subscription may not be listed at all.
- Inactive eSIM profiles are not enumerated.
- A failed or partial read is not proof of removal. A complete observation is
  evidence about active subscriptions, not proof of physical insertion or removal.
  Change detection must confirm a changed set across separate check-ins.
- Subscription IDs are not persistent identifiers.
- SIM slot indexes do not establish an IMEI association.
- ICCIDs must not be logged or published as real test data.

## Validation

- MDMesh 0.6.4 Android build: passed.
- SIM inventory and telemetry unit tests: passed.
- Frontend extension tests: 6 passed.
- Frontend production build: passed.
- Samsung Galaxy S22, Android 16, Device Owner:
  physical SIM in slot 2 successfully reported and displayed.

Additional real-device validation on Samsung Galaxy S22, Android 16:
- Two physical SIMs successfully detected.
- Distinct ICCIDs and correct slot indexes reported.
- ICCID collection works without normal cellular network service.

Real-device eSIM validation remains pending.
