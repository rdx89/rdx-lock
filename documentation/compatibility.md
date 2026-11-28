# Compatibility report

| Area | Implementation | Verification |
| --- | --- | --- |
| Android apps | Minimum API 26, target API 36 | Both APK manifests verified. Installation and physical device matrix pending |
| Device Owner | Setup Wizard QR with download checksum and provisioning callbacks | OEM firmware and Android Setup Wizard enrollment pending |
| EMI status | Overdue screen and customer support | Unit tests cover overdue balance arithmetic |
| Financed-device access restriction | Requires an eligible platform role and approved OEM integration | No finance restriction enabled |
| Management release | Local confirmed request after a fresh zero-balance check | Device Owner removal test pending |

Support depends on firmware and device enrollment mode. Use a spare authorized device with access to a supported Setup Wizard. Android's financed device lock service requires `FEATURE_DEVICE_LOCK` and the appropriate permission and role. [Android DeviceLockManager](https://developer.android.com/reference/android/devicelock/DeviceLockManager)
