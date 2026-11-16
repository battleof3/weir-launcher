# Settings index generator

Builds `app/src/main/assets/settings_index/settings_index.json` (device settings search, spec 07 section 3)
from the published AOSP Settings app source (Apache-2.0). Never uses a device's settings app.
The schema and heuristics are documented in the header of `generate.py`.

Source version: Settings `android-14.0.0_r75` (commit a4b92abd2a4741d586468b5b487eeb3f17653028);
SettingsLib and framework strings from `platform/frameworks/base` at the same tag.

## Rebuild

```sh
git clone --depth 1 --branch android-14.0.0_r75 https://android.googlesource.com/platform/packages/apps/Settings /tmp/aosp-settings
git clone --depth 1 --branch android-14.0.0_r75 --filter=blob:none --sparse https://android.googlesource.com/platform/frameworks/base /tmp/aosp-base
git -C /tmp/aosp-base sparse-checkout set packages/SettingsLib/res/values core/res/res/values
python3 -I tools/settings-index/generate.py /tmp/aosp-settings app/src/main/assets/settings_index \
  --lib /tmp/aosp-base/packages/SettingsLib/res/values --framework /tmp/aosp-base/core/res/res/values
```

Set `GEN_VERBOSE=1` to list the unreachable (dropped) screens. `LICENSE` and `NOTICE` in the output
directory are the Apache-2.0 text and the NOTICE file of the Settings repository (it has no separate LICENSE
file; its NOTICE contains the licence text). They are not overwritten by the generator.
